package com.glass.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glass.launcher.data.AppInfo
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MAX_RECENTS = 8

/** User-adjustable drawer look (Settings → appearance). */
data class DrawerStyle(val columns: Int, val iconSize: Int, val labelSize: Int, val glass: Boolean)

@Composable
fun AppDrawer(
    apps: List<AppInfo>,
    recents: List<AppInfo>,
    page: PageState,
    progress: () -> Float,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    onOpenSettings: () -> Unit,
    style: DrawerStyle,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var bubbleLetter by remember { mutableStateOf<String?>(null) }

    // Lets "pull down at the top of the list" close the drawer, following the finger.
    val connection = remember(page) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                return if (source == NestedScrollSource.UserInput && page.value.value < 0.999f) {
                    page.dragBy(available.y)
                    Offset(0f, available.y)
                } else Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                return if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    page.dragBy(available.y)
                    Offset(0f, available.y)
                } else Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                return if (page.value.value < 0.999f) {
                    page.settle(available.y)
                    available
                } else Velocity.Zero
            }
        }
    }

    val recentItems = remember(recents) { recents.take(MAX_RECENTS) }

    // Lazy-grid index where the "All Apps" icons start:
    //   with recents:    [Recent title][recents…][All title][apps…]
    //   without recents: [All title][apps…]
    val allStart = if (recentItems.isNotEmpty()) recentItems.size + 2 else 1

    // Letters that actually exist, each with the grid index of its first app.
    val letters: List<Pair<String, Int>> = remember(apps, allStart) {
        val firstIndex = LinkedHashMap<String, Int>()
        apps.forEachIndexed { i, app ->
            val c = app.label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
            val letter = if (c != null && c in 'A'..'Z') c.toString() else "#"
            if (letter !in firstIndex) firstIndex[letter] = allStart + i
        }
        firstIndex.entries
            .sortedWith(compareBy({ it.key == "#" }, { it.key }))
            .map { it.key to it.value }
    }

    Box(
        modifier
            .nestedScroll(connection)
            .pointerInput(Unit) { detectTapGestures { } }, // swallow taps so the home screen underneath stays inert
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(style.columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().padding(top = top + 68.dp),
            contentPadding = PaddingValues(start = 12.dp, end = 30.dp, top = 4.dp, bottom = bottom + 28.dp),
        ) {
            if (recentItems.isNotEmpty()) {
                item(key = "title_recent", span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Recent Apps") }
                items(recentItems, key = { "recent:" + it.key }) { app ->
                    DrawerIcon(app, "recent:" + app.key, gridState, progress, style, { onLaunch(app) }, { onLongPress(app) })
                }
            }
            item(key = "title_all", span = { GridItemSpan(maxLineSpan) }) { SectionTitle("All Apps") }
            items(apps, key = { "all:" + it.key }) { app ->
                DrawerIcon(app, "all:" + app.key, gridState, progress, style, { onLaunch(app) }, { onLongPress(app) })
            }
        }

        // Settings button (top-right).
        GlassSurface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = top + 12.dp, end = 20.dp)
                .size(46.dp)
                .clickable(onClick = onOpenSettings),
            shape = CircleShape,
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = "Launcher settings", tint = Color.White, modifier = Modifier.size(24.dp))
        }

        // A–Z side scroller.
        if (letters.size > 1) {
            AlphabetScroller(
                letters = letters,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = top + 68.dp, bottom = bottom + 16.dp, end = 2.dp),
                onSelect = { index -> scope.launch { gridState.scrollToItem(index) } },
                onActive = { bubbleLetter = it },
            )
        }

        // Big letter bubble while scrubbing.
        bubbleLetter?.let { letter ->
            GlassSurface(
                modifier = Modifier.align(Alignment.Center).size(84.dp),
                shape = CircleShape,
                strength = 1.4f,
                contentAlignment = Alignment.Center,
            ) {
                GlassText(letter, size = 38.sp, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    GlassText(
        text,
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, bottom = 6.dp),
        size = 18.sp,
        weight = FontWeight.Medium,
    )
}

@Composable
private fun AlphabetScroller(
    letters: List<Pair<String, Int>>,
    modifier: Modifier,
    onSelect: (Int) -> Unit,
    onActive: (String?) -> Unit,
) {
    var heightPx by remember { mutableStateOf(1) }
    var activeIdx by remember { mutableStateOf(-1) }
    val haptic = LocalHapticFeedback.current

    fun pick(y: Float) {
        val idx = ((y / heightPx) * letters.size).toInt().coerceIn(0, letters.lastIndex)
        if (idx != activeIdx) {
            activeIdx = idx
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(letters[idx].second)
            onActive(letters[idx].first)
        }
    }

    fun release() {
        activeIdx = -1
        onActive(null)
    }

    Column(
        modifier
            .onSizeChanged { heightPx = it.height.coerceAtLeast(1) }
            .pointerInput(letters) {
                detectTapGestures(onPress = { offset ->
                    pick(offset.y)
                    tryAwaitRelease()
                    release()
                })
            }
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { offset -> pick(offset.y) },
                    onDragEnd = { release() },
                    onDragCancel = { release() },
                ) { change, _ ->
                    change.consume()
                    pick(change.position.y)
                }
            }
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        letters.forEachIndexed { i, (letter, _) ->
            GlassText(
                text = letter,
                modifier = Modifier.padding(vertical = 1.5.dp),
                size = 11.sp,
                weight = if (i == activeIdx) FontWeight.Bold else FontWeight.Medium,
                color = Color.White.copy(alpha = if (i == activeIdx) 1f else 0.6f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerIcon(
    app: AppInfo,
    itemKey: String,
    gridState: LazyGridState,
    progress: () -> Float,
    style: DrawerStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "press",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .graphicsLayer {
                // Bubble effect: icons shrink and fade toward the top/bottom edges of the viewport.
                var s = 1f
                var a = 1f
                val layout = gridState.layoutInfo
                val info = layout.visibleItemsInfo.firstOrNull { it.key == itemKey }
                val vp = layout.viewportSize.height.toFloat()
                if (info != null && vp > 0f) {
                    val centerY = info.offset.y + info.size.height / 2f
                    val dist = (abs(centerY - vp / 2f) / (vp / 2f)).coerceIn(0f, 1f)
                    s = 1f - 0.24f * dist * dist
                    a = 1f - 0.45f * dist * dist
                }
                val intro = 0.72f + 0.28f * progress().coerceIn(0f, 1f)
                scaleX = s * pressScale * intro
                scaleY = s * pressScale * intro
                alpha = a
            }
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Never let the icon be wider than its grid cell, whatever the user picked.
        val room = if (style.glass) 22.dp else 8.dp
        val icon: Dp = maxOf(32.dp, minOf(style.iconSize.dp, maxWidth - room))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (style.glass) {
                GlassSurface(
                    modifier = Modifier.size(icon + 16.dp),
                    shape = RoundedCornerShape(icon * 0.32f),
                    strength = 0.9f,
                    elevation = 6.dp,
                    contentAlignment = Alignment.Center,
                ) {
                    Image(app.icon, app.label, Modifier.size(icon))
                }
            } else {
                Image(app.icon, app.label, Modifier.size(icon))
            }
            GlassText(
                app.label,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                size = style.labelSize.sp,
            )
        }
    }
}
