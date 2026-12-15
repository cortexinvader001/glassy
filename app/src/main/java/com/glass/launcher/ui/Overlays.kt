package com.glass.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glass.launcher.data.ApiKey
import com.glass.launcher.data.AppInfo
import com.glass.launcher.data.LauncherPrefs
import kotlin.math.roundToInt

/** Visual-only search bar for the MVP (no input, no results). */
@Composable
fun SearchBar(modifier: Modifier = Modifier) {
    GlassSurface(
        modifier = modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(27.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, tint = Color.White.copy(0.8f), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            GlassText("Search", size = 16.sp, color = Color.White.copy(0.65f))
        }
    }
}

/** Long-press menu for an app in the drawer. */
@Composable
fun AppMenu(
    app: AppInfo,
    pinned: Boolean,
    onTogglePin: () -> Unit,
    onInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scale = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 400f)) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier
                .width(264.dp)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceIn(0f, 1f) }
                .pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(28.dp),
            strength = 1.4f,
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    Image(app.icon, null, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    GlassText(app.label, size = 16.sp, weight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                }
                MenuRow(if (pinned) "Remove from dock" else "Add to dock", onTogglePin)
                MenuRow("App info", onInfo)
                MenuRow("Uninstall", onUninstall, danger = true)
            }
        }
    }
}

@Composable
private fun MenuRow(text: String, onClick: () -> Unit, danger: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
    ) {
        GlassText(text, size = 15.sp, color = if (danger) Color(0xFFFF8A80) else Color.White)
    }
}

