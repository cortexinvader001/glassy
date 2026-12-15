package com.glass.launcher

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.glass.launcher.assistant.AiClient
import com.glass.launcher.data.ApiKeyRepository
import com.glass.launcher.data.AppRepository
import com.glass.launcher.data.ReminderRepository
import com.glass.launcher.data.DockRepository
import com.glass.launcher.data.MediaRepository
import com.glass.launcher.data.SettingsRepository
import com.glass.launcher.data.SystemStatsRepository
import com.glass.launcher.data.WallpaperRepository
import com.glass.launcher.data.db.LauncherDatabase

class LauncherApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        try {
            ReminderRepository.ensureChannel(this)
            container.reminders.rescheduleAll()
        } catch (e: Exception) { /* never block launcher start-up */ }
    }
}

/** Tiny manual service locator – enough for a launcher, no DI framework needed. */
class AppContainer(context: Context) {
    private val database = Room.databaseBuilder(context, LauncherDatabase::class.java, "launcher.db").build()

    val appRepository = AppRepository(context)
    val dockRepository = DockRepository(database.pinnedAppDao())
    val settings = SettingsRepository(context)
    val systemStats = SystemStatsRepository(context)
    val media = MediaRepository(context)
    val wallpaper = WallpaperRepository(context)
    val reminders = ReminderRepository(context)
    val apiKeys = ApiKeyRepository(context)
    val ai = AiClient(apiKeys)
}
