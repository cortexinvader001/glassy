package com.glass.launcher.data

import com.glass.launcher.data.db.PinnedAppDao
import com.glass.launcher.data.db.PinnedAppEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Persists which apps are pinned to the dock and in which order (Room). */
class DockRepository(private val dao: PinnedAppDao) {
    val pinnedKeys: Flow<List<String>> = dao.observeAll().map { rows -> rows.map { it.componentKey } }

    suspend fun setOrder(keys: List<String>) {
        dao.replaceAll(keys.distinct().mapIndexed { index, key -> PinnedAppEntity(key, index) })
    }

    private suspend fun current(): List<String> = dao.getAll().map { it.componentKey }

    suspend fun add(key: String) {
        val cur = current()
        if (key !in cur) setOrder(cur + key)
    }

    suspend fun remove(key: String) {
        setOrder(current().filter { it != key })
    }

    suspend fun move(key: String, delta: Int) {
        val cur = current().toMutableList()
        val from = cur.indexOf(key)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, cur.lastIndex)
        if (to == from) return
        cur.add(to, cur.removeAt(from))
        setOrder(cur)
    }
}
