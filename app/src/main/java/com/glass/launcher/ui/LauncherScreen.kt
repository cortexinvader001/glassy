package com.glass.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glass.launcher.LauncherViewModel
import com.glass.launcher.assistant.AssistantAction
import com.glass.launcher.assistant.AssistantViewModel
import com.glass.launcher.data.AppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Things only an Activity can do. */
interface LauncherActions {
    fun launchApp(app: AppInfo)
    fun openAppInfo(app: AppInfo)
    fun uninstall(app: AppInfo)
    fun openNotificationAccess()
    fun setWindowBlur(radiusPx: Int)
    fun setAlarm(hour: Int, minute: Int, label: String, days: List<Int>): Boolean
    fun setTimer(seconds: Int, label: String): Boolean
    /** Schedules a reminder notification; returns a human-readable result. */
    fun addReminder(text: String, atMillis: Long): String
    fun openSettingsPage(page: String): Boolean
}

/**
 * One animated value drives the three home "pages":
 *  -1 = search revealed, 0 = home, +1 = app drawer open.
 * Dragging follows the finger 1:1; releasing settles with a spring (velocity aware).
 */
@Stable
class PageState(private val scope: CoroutineScope) {
    val value = Animatable(0f)
    var drawerDistance = 1200f
    var searchDistance = 500f

    fun dragBy(dy: Float) {
        scope.launch {
            val cur = value.value
            val dist = if (cur < 0f || (cur == 0f && dy > 0f)) searchDistance else drawerDistance
            value.snapTo((cur - dy / dist).coerceIn(-1f, 1f))
        }
    }

    fun settle(velocityY: Float) {
        scope.launch {
            val v = value.value
            val vel = -velocityY / drawerDistance // + = moving toward the drawer
            val target = when {
                vel > 1.2f -> if (v < 0f) 0f else 1f
                vel < -1.2f -> if (v > 0f) 0f else -1f
                v > 0.35f -> 1f
                v < -0.30f -> -1f
                else -> 0f
            }
            value.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 300f), initialVelocity = vel)
        }
    }

    fun goTo(target: Float) {
        scope.launch { value.animateTo(target, spring(dampingRatio = 0.85f, stiffness = 320f)) }
    }
}