/** Dock + launcher settings editor (long-press empty home screen). */
@Composable
fun EditSheet(
    pinned: List<AppInfo>,
    allApps: List<AppInfo>,
    prefs: LauncherPrefs,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: (AppInfo) -> Unit,
    onUse24Hour: (Boolean) -> Unit,
    onShowStats: (Boolean) -> Unit,
    aiModel: String,
    aiBaseUrl: String,
    apiKeys: List<ApiKey>,
    onSetModel: (String) -> Unit,
    onSetBaseUrl: (String) -> Unit,
    onAddKey: (String) -> Unit,
    onRemoveKey: (String) -> Unit,
    onToggleKey: (String, Boolean) -> Unit,
    onPrefsChange: (LauncherPrefs) -> Unit,
    onClose: () -> Unit,
) {
    val pinnedKeys = remember(pinned) { pinned.map { it.key }.toSet() }
    val available = remember(allApps, pinnedKeys) { allApps.filter { it.key !in pinnedKeys } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        GlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp)
                .heightIn(max = 580.dp)
                .pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(34.dp),
            strength = 1.4f,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp)) {
                MiniText("settings", size = 18.sp, letterSpacing = 2.4.sp)
                Spacer(Modifier.height(16.dp))
                MiniText("dock", size = 14.sp, letterSpacing = 2.sp)
                Spacer(Modifier.height(2.dp))
                GlassText(
                    "First five show in the dock. Long-press it to fan out all of them.",
                    size = 12.sp, color = Color.White.copy(0.6f), maxLines = 2,
                )
                Spacer(Modifier.height(10.dp))

                if (pinned.isEmpty()) {
                    GlassText("Nothing pinned yet — add apps below.", size = 13.sp, color = Color.White.copy(0.7f))
                }
                pinned.forEachIndexed { i, app ->
                    if (i == DOCK_VISIBLE_SLOTS) {
                        Spacer(Modifier.height(4.dp))
                        MiniText("arc only", size = 10.sp, color = Color.White.copy(0.5f), letterSpacing = 1.6.sp)
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(app.icon, null, Modifier.size(36.dp))
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.weight(1f)) { GlassText(app.label, size = 14.sp) }
                        SmallButton(Icons.Rounded.KeyboardArrowUp) { onMove(app.key, -1) }
                        Spacer(Modifier.width(6.dp))
                        SmallButton(Icons.Rounded.KeyboardArrowDown) { onMove(app.key, 1) }
                        Spacer(Modifier.width(6.dp))
                        SmallButton(Icons.Rounded.Close) { onRemove(app.key) }
                    }
                }

                Spacer(Modifier.height(16.dp))
                MiniText("add", size = 14.sp, letterSpacing = 2.sp)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(available, key = { it.key }) { app ->
                        Column(
                            Modifier.width(60.dp).clip(RoundedCornerShape(14.dp)).clickable { onAdd(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(app.icon, null, Modifier.size(46.dp))
                            GlassText(app.label, size = 10.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                AiSection(aiModel, aiBaseUrl, apiKeys, onSetModel, onSetBaseUrl, onAddKey, onRemoveKey, onToggleKey)

                Spacer(Modifier.height(18.dp))
                MiniText("launcher", size = 14.sp, letterSpacing = 2.sp)
                ToggleRow("24-hour clock", prefs.use24Hour, onUse24Hour)
                ToggleRow("System stats", prefs.showStats, onShowStats)

                Spacer(Modifier.height(18.dp))
                AppearanceSection(prefs, onPrefsChange)
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { GlassText(label, size = 14.sp) }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SmallButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}


/** Assistant settings: model, endpoint and the pool of API keys the router rotates through. */
@Composable
private fun AiSection(
    model: String,
    baseUrl: String,
    keys: List<ApiKey>,
    onSetModel: (String) -> Unit,
    onSetBaseUrl: (String) -> Unit,
    onAddKey: (String) -> Unit,
    onRemoveKey: (String) -> Unit,
    onToggleKey: (String, Boolean) -> Unit,
) {
    var modelText by remember(model) { mutableStateOf(model) }
    var urlText by remember(baseUrl) { mutableStateOf(baseUrl) }
    var newKey by remember { mutableStateOf("") }

    Column {
        MiniText("assistant", size = 14.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))

        GlassText("Model", size = 12.sp, color = Color.White.copy(0.6f))
        Spacer(Modifier.height(4.dp))
        FieldBox {
            GlassField(
                value = modelText,
                onValueChange = { modelText = it },
                placeholder = "agnes-1.5-flash",
                onImeAction = { onSetModel(modelText) },
                onFocusLost = { if (modelText.trim() != model) onSetModel(modelText) },
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("agnes-1.5-flash") { onSetModel("agnes-1.5-flash") }
            PillButton("agnes-2.0-flash") { onSetModel("agnes-2.0-flash") }
        }

        Spacer(Modifier.height(10.dp))
        GlassText("Endpoint", size = 12.sp, color = Color.White.copy(0.6f))
        Spacer(Modifier.height(4.dp))
        FieldBox {
            GlassField(
                value = urlText,
                onValueChange = { urlText = it },
                placeholder = "https://apihub.agnes-ai.com/v1",
                onImeAction = { onSetBaseUrl(urlText) },
                onFocusLost = { if (urlText.trim() != baseUrl) onSetBaseUrl(urlText) },
            )
        }

        Spacer(Modifier.height(10.dp))
        GlassText(
            "API keys — requests rotate across enabled keys and fail over automatically if one is rate-limited or rejected.",
            size = 12.sp, color = Color.White.copy(0.6f), maxLines = 3,
        )
        Spacer(Modifier.height(6.dp))
        keys.forEach { k ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    GlassText(k.label, size = 14.sp)
                    GlassText(mask(k.key), size = 11.sp, color = Color.White.copy(0.55f))
                }
                Switch(checked = k.enabled, onCheckedChange = { onToggleKey(k.id, it) })
                Spacer(Modifier.width(6.dp))
                SmallButton(Icons.Rounded.Close) { onRemoveKey(k.id) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldBox(Modifier.weight(1f)) {
                GlassField(
                    value = newKey,
                    onValueChange = { newKey = it },
                    placeholder = "Paste API key",
                    password = true,
                    onImeAction = { if (newKey.isNotBlank()) { onAddKey(newKey); newKey = "" } },
                )
            }
            Spacer(Modifier.width(8.dp))
            PillButton("Add") { if (newKey.isNotBlank()) { onAddKey(newKey); newKey = "" } }
        }
    }
}

private fun mask(key: String): String =
    if (key.length <= 8) "••••••••" else key.take(4) + "…" + key.takeLast(4)


private val TextSwatches = listOf(
    0xFFFFFFFF.toInt(), // white
    0xFFFFE0B2.toInt(), // warm
    0xFFFFC107.toInt(), // amber
    0xFFFF8A80.toInt(), // coral
    0xFFFF80AB.toInt(), // pink
    0xFFD1B3FF.toInt(), // lavender
    0xFF80D8FF.toInt(), // sky
    0xFF9DFFD0.toInt(), // mint
    0xFFD4FF7A.toInt(), // lime
    0xFF1A1A1A.toInt(), // ink
)

private fun parseHexColor(input: String): Int? {
    val clean = input.trim().removePrefix("#")
    val v = clean.toLongOrNull(16) ?: return null
    return when (clean.length) {
        6 -> (0xFF000000L or v).toInt()
        8 -> v.toInt()
        else -> null
    }
}

/** Home text colour + app drawer size/glass options. */
@Composable
private fun AppearanceSection(prefs: LauncherPrefs, onChange: (LauncherPrefs) -> Unit) {
    var hex by remember(prefs.homeTextColor) { mutableStateOf("#%06X".format(prefs.homeTextColor and 0xFFFFFF)) }
    fun applyHex() { parseHexColor(hex)?.let { onChange(prefs.copy(homeTextColor = it)) } }

    Column {
        MiniText("appearance", size = 14.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))

        GlassText("Home text colour (clock, date, stats)", size = 12.sp, color = Color.White.copy(0.6f))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextSwatches.forEach { c ->
                val selected = prefs.homeTextColor == c
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(if (selected) 2.5.dp else 1.dp, Color.White.copy(if (selected) 1f else 0.35f), CircleShape)
                        .clickable { onChange(prefs.copy(homeTextColor = c)) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldBox(Modifier.weight(1f)) {
                GlassField(value = hex, onValueChange = { hex = it }, placeholder = "#RRGGBB", onImeAction = { applyHex() })
            }
            Spacer(Modifier.width(8.dp))
            PillButton("Apply") { applyHex() }
        }

        Spacer(Modifier.height(16.dp))
        GlassText("App drawer", size = 12.sp, color = Color.White.copy(0.6f))
        SliderRow("Columns", prefs.drawerColumns, 3..6) { onChange(prefs.copy(drawerColumns = it)) }
        SliderRow("Icon size", prefs.drawerIconSize, 40..84) { onChange(prefs.copy(drawerIconSize = it)) }
        SliderRow("Label size", prefs.drawerLabelSize, 8..15) { onChange(prefs.copy(drawerLabelSize = it)) }
        ToggleRow("Glass tile behind icons", prefs.drawerGlass) { onChange(prefs.copy(drawerGlass = it)) }

        Spacer(Modifier.height(12.dp))
        PillButton("Reset appearance") {
            val d = LauncherPrefs()
            onChange(
                prefs.copy(
                    homeTextColor = d.homeTextColor,
                    drawerColumns = d.drawerColumns,
                    drawerIconSize = d.drawerIconSize,
                    drawerLabelSize = d.drawerLabelSize,
                    drawerGlass = d.drawerGlass,
                ),
            )
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Int, range: IntRange, onCommit: (Int) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { GlassText(label, size = 14.sp) }
            GlassText(v.roundToInt().toString(), size = 13.sp, color = Color.White.copy(0.7f))
        }
        Slider(
            value = v,
            onValueChange = { v = it },
            onValueChangeFinished = { onCommit(v.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}
