package com.glass.launcher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PinnedAppDao {
    @Query("SELECT * FROM pinned_apps ORDER BY position ASC")
    abstract fun observeAll(): Flow<List<PinnedAppEntity>>

    @Query("SELECT * FROM pinned_apps ORDER BY position ASC")
    abstract suspend fun getAll(): List<PinnedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(items: List<PinnedAppEntity>)

    @Query("DELETE FROM pinned_apps")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replaceAll(items: List<PinnedAppEntity>) {
        clear()
        insertAll(items)
    }
}
