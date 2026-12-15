package com.glass.launcher.data

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import com.glass.launcher.MediaNotificationListener
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest

sealed interface MusicState {
    data object NoAccess : MusicState
    data object Idle : MusicState
    data class Playing(
        val title: String,
        val artist: String,
        val artwork: ImageBitmap?,
        val isPlaying: Boolean,
        val controller: MediaController,
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        /** SystemClock.elapsedRealtime() at the moment positionMs was reported. */
        val positionUpdateTime: Long = 0L,
        val speed: Float = 1f,
    ) : MusicState
}

/** Mirrors whatever app is currently playing via Android's MediaSessionManager. */
class MediaRepository(private val context: Context) {
    private val refreshTick = MutableStateFlow(0)

    fun refresh() { refreshTick.value += 1 }

    fun hasAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    @OptIn(ExperimentalCoroutinesApi::class)
    val music: Flow<MusicState> = refreshTick.flatMapLatest { observeOnce() }

    private fun observeOnce(): Flow<MusicState> = callbackFlow {
        var tracker: SessionTracker? = null
        if (!hasAccess()) {
            trySend(MusicState.NoAccess)
        } else {
            tracker = SessionTracker(
                manager = context.getSystemService(MediaSessionManager::class.java),
                component = ComponentName(context, MediaNotificationListener::class.java),
                emit = { trySend(it) },
            ).also { it.start() }
        }
        awaitClose { tracker?.stop() }
    }

    private class SessionTracker(
        private val manager: MediaSessionManager,
        private val component: ComponentName,
        private val emit: (MusicState) -> Unit,
    ) {
        private var current: MediaController? = null

        private val controllerCallback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onSessionDestroyed() = select(null)
        }

        private val sessionsListener =
            MediaSessionManager.OnActiveSessionsChangedListener { list -> select(list) }

        fun start() {
            try {
                manager.addOnActiveSessionsChangedListener(sessionsListener, component)
                select(null)
            } catch (e: SecurityException) {
                emit(MusicState.NoAccess)
            }
        }

        fun stop() {
            try { manager.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
            current?.unregisterCallback(controllerCallback)
            current = null
        }

        private fun select(list: List<MediaController>?) {
            val sessions = list ?: try {
                manager.getActiveSessions(component)
            } catch (e: SecurityException) {
                emit(MusicState.NoAccess)
                return
            }
            val chosen = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions.firstOrNull()
            if (chosen?.sessionToken != current?.sessionToken) {
                current?.unregisterCallback(controllerCallback)
                current = chosen
                chosen?.registerCallback(controllerCallback)
            }
            publish()
        }

        private fun publish() {
            val controller = current
            val md = controller?.metadata
            if (controller == null || md == null) {
                emit(MusicState.Idle)
                return
            }
            val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: "Unknown"
            val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
            val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            emit(
                MusicState.Playing(
                    title = title,
                    artist = artist,
                    artwork = art?.asImageBitmap(),
                    isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING,
                    controller = controller,
                    durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
                    positionMs = (controller.playbackState?.position ?: 0L).coerceAtLeast(0L),
                    positionUpdateTime = controller.playbackState?.lastPositionUpdateTime ?: 0L,
                    speed = controller.playbackState?.playbackSpeed ?: 1f,
                )
            )
        }
    }
}
