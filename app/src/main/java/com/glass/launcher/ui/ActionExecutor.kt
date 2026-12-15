package com.glass.launcher.ui

import com.glass.launcher.LauncherViewModel
import com.glass.launcher.assistant.AssistantAction
import com.glass.launcher.data.AppInfo

data class ActionResult(val ok: Boolean, val text: String)

/** Carries out assistant actions using the launcher's own state plus Activity-level helpers. */
class ActionExecutor(private val vm: LauncherViewModel, private val actions: LauncherActions) {

    fun run(a: AssistantAction): ActionResult = when (a) {
        is AssistantAction.OpenApp -> {
            val app = findApp(vm.apps.value, a.name)
            if (app == null) ActionResult(false, "I couldn't find an app called “${a.name}”.")
            else { actions.launchApp(app); ActionResult(true, "Opened ${app.label}.") }
        }
        is AssistantAction.OpenSetting ->
            if (actions.openSettingsPage(a.page)) ActionResult(true, "Opened ${a.page} settings.")
            else ActionResult(false, "I couldn't open that settings page.")
        is AssistantAction.SetAlarm ->
            if (actions.setAlarm(a.hour, a.minute, a.label, a.days)) ActionResult(true, "Alarm set for %02d:%02d.".format(a.hour, a.minute))
            else ActionResult(false, "No clock app could set the alarm.")
        is AssistantAction.SetTimer ->
            if (actions.setTimer(a.seconds, a.label)) ActionResult(true, "Timer started.")
            else ActionResult(false, "No clock app could start the timer.")
        is AssistantAction.AddReminder -> ActionResult(true, actions.addReminder(a.text, a.atMillis))
        is AssistantAction.DockAdd -> {
            val app = findApp(vm.apps.value, a.name)
            when {
                app == null -> ActionResult(false, "I couldn't find an app called “${a.name}”.")
                vm.pinnedApps.value.any { it.key == app.key } -> ActionResult(true, "${app.label} is already in your dock.")
                else -> { vm.pin(app); ActionResult(true, "Added ${app.label} to your dock.") }
            }
        }
        is AssistantAction.DockRemove -> {
            val app = findApp(vm.pinnedApps.value, a.name)
            if (app == null) ActionResult(false, "“${a.name}” isn't in your dock.")
            else { vm.unpin(app.key); ActionResult(true, "Removed ${app.label} from your dock.") }
        }
        is AssistantAction.LauncherSetting -> when (a.setting) {
            "clock_24h" -> { vm.setUse24Hour(a.value); ActionResult(true, if (a.value) "24-hour clock on." else "12-hour clock on.") }
            "show_stats" -> { vm.setShowStats(a.value); ActionResult(true, if (a.value) "System stats shown." else "System stats hidden.") }
            else -> ActionResult(false, "Unknown setting.")
        }
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun findApp(list: List<AppInfo>, query: String): AppInfo? {
        val q = norm(query)
        if (q.isEmpty()) return null
        list.firstOrNull { norm(it.label) == q }?.let { return it }
        list.filter { norm(it.label).startsWith(q) }.minByOrNull { it.label.length }?.let { return it }
        return list.filter { val l = norm(it.label); l.contains(q) || (l.length >= 3 && q.contains(l)) }
            .minByOrNull { it.label.length }
    }
}