@Composable
fun LauncherScreen(vm: LauncherViewModel, assistantVm: AssistantViewModel, actions: LauncherActions) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val pinned by vm.pinnedApps.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val recents by vm.recentApps.collectAsStateWithLifecycle()
    val apiKeys by vm.apiKeys.collectAsStateWithLifecycle()
    val chat by assistantVm.messages.collectAsStateWithLifecycle()
    val chatBusy by assistantVm.busy.collectAsStateWithLifecycle()
    val wallpaper by vm.wallpaperState.collectAsStateWithLifecycle()

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val page = remember { PageState(scope) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    page.drawerDistance = rootSize.height * 0.55f + 1f
    page.searchDistance = rootSize.height * 0.22f + 1f

    var editorOpen by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }

    // ---- Assistant ---------------------------------------------------------------------------
    val executor = remember(vm, actions) { ActionExecutor(vm, actions) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // ---- Arc dock state ------------------------------------------------------------------
    var arcActive by remember { mutableStateOf(false) }
    var arcFinger by remember { mutableStateOf(Offset.Unspecified) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    val arcProgress by animateFloatAsState(
        targetValue = if (arcActive) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 220f),
        label = "arcProgress",
    )
    val arcRadius = minOf(rootSize.width * 0.38f, with(density) { 190.dp.toPx() })
    val arcCenter = Offset(dockBounds.center.x, dockBounds.top - with(density) { 22.dp.toPx() })
    val arcPoints = remember(pinned.size, arcCenter, arcRadius) { ArcGeometry.positions(arcCenter, arcRadius, pinned.size) }
    val arcSpacing = if (pinned.size > 1) arcRadius * 2.618f / (pinned.size - 1) else with(density) { 200.dp.toPx() }
    val hitRadius = (arcSpacing * 0.62f).coerceIn(with(density) { 44.dp.toPx() }, with(density) { 90.dp.toPx() })
    val arcItemSize = with(density) { (arcSpacing / density.density * 0.8f).coerceIn(36f, 52f).dp }
    val activeIndex = if (arcActive) ArcGeometry.nearest(arcFinger, arcPoints, hitRadius) else null

    // Home content (clock, stats, dock) fades away while the settings sheet is up.
    val homeVisibility by animateFloatAsState(
        targetValue = if (editorOpen) 0f else 1f,
        animationSpec = tween(180),
        label = "homeVisibility",
    )

    // ---- Derived visibility flags (avoid recomposing every animation frame) --------------
    val drawerVisible by remember { derivedStateOf { page.value.value > 0.001f } }
    val searchVisible by remember { derivedStateOf { page.value.value < -0.001f } }
    val searchOpen by remember { derivedStateOf { page.value.value < -0.9f } }

    LaunchedEffect(searchOpen) {
        if (!searchOpen) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    // Navigation-only actions (open app / settings page) run as soon as the assistant replies.
    LaunchedEffect(assistantVm, executor) {
        assistantVm.autoActions.collect { action: AssistantAction ->
            val result = executor.run(action)
            if (result.ok) page.goTo(0f) else assistantVm.postError(result.text)
        }
    }

    // Real wallpaper blur behind the window while the drawer / search are revealed (Android 12+).
    LaunchedEffect(page) {
        snapshotFlow {
            val v = page.value.value
            ((v.coerceAtLeast(0f) * 90f + (-v).coerceAtLeast(0f) * 30f).toInt() / 3) * 3
        }.distinctUntilChanged().collect { actions.setWindowBlur(it) }
    }

    LaunchedEffect(Unit) {
        vm.homeEvents.collect {
            editorOpen = false
            menuApp = null
            arcActive = false
            page.goTo(0f)
        }
    }

    BackHandler(enabled = true) {
        when {
            editorOpen -> editorOpen = false
            menuApp != null -> menuApp = null
            page.value.value != 0f -> page.goTo(0f)
            else -> Unit // a launcher never "closes"
        }
    }

    CompositionLocalProvider(
        LocalGlassWallpaper provides wallpaper.wallpaper,
        LocalRootSize provides rootSize,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { rootSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (page.value.value < -0.5f) page.goTo(0f) },
                        onLongPress = { offset ->
                            val inHomeArea = offset.y < dockBounds.top - with(density) { 110.dp.toPx() }
                            if (page.value.value == 0f && !arcActive && menuApp == null && inHomeArea) {
                                editorOpen = true
                            }
                        },
                    )
                }
                .draggable(
                    state = rememberDraggableState { page.dragBy(it) },
                    orientation = Orientation.Vertical,
                    enabled = !arcActive && !editorOpen && menuApp == null,
                    onDragStopped = { velocity -> page.settle(velocity) },
                ),
        ) {
            // ===== Home layer ======================================================================
            if (!searchOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val d = page.value.value.coerceAtLeast(0f)
                        val s = (-page.value.value).coerceAtLeast(0f)
                        alpha = (1f - d * 1.4f).coerceIn(0f, 1f) * (1f - s * 1.6f).coerceIn(0f, 1f) * homeVisibility
                        scaleX = 1f - 0.05f * d
                        scaleY = 1f - 0.05f * d
                        translationY = s * 36.dp.toPx()
                    },
            ) {
                ClockBlock(
                    clock = vm.clock,
                    use24Hour = prefs.use24Hour,
                    color = Color(prefs.homeTextColor),
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 26.dp, top = 18.dp),
                )
                if (prefs.showStats) {
                    StatsBlock(
                        statsFlow = vm.stats,
                        color = Color(prefs.homeTextColor),
                        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 26.dp, top = 20.dp),
                    )
                }
                MusicWidget(
                    musicFlow = vm.music,
                    onEnableAccess = actions::openNotificationAccess,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(top = if (prefs.showStats) 176.dp else 84.dp),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                ) {
                    GlassDock(
                        apps = pinned,
                        dimmed = arcActive,
                        onBounds = { dockBounds = it },
                        onTapApp = { actions.launchApp(it) },
                        onArcStart = { if (pinned.isNotEmpty()) arcActive = true },
                        onArcMove = { arcFinger = it },
                        onArcEnd = { pos ->
                            val idx = ArcGeometry.nearest(pos, arcPoints, hitRadius)
                            arcActive = false
                            arcFinger = Offset.Unspecified
                            if (idx != null) pinned.getOrNull(idx)?.let { actions.launchApp(it) }
                        },
                    )
                }
            }

            }

            // ===== Scrim ===========================================================================
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val d = page.value.value.coerceAtLeast(0f)
                    val s = (-page.value.value).coerceAtLeast(0f)
                    val a = 0.40f * d + 0.18f * s + 0.30f * arcProgress
                    drawRect(Color.Black.copy(alpha = a.coerceIn(0f, 0.8f)))
                },
            )

            // ===== Arc =============================================================================
            if (arcActive || arcProgress > 0.01f) {
                ArcOverlay(
                    apps = pinned,
                    center = arcCenter,
                    radius = arcRadius,
                    points = arcPoints,
                    itemSize = arcItemSize,
                    influencePx = with(density) { 70.dp.toPx() },
                    liftPx = with(density) { 22.dp.toPx() },
                    finger = arcFinger,
                    fingerActive = arcActive,
                    activeIndex = activeIndex,
                    progress = { arcProgress },
                )
            }

            // ===== Drawer ==========================================================================
            if (drawerVisible) {
                AppDrawer(
                    apps = apps,
                    recents = recents,
                    style = DrawerStyle(prefs.drawerColumns, prefs.drawerIconSize, prefs.drawerLabelSize, prefs.drawerGlass),
                    onOpenSettings = { editorOpen = true },
                    page = page,
                    progress = { page.value.value.coerceIn(0f, 1f) },
                    onLaunch = { actions.launchApp(it) },
                    onLongPress = { menuApp = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = page.value.value.coerceIn(0f, 1f)
                            alpha = (p * 1.6f).coerceIn(0f, 1f)
                            translationY = (1f - p) * size.height * 0.12f
                            scaleX = 0.94f + 0.06f * p
                            scaleY = 0.94f + 0.06f * p
                        },
                )
            }

            // ===== Search -> AI assistant =========================================================
            if (searchVisible) {
                AssistantPanel(
                    messages = chat,
                    busy = chatBusy,
                    hasKeys = apiKeys.any { it.enabled },
                    searchOpen = searchOpen,
                    onSend = { assistantVm.send(it) },
                    onConfirm = { m ->
                        val results = m.actions.map { executor.run(it) }
                        assistantVm.markResolved(
                            m.id, true,
                            results.joinToString("\n") { (if (it.ok) "✓ " else "✗ ") + it.text },
                        )
                    },
                    onDismissActions = { m -> assistantVm.markResolved(m.id, false, null) },
                    onClear = { assistantVm.clear() },
                    onOpenSettings = { page.goTo(0f); editorOpen = true },
                    modifier = Modifier.graphicsLayer {
                        val sp = (-page.value.value).coerceIn(0f, 1f)
                        alpha = sp
                        translationY = -(1f - sp) * 70.dp.toPx()
                    },
                )
            }

            // ===== App long-press menu =============================================================
            menuApp?.let { app ->
                AppMenu(
                    app = app,
                    pinned = pinned.any { it.key == app.key },
                    onTogglePin = {
                        if (pinned.any { it.key == app.key }) vm.unpin(app.key) else vm.pin(app)
                        menuApp = null
                    },
                    onInfo = { actions.openAppInfo(app); menuApp = null },
                    onUninstall = { actions.uninstall(app); menuApp = null },
                    onDismiss = { menuApp = null },
                )
            }

            // ===== Dock / settings editor ==========================================================
            AnimatedVisibility(
                visible = editorOpen,
                enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 0.8f, stiffness = 320f)) { it / 3 },
                exit = fadeOut(tween(150)) + slideOutVertically { it / 3 },
            ) {
                EditSheet(
                    pinned = pinned,
                    allApps = apps,
                    prefs = prefs,
                    aiModel = prefs.aiModel,
                    aiBaseUrl = prefs.aiBaseUrl,
                    apiKeys = apiKeys,
                    onSetModel = { vm.setAiModel(it) },
                    onSetBaseUrl = { vm.setAiBaseUrl(it) },
                    onAddKey = { vm.addApiKey(it) },
                    onRemoveKey = { vm.removeApiKey(it) },
                    onToggleKey = { id, on -> vm.setApiKeyEnabled(id, on) },
                    onPrefsChange = { vm.savePrefs(it) },
                    onMove = { key, delta -> vm.movePinned(key, delta) },
                    onRemove = { vm.unpin(it) },
                    onAdd = { vm.pin(it) },
                    onUse24Hour = { vm.setUse24Hour(it) },
                    onShowStats = { vm.setShowStats(it) },
                    onClose = { editorOpen = false },
                )
            }
        }
    }
}
