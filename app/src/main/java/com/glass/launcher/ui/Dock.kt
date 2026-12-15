package com.glass.launcher.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import com.glass.launcher.data.AppInfo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

const val DOCK_VISIBLE_SLOTS = 5

object ArcGeometry {
    private const val START_DEG = 165.0
    private const val END_DEG = 15.0

    /** Points on the upper semicircle, left to right. */
    fun positions(center: Offset, radius: Float, count: Int): List<Offset> = List(count) { i ->
        val deg = if (count == 1) 90.0 else START_DEG + (END_DEG - START_DEG) * i / (count - 1)
        val rad = deg * PI / 180.0
        Offset(center.x + (radius * cos(rad)).toFloat(), center.y - (radius * sin(rad)).toFloat())
    }

    /** Index of the point closest to [finger], or null if none is within [maxDistance]. */
    fun nearest(finger: Offset, points: List<Offset>, maxDistance: Float): Int? {
        if (!finger.isSpecified || points.isEmpty()) return null
        var best = -1
        var bestD = Float.MAX_VALUE
        points.forEachIndexed { i, p ->
            val d = (p - finger).getDistance()
            if (d < bestD) { bestD = d; best = i }
        }
        return if (best >= 0 && bestD <= maxDistance) best else null
    }
}

/**
 * Collapsed dock: 5 slots. Tap launches. Long-press starts the arc: the same pointer keeps
 * driving the selection until release (callbacks receive ROOT coordinates).
 */
@Composable
fun GlassDock(
    apps: List<AppInfo>,
    dimmed: Boolean,
    onBounds: (Rect) -> Unit,
    onTapApp: (AppInfo) -> Unit,
    onArcStart: () -> Unit,
    onArcMove: (Offset) -> Unit,
    onArcEnd: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = apps.take(DOCK_VISIBLE_SLOTS)
    var origin by remember { mutableStateOf(Offset.Zero) }
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTapApp)
    val start by rememberUpdatedState(onArcStart)
    val move by rememberUpdatedState(onArcMove)
    val end by rememberUpdatedState(onArcEnd)

    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .onGloballyPositioned {
                origin = it.positionInRoot()
                onBounds(Rect(it.positionInRoot(), it.size.toSize()))
            }
            .pointerInput(visible) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id)
                    if (longPress == null) {
                        // Released quickly (tap) or moved away (swipe, handled by the parent).
                        val change = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (change != null && !change.pressed) {
                            val cell = size.width / DOCK_VISIBLE_SLOTS.toFloat()
                            visible.getOrNull((change.position.x / cell).toInt())?.let { tap(it) }
                        }
                        return@awaitEachGesture
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    start()
                    move(origin + longPress.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) {
                            end(origin + change.position)
                            break
                        }
                        move(origin + change.position)
                    }
                }
            },
        shape = RoundedCornerShape(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 6.dp).alpha(if (dimmed) 0.35f else 1f)) {
            repeat(DOCK_VISIBLE_SLOTS) { slot ->
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                    visible.getOrNull(slot)?.let { Image(it.icon, it.label, Modifier.size(52.dp)) }
                }
            }
        }
    }
}

/** The semicircular fan that appears above the dock while the long-press is held. */
@Composable
fun ArcOverlay(
    apps: List<AppInfo>,
    center: Offset,
    radius: Float,
    points: List<Offset>,
    itemSize: Dp,
    influencePx: Float,
    liftPx: Float,
    finger: Offset,
    fingerActive: Boolean,
    activeIndex: Int?,
    progress: () -> Float,
) {
    Box(Modifier.fillMaxSize()) {
        // Glassy track the icons sit on.
        Canvas(Modifier.fillMaxSize()) {
            val p = progress().coerceIn(0f, 1f)
            val trackWidth = itemSize.toPx() * 1.35f
            drawArc(
                color = Color.White.copy(alpha = 0.10f * p),
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = trackWidth, cap = StrokeCap.Round),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.22f * p),
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        apps.forEachIndexed { i, app ->
            val end = points.getOrNull(i) ?: return@forEachIndexed
            ArcItem(app, end, center, itemSize, finger, fingerActive, influencePx, liftPx, progress)
        }

        // Name of the highlighted app, floating in the middle of the arc.
        val active = activeIndex?.let { apps.getOrNull(it) }
        if (active != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, (center.y - radius * 0.42f).roundToInt()) }
                    .graphicsLayer { alpha = progress().coerceIn(0f, 1f) },
                contentAlignment = Alignment.TopCenter,
            ) {
                GlassSurface(shape = RoundedCornerShape(50), strength = 1.2f) {
                    GlassText(
                        active.label,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        size = 15.sp,
                        weight = androidx.compose.ui.text.font.FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArcItem(
    app: AppInfo,
    end: Offset,
    center: Offset,
    size: Dp,
    finger: Offset,
    fingerActive: Boolean,
    influencePx: Float,
    liftPx: Float,
    progress: () -> Float,
) {
    val d = if (fingerActive && finger.isSpecified) (finger - end).getDistance() else Float.MAX_VALUE
    val targetG = if (d == Float.MAX_VALUE) 0f else exp(-(d / influencePx).pow(2))
    // Spring-smoothed "bubble" amount: 0 = resting, 1 = finger directly on it.
    val g by animateFloatAsState(
        targetValue = targetG,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "bubble",
    )
    val dirVec = end - center
    val len = dirVec.getDistance().coerceAtLeast(1f)
    val dir = Offset(dirVec.x / len, dirVec.y / len)

    Image(
        bitmap = app.icon,
        contentDescription = app.label,
        modifier = Modifier
            .zIndex(g)
            .size(size)
            .offset {
                val p = progress()
                val half = size.toPx() / 2f
                val x = center.x + (end.x - center.x) * p + dir.x * liftPx * g
                val y = center.y + (end.y - center.y) * p + dir.y * liftPx * g
                IntOffset((x - half).roundToInt(), (y - half).roundToInt())
            }
            .graphicsLayer {
                val p = progress()
                val s = (0.3f + 0.7f * p) * (1f + 0.85f * g)
                scaleX = s
                scaleY = s
                alpha = p.coerceIn(0f, 1f)
            },
    )
}
