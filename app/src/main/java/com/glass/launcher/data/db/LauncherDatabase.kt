package com.glass.launcher.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [PinnedAppEntity::class], version = 1, exportSchema = false)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun pinnedAppDao(): PinnedAppDao
}
