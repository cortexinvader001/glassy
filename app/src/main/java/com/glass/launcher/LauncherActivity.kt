package com.glass.launcher

import android.Manifest
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.glass.launcher.assistant.AssistantViewModel
import com.glass.launcher.data.AppInfo
import com.glass.launcher.ui.LauncherActions
import com.glass.launcher.ui.LauncherScreen
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LauncherActivity : ComponentActivity(), LauncherActions {
    private val vm: LauncherViewModel by viewModels()
    private val assistantVm: AssistantViewModel by viewModels()
    private val container get() = (application as LauncherApp).container

    private val wallpaperPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.reloadWallpaper() }
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LauncherScreen(vm = vm, assistantVm = assistantVm, actions = this@LauncherActivity)
            }
        }

        // Ask (once) for wallpaper read access so glass surfaces can blur the wallpaper.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.wallpaperState.collect { if (it.needsPermission) askWallpaperPermissionOnce() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshMedia()
        vm.refreshWallpaperIfMissing()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            vm.onHomePressed()
        }
    }

    private fun askWallpaperPermissionOnce() {
        val meta = getSharedPreferences("launcher_meta", MODE_PRIVATE)
        if (meta.getBoolean("asked_wallpaper_permission", false)) return
        meta.edit().putBoolean("asked_wallpaper_permission", true).apply()
        wallpaperPermission.launch(
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE,
        )
    }

    // ---- LauncherActions -------------------------------------------------------------------

    override fun launchApp(app: AppInfo) {
        vm.recordLaunch(app.key)
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            val options = ActivityOptions.makeCustomAnimation(this, android.R.anim.fade_in, android.R.anim.fade_out)
            startActivity(intent, options.toBundle())
        } catch (e: Exception) {
            Toast.makeText(this, "Can't open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun openAppInfo(app: AppInfo) {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun uninstall(app: AppInfo) {
        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
    }

    override fun openNotificationAccess() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun setWindowBlur(radiusPx: Int) {
        if (Build.VERSION.SDK_INT >= 31) {
            val enabled = windowManager.isCrossWindowBlurEnabled
            window.setBackgroundBlurRadius(if (enabled) radiusPx else 0)
        }
    }

    // ---- Assistant helpers -----------------------------------------------------------------

    override fun setAlarm(hour: Int, minute: Int, label: String, days: List<Int>): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (label.isNotBlank()) intent.putExtra(AlarmClock.EXTRA_MESSAGE, label)
        if (days.isNotEmpty()) intent.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(days))
        return try { startActivity(intent); true } catch (e: Exception) { false }
    }

    override fun setTimer(seconds: Int, label: String): Boolean {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        if (label.isNotBlank()) intent.putExtra(AlarmClock.EXTRA_MESSAGE, label)
        return try { startActivity(intent); true } catch (e: Exception) { false }
    }

    override fun addReminder(text: String, atMillis: Long): String {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val exact = try { container.reminders.add(text, atMillis) } catch (e: Exception) {
            return "I couldn't schedule that reminder."
        }
        val whenText = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm"))
        return "Reminder set for $whenText." +
            if (exact) "" else " (It may arrive a little late. Allow “Alarms & reminders” for this app in system settings for exact timing.)"
    }

    override fun openSettingsPage(page: String): Boolean {
        val action = when (page.lowercase().trim()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "network", "mobile", "data" -> Settings.ACTION_WIRELESS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }
}
