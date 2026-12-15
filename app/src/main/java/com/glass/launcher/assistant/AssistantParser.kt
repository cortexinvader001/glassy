package com.glass.launcher.assistant

import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar

data class ParsedReply(val text: String, val actions: List<AssistantAction>, val warnings: List<String>)

/** The model is told to answer with JSON; this reads it defensively and falls back to plain text. */
object AssistantParser {
    fun parse(raw: String): ParsedReply {
        val cleaned = raw.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return ParsedReply(cleaned, emptyList(), emptyList())
        return try {
            val obj = JSONObject(cleaned.substring(start, end + 1))
            val reply = obj.optString("reply", "").trim()
            val arr = obj.optJSONArray("actions")
            val actions = mutableListOf<AssistantAction>()
            val warnings = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    parseAction(o, warnings)?.let { actions += it }
                }
            }
            ParsedReply(reply.ifEmpty { if (actions.isEmpty()) cleaned else "Okay." }, actions, warnings)
        } catch (e: Exception) {
            ParsedReply(cleaned, emptyList(), emptyList())
        }
    }

    private fun parseAction(o: JSONObject, warnings: MutableList<String>): AssistantAction? {
        when (o.optString("type")) {
            "open_app" -> {
                val name = o.optString("name").trim()
                return if (name.isEmpty()) null else AssistantAction.OpenApp(name)
            }
            "open_setting" -> return AssistantAction.OpenSetting(o.optString("page", "general").trim().ifEmpty { "general" })
            "set_alarm" -> {
                val h = o.optInt("hour", -1)
                val m = o.optInt("minute", -1)
                if (h !in 0..23 || m !in 0..59) { warnings += "I couldn't read the alarm time."; return null }
                val days = mutableListOf<Int>()
                o.optJSONArray("days")?.let { a ->
                    for (i in 0 until a.length()) dayFromName(a.optString(i))?.let { days += it }
                }
                return AssistantAction.SetAlarm(h, m, o.optString("label", "").trim(), days.distinct())
            }
            "set_timer" -> {
                val s = o.optInt("seconds", -1)
                if (s !in 1..86_400) { warnings += "I couldn't read the timer length."; return null }
                return AssistantAction.SetTimer(s, o.optString("label", "").trim())
            }
            "add_reminder" -> {
                val text = o.optString("text").trim()
                val at = o.optString("at").trim()
                if (text.isEmpty()) return null
                val millis = try {
                    LocalDateTime.parse(at.take(16)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                } catch (e: Exception) {
                    warnings += "I couldn't read the reminder time."
                    return null
                }
                if (millis <= System.currentTimeMillis()) { warnings += "That reminder time has already passed."; return null }
                return AssistantAction.AddReminder(text, millis)
            }
            "dock_add" -> return o.optString("name").trim().takeIf { it.isNotEmpty() }?.let { AssistantAction.DockAdd(it) }
            "dock_remove" -> return o.optString("name").trim().takeIf { it.isNotEmpty() }?.let { AssistantAction.DockRemove(it) }
            "launcher_setting" -> {
                val setting = o.optString("setting")
                if (setting != "clock_24h" && setting != "show_stats") return null
                return AssistantAction.LauncherSetting(setting, o.optBoolean("value", true))
            }
        }
        return null
    }

    private fun dayFromName(name: String): Int? = when (name.trim().lowercase().take(3)) {
        "mon" -> Calendar.MONDAY; "tue" -> Calendar.TUESDAY; "wed" -> Calendar.WEDNESDAY
        "thu" -> Calendar.THURSDAY; "fri" -> Calendar.FRIDAY; "sat" -> Calendar.SATURDAY
        "sun" -> Calendar.SUNDAY
        else -> null
    }
}
