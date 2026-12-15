package com.glass.launcher.ui

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glass.launcher.data.MusicState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** Glass now-playing pill. Only appears while a media session exists. */
@Composable
fun MusicWidget(
    musicFlow: StateFlow<MusicState>,
    onEnableAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by musicFlow.collectAsStateWithLifecycle()
    when (val s = state) {
        MusicState.Idle -> Unit
        MusicState.NoAccess -> {
            GlassSurface(
                modifier = modifier.clickable(onClick = onEnableAccess),
                shape = RoundedCornerShape(50),
                contentAlignment = Alignment.Center,
            ) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(0.85f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    MiniText("tap to enable music controls", size = 11.sp)
                }
            }
        }
        is MusicState.Playing -> NowPlaying(s, modifier)
    }
}

@Composable
private fun NowPlaying(s: MusicState.Playing, modifier: Modifier) {
    val controls = s.controller.transportControls

    // Live position: extrapolate from the last reported position while playing.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.isPlaying, s.positionUpdateTime) {
        now = SystemClock.elapsedRealtime()
        while (s.isPlaying) {
            delay(500)
            now = SystemClock.elapsedRealtime()
        }
    }
    val current = (if (s.isPlaying) s.positionMs + ((now - s.positionUpdateTime) * s.speed).toLong() else s.positionMs)
        .coerceIn(0L, if (s.durationMs > 0) s.durationMs else Long.MAX_VALUE)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: if (s.durationMs > 0) current / s.durationMs.toFloat() else 0f
    val shownMs = dragFraction?.let { (it * s.durationMs).toLong() } ?: current

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures { } }, // keep long-press on the pill from opening the editor
        shape = RoundedCornerShape(38.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(68.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                if (s.artwork != null) {
                    Image(s.artwork, null, Modifier.size(68.dp), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(0.8f), modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                GlassText(s.title, size = 16.sp, weight = FontWeight.Medium)
                if (s.artist.isNotBlank()) {
                    GlassText(s.artist, size = 13.sp, color = Color.White.copy(0.65f))
                }
                if (s.durationMs > 0) {
                    ProgressBar(
                        fraction = fraction,
                        onDrag = { dragFraction = it },
                        onDragEnd = { f ->
                            controls.seekTo((f * s.durationMs).toLong())
                            dragFraction = null
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        GlassText(formatTime(shownMs), size = 10.sp, color = Color.White.copy(0.6f))
                        GlassText(formatTime(s.durationMs), size = 10.sp, color = Color.White.copy(0.6f))
                    }
                }
            }

            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(Icons.Rounded.FastRewind, 38.dp) { controls.skipToPrevious() }
                GlassButton(if (s.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 50.dp) {
                    if (s.isPlaying) controls.pause() else controls.play()
                }
                GlassButton(Icons.Rounded.FastForward, 38.dp) { controls.skipToNext() }
            }
        }
    }
}

@Composable
private fun GlassButton(icon: ImageVector, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    GlassSurface(
        modifier = Modifier.size(size).clickable(onClick = onClick),
        shape = CircleShape,
        strength = 0.9f,
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun ProgressBar(fraction: Float, onDrag: (Float) -> Unit, onDragEnd: (Float) -> Unit) {
    var widthPx by remember { mutableStateOf(0) }
    val f = fraction.coerceIn(0f, 1f)
    var lastDrag by remember { mutableStateOf(0f) }

    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(Unit) {
                detectTapGestures { o -> onDragEnd((o.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> lastDrag = (o.x / size.width).coerceIn(0f, 1f); onDrag(lastDrag) },
                    onDragEnd = { onDragEnd(lastDrag) },
                    onDragCancel = { onDragEnd(lastDrag) },
                ) { change, _ ->
                    change.consume()
                    lastDrag = (change.position.x / size.width).coerceIn(0f, 1f)
                    onDrag(lastDrag)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(0.28f)))
        Box(Modifier.fillMaxWidth(f).height(3.dp).clip(CircleShape).background(Color.White))
        Box(
            Modifier
                .offset { IntOffset((f * widthPx - 5.dp.toPx()).roundToInt().coerceAtLeast(0), 0) }
                .size(10.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
