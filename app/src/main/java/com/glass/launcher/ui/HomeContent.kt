package com.glass.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glass.launcher.data.SystemStats
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ClockBlock(
    clock: StateFlow<LocalDateTime>,
    use24Hour: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    val now by clock.collectAsStateWithLifecycle()
    val locale = Locale.getDefault()
    val timeFmt = remember(use24Hour) { DateTimeFormatter.ofPattern(if (use24Hour) "HH:mm" else "h:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEEE, d MMM", locale) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = now.format(timeFmt),
                color = color,
                fontSize = 34.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-0.5).sp,
                style = TextStyle(shadow = SoftShadow),
            )
            if (!use24Hour) {
                Spacer(Modifier.width(5.dp))
                MiniText(if (now.hour < 12) "am" else "pm", size = 12.sp, color = color, modifier = Modifier.padding(bottom = 7.dp))
            }
        }
        MiniText(
            text = now.format(dateFmt).lowercase(locale),
            size = 12.sp,
            letterSpacing = 1.2.sp,
            color = color.copy(alpha = 0.85f),
        )
    }
}

@Composable
fun StatsBlock(statsFlow: StateFlow<SystemStats?>, modifier: Modifier = Modifier, color: Color = Color.White) {
    val stats by statsFlow.collectAsStateWithLifecycle()
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val s = stats
        if (s == null) {
            StatLine("sys", "…", color)
            return@Column
        }
        StatLine("bat", "${s.batteryPercent}%" + if (s.charging) " ↯" else "", color)
        StatLine("temp", s.batteryTempC?.let { "%.1f°c".format(it) } ?: "—", color)
        StatLine("ram", "${gb(s.ramUsed)} / ${gb(s.ramTotal)} gb", color)
        StatLine("disk", "${gb(s.storageUsed, 0)} / ${gb(s.storageTotal, 0)} gb", color)
        StatLine(if (s.cpuIsAppOnly) "cpu·app" else "cpu", s.cpuPercent?.let { "$it%" } ?: "…", color)
        val bars = if (s.network.level >= 0) "▁▂▄▆█".take(s.network.level + 1) else ""
        StatLine("net", (s.network.label + " " + bars).trim(), color)
        StatLine("up", uptime(s.uptimeMs), color)
    }
}

@Composable
private fun StatLine(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MiniText(label, size = 10.sp, color = color.copy(alpha = 0.55f))
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            color = color.copy(alpha = 0.94f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(shadow = SoftShadow),
        )
    }
}

private fun gb(bytes: Long, decimals: Int = 1): String =
    String.format(Locale.US, "%.${decimals}f", bytes / 1_073_741_824.0)

private fun uptime(ms: Long): String {
    val totalMin = ms / 60_000
    val d = totalMin / 1440
    val h = (totalMin % 1440) / 60
    val m = totalMin % 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}
