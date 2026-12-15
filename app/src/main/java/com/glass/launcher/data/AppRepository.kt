package com.glass.launcher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap

/** Discovers launchable apps through PackageManager and refreshes on install/uninstall/update. */
class AppRepository(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val iconCache = ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()

    fun observeApps(): Flow<List<AppInfo>> = callbackFlow<Unit> {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                iconCache.clear()
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }
        .conflate()
        .map { loadApps() }
        .flowOn(Dispatchers.IO)

    @Suppress("DEPRECATION")
    private fun loadApps(): List<AppInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
        return resolved
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri ->
                val ai = ri.activityInfo
                val key = "${ai.packageName}/${ai.name}"
                AppInfo(
                    key = key,
                    label = ri.loadLabel(pm).toString(),
                    packageName = ai.packageName,
                    className = ai.name,
                    icon = iconCache.getOrPut(key) {
                        ri.loadIcon(pm).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
                    },
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    private companion object {
        const val ICON_PX = 144
    }
}
