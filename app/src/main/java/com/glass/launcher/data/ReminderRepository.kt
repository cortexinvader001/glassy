package com.glass.launcher.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.glass.launcher.ReminderReceiver
import org.json.JSONArray
import org.json.JSONObject

data class Reminder(val id: Long, val atMillis: Long, val text: String)

/** Reminders stored locally and fired through AlarmManager -> notification. */
class ReminderRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun all(): List<Reminder> = try {
        val arr = JSONArray(prefs.getString("items", "[]"))
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Reminder(o.getLong("id"), o.getLong("at"), o.getString("text"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { r -> arr.put(JSONObject().put("id", r.id).put("at", r.atMillis).put("text", r.text)) }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    /** Returns true when scheduled at the exact time (false = system may delay it a little). */
    fun add(text: String, atMillis: Long): Boolean {
        val id = prefs.getLong("next_id", 1L)
        prefs.edit().putLong("next_id", id + 1).apply()
        val reminder = Reminder(id, atMillis, text)
        save(all() + reminder)
        return schedule(reminder)
    }

    fun remove(id: Long) = save(all().filter { it.id != id })

    /** Alarms are lost on reboot; the launcher process restarts at boot and calls this. */
    fun rescheduleAll() {
        val now = System.currentTimeMillis()
        val keep = all().filter { it.atMillis > now - 24 * 3_600_000L }
        save(keep)
        keep.forEach { schedule(it.copy(atMillis = maxOf(it.atMillis, now + 3_000L))) }
    }

    private fun schedule(r: Reminder): Boolean {
        val pi = PendingIntent.getBroadcast(
            context,
            r.id.toInt(),
            Intent(context, ReminderReceiver::class.java).putExtra("id", r.id).putExtra("text", r.text),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return if (alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.atMillis, pi)
            true
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.atMillis, pi)
            false
        }
    }

    companion object {
        const val CHANNEL_ID = "reminders"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }
}
