package com.glass.launcher.assistant

import java.util.Calendar

/** Things the assistant can ask the launcher to do. Navigation-only actions run immediately; the rest need a tap on Confirm. */
sealed interface AssistantAction {
    val needsConfirm: Boolean get() = true
    fun describe(): String

    data class OpenApp(val name: String) : AssistantAction {
        override val needsConfirm: Boolean get() = false
        override fun describe() = "Open $name"
    }

    data class OpenSetting(val page: String) : AssistantAction {
        override val needsConfirm: Boolean get() = false
        override fun describe() = "Open $page settings"
    }

    data class SetAlarm(val hour: Int, val minute: Int, val label: String, val days: List<Int>) : AssistantAction {
        override fun describe(): String {
            val time = "%02d:%02d".format(hour, minute)
            val d = if (days.isEmpty()) "" else " · " + days.joinToString(", ") { dayName(it) }
            return "Alarm · $time" + (if (label.isNotBlank()) " · $label" else "") + d
        }
    }

    data class SetTimer(val seconds: Int, val label: String) : AssistantAction {
        override fun describe(): String {
            val t = when {
                seconds % 3600 == 0 -> "${seconds / 3600} h"
                seconds % 60 == 0 -> "${seconds / 60} min"
                else -> "$seconds sec"
            }
            return "Timer · $t" + if (label.isNotBlank()) " · $label" else ""
        }
    }

    data class AddReminder(val text: String, val atMillis: Long) : AssistantAction {
        override fun describe(): String {
            val z = java.time.Instant.ofEpochMilli(atMillis).atZone(java.time.ZoneId.systemDefault())
            val f = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
            return "Reminder · ${z.format(f)} · $text"
        }
    }

    data class DockAdd(val name: String) : AssistantAction {
        override fun describe() = "Add $name to dock"
    }

    data class DockRemove(val name: String) : AssistantAction {
        override fun describe() = "Remove $name from dock"
    }

    data class LauncherSetting(val setting: String, val value: Boolean) : AssistantAction {
        override fun describe(): String {
            val n = when (setting) { "clock_24h" -> "24-hour clock"; "show_stats" -> "System stats"; else -> setting }
            return "$n: " + if (value) "on" else "off"
        }
    }
}

private fun dayName(calendarDay: Int): String = when (calendarDay) {
    Calendar.MONDAY -> "Mon"; Calendar.TUESDAY -> "Tue"; Calendar.WEDNESDAY -> "Wed"
    Calendar.THURSDAY -> "Thu"; Calendar.FRIDAY -> "Fri"; Calendar.SATURDAY -> "Sat"
    else -> "Sun"
}
