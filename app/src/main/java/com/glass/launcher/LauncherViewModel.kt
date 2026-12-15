package com.glass.launcher

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glass.launcher.data.ApiKey
import com.glass.launcher.data.AppInfo
import com.glass.launcher.data.LauncherPrefs
import com.glass.launcher.data.MusicState
import com.glass.launcher.data.SystemStats
import com.glass.launcher.data.WallpaperState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class LauncherViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as LauncherApp).container

    val apps: StateFlow<List<AppInfo>> =
        container.appRepository.observeApps().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pinnedApps: StateFlow<List<AppInfo>> =
        combine(apps, container.dockRepository.pinnedKeys) { all, keys ->
            val byKey = all.associateBy { it.key }
            keys.mapNotNull { byKey[it] }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentApps: StateFlow<List<AppInfo>> =
        combine(apps, container.settings.recentKeys) { all, keys ->
            val byKey = all.associateBy { it.key }
            keys.mapNotNull { byKey[it] }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val prefs: StateFlow<LauncherPrefs> =
        container.settings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherPrefs())

    val stats: StateFlow<SystemStats?> =
        container.systemStats.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val music: StateFlow<MusicState> =
        container.media.music.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MusicState.Idle)

    val clock: StateFlow<LocalDateTime> = flow {
        while (true) {
            val now = LocalDateTime.now()
            emit(now)
            delay(1_000L - now.nano / 1_000_000L)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalDateTime.now())

    val wallpaperState: StateFlow<WallpaperState> =
        container.wallpaper.state.stateIn(viewModelScope, SharingStarted.Eagerly, WallpaperState())

    private val _homeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Fired when the Home button is pressed while the launcher is already showing. */
    val homeEvents: SharedFlow<Unit> = _homeEvents.asSharedFlow()

    init {
        viewModelScope.launch { seedDockIfNeeded() }
    }

    fun recordLaunch(key: String) = viewModelScope.launch { container.settings.recordLaunch(key) }
    fun onHomePressed() { _homeEvents.tryEmit(Unit) }
    fun refreshMedia() = container.media.refresh()
    fun reloadWallpaper() = container.wallpaper.reload()
    fun refreshWallpaperIfMissing() { if (wallpaperState.value.wallpaper == null) container.wallpaper.reload() }

    fun pin(app: AppInfo) = viewModelScope.launch { container.dockRepository.add(app.key) }
    fun unpin(key: String) = viewModelScope.launch { container.dockRepository.remove(key) }
    fun movePinned(key: String, delta: Int) = viewModelScope.launch { container.dockRepository.move(key, delta) }
    fun setUse24Hour(v: Boolean) = viewModelScope.launch { container.settings.setUse24Hour(v) }
    val apiKeys: StateFlow<List<ApiKey>> = container.apiKeys.keys
    fun addApiKey(key: String) = container.apiKeys.add(key)
    fun removeApiKey(id: String) = container.apiKeys.remove(id)
    fun setApiKeyEnabled(id: String, enabled: Boolean) = container.apiKeys.setEnabled(id, enabled)
    fun setAiModel(v: String) = viewModelScope.launch { container.settings.setAiModel(v.trim()) }
    fun setAiBaseUrl(v: String) = viewModelScope.launch { container.settings.setAiBaseUrl(v.trim()) }
    fun savePrefs(p: LauncherPrefs) = viewModelScope.launch { container.settings.save(p) }
    fun setShowStats(v: Boolean) = viewModelScope.launch { container.settings.setShowStats(v) }

    // ---- First-run: pin phone / messages / browser / camera / gallery if we can find them -------

    @Suppress("DEPRECATION")
    private suspend fun seedDockIfNeeded() {
        if (container.settings.isDockSeeded()) return
        val all = apps.first { it.isNotEmpty() }
        val pm = getApplication<Application>().packageManager

        fun packageFor(intent: Intent): String? =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeIf { it != "android" }

        val wanted = listOfNotNull(
            packageFor(Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))),
            packageFor(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)),
            packageFor(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            packageFor(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
            packageFor(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)),
        )
        val keys = wanted.mapNotNull { pkg -> all.firstOrNull { it.packageName == pkg }?.key }.distinct().toMutableList()
        for (app in all) {
            if (keys.size >= 5) break
            if (app.key !in keys) keys += app.key
        }
        container.dockRepository.setOrder(keys)
        container.settings.markDockSeeded()
    }
}
