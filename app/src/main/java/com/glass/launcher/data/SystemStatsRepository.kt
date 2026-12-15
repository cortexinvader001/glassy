package com.glass.launcher.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

data class NetworkStatus(val label: String, val level: Int) // level: 0..4, -1 = unknown

data class SystemStats(
    val batteryPercent: Int,
    val charging: Boolean,
    val batteryTempC: Float?,
    val ramUsed: Long,
    val ramTotal: Long,
    val storageUsed: Long,
    val storageTotal: Long,
    val cpuPercent: Int?,
    /** True when /proc/stat is blocked (Android 8+) and we only know this launcher's own CPU use. */
    val cpuIsAppOnly: Boolean,
    val network: NetworkStatus,
    val uptimeMs: Long,
)

class SystemStatsRepository(private val context: Context) {
    private val activityManager = context.getSystemService(ActivityManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    fun observe(intervalMs: Long = 2_000L): Flow<SystemStats> = flow {
        while (true) {
            emit(read())
            delay(intervalMs)
        }
    }.flowOn(Dispatchers.IO)

    private fun read(): SystemStats {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val rawTemp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE

        val mem = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }

        val stat = StatFs(Environment.getDataDirectory().path)
        val storageTotal = stat.blockCountLong * stat.blockSizeLong
        val storageFree = stat.availableBlocksLong * stat.blockSizeLong

        val cpu = readCpu()

        return SystemStats(
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else 0,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            batteryTempC = if (rawTemp != Int.MIN_VALUE) rawTemp / 10f else null,
            ramUsed = mem.totalMem - mem.availMem,
            ramTotal = mem.totalMem,
            storageUsed = storageTotal - storageFree,
            storageTotal = storageTotal,
            cpuPercent = cpu.first,
            cpuIsAppOnly = cpu.second,
            network = readNetwork(),
            uptimeMs = SystemClock.elapsedRealtime(),
        )
    }

    // ---- CPU -------------------------------------------------------------------------------

    private var prevTotal = 0L
    private var prevIdle = 0L
    private var procStatBlocked = false
    private var prevCpuTime = android.os.Process.getElapsedCpuTime()
    private var prevWall = SystemClock.elapsedRealtime()

    /** Returns (percent, isAppOnly). */
    private fun readCpu(): Pair<Int?, Boolean> {
        if (!procStatBlocked) {
            val line = try {
                File("/proc/stat").bufferedReader().use { it.readLine() }
            } catch (e: Exception) {
                null
            }
            if (line == null || !line.startsWith("cpu")) {
                procStatBlocked = true
            } else {
                val p = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
                if (p.size >= 5) {
                    val idle = p[3] + p[4]
                    val total = p.take(8).sum()
                    val dTotal = total - prevTotal
                    val dIdle = idle - prevIdle
                    val first = prevTotal == 0L
                    prevTotal = total
                    prevIdle = idle
                    return if (first || dTotal <= 0) null to false
                    else (100L * (dTotal - dIdle) / dTotal).toInt().coerceIn(0, 100) to false
                }
                procStatBlocked = true
            }
        }
        // Fallback: how busy this launcher process itself is.
        val cpuNow = android.os.Process.getElapsedCpuTime()
        val wallNow = SystemClock.elapsedRealtime()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val pct = ((cpuNow - prevCpuTime) * 100f / ((wallNow - prevWall).coerceAtLeast(1) * cores)).toInt().coerceIn(0, 100)
        prevCpuTime = cpuNow
        prevWall = wallNow
        return pct to true
    }

    // ---- Network ---------------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun readNetwork(): NetworkStatus {
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?: return NetworkStatus("offline", -1)
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
                val rssi = try { wifi.connectionInfo?.rssi ?: -127 } catch (e: Exception) { -127 }
                val level = if (rssi <= -127) -1 else wifi.calculateSignalLevel(rssi)
                NetworkStatus("wi-fi", level)
            }
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkStatus("cellular", -1)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkStatus("ethernet", -1)
            else -> NetworkStatus("online", -1)
        }
    }
}
