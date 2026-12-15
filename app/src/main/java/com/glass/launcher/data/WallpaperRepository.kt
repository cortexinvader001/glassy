package com.glass.launcher.data

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** A tiny, pre-blurred copy of the wallpaper. Glass surfaces draw it (scaled up) as their "frosted" backdrop. */
data class GlassWallpaper(val blurred: ImageBitmap, val aspect: Float)

data class WallpaperState(
    val wallpaper: GlassWallpaper? = null,
    val needsPermission: Boolean = false,
)

class WallpaperRepository(private val context: Context) {
    private val reloadRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun reload() { reloadRequests.tryEmit(Unit) }

    val state: Flow<WallpaperState> = callbackFlow<Unit> {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { trySend(Unit) }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED), ContextCompat.RECEIVER_EXPORTED,
        )
        val job = launch { reloadRequests.collect { trySend(Unit) } }
        trySend(Unit)
        awaitClose {
            context.unregisterReceiver(receiver)
            job.cancel()
        }
    }
        .conflate()
        .map { load() }
        .flowOn(Dispatchers.IO)

    @SuppressLint("MissingPermission")
    private fun load(): WallpaperState {
        return try {
            val wm = WallpaperManager.getInstance(context)
            if (wm.wallpaperInfo != null) return WallpaperState() // live wallpaper: can't sample it
            val drawable = wm.drawable ?: return WallpaperState()
            val iw = drawable.intrinsicWidth
            val ih = drawable.intrinsicHeight
            if (iw <= 0 || ih <= 0) return WallpaperState()
            val w = 96
            val h = (w * ih / iw.toFloat()).toInt().coerceIn(48, 256)
            val small = drawable.toBitmap(w, h, Bitmap.Config.ARGB_8888)
            val blurred = boxBlur(small, radius = 4, passes = 3)
            WallpaperState(GlassWallpaper(blurred.asImageBitmap(), iw.toFloat() / ih))
        } catch (e: SecurityException) {
            WallpaperState(needsPermission = true)
        } catch (e: Exception) {
            WallpaperState()
        }
    }

    // ---- Simple separable box blur on a ~96px bitmap (cheap, runs once per wallpaper change) ----

    private fun boxBlur(src: Bitmap, radius: Int, passes: Int): Bitmap {
        val w = src.width
        val h = src.height
        var a = IntArray(w * h)
        var b = IntArray(w * h)
        src.getPixels(a, 0, w, 0, 0, w, h)
        repeat(passes) {
            pass(a, b, w, h, radius, horizontal = true)
            pass(b, a, w, h, radius, horizontal = false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(a, 0, w, 0, 0, w, h)
        return out
    }

    private fun pass(input: IntArray, output: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val window = 2 * r + 1
        for (line in 0 until lines) {
            fun idx(i: Int): Int = if (horizontal) line * w + i else i * w + line
            var sr = 0
            var sg = 0
            var sb = 0
            for (k in -r..r) {
                val c = input[idx(k.coerceIn(0, len - 1))]
                sr += (c shr 16) and 0xFF
                sg += (c shr 8) and 0xFF
                sb += c and 0xFF
            }
            for (i in 0 until len) {
                output[idx(i)] = (0xFF shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
                val add = input[idx((i + r + 1).coerceAtMost(len - 1))]
                val rem = input[idx((i - r).coerceAtLeast(0))]
                sr += ((add shr 16) and 0xFF) - ((rem shr 16) and 0xFF)
                sg += ((add shr 8) and 0xFF) - ((rem shr 8) and 0xFF)
                sb += (add and 0xFF) - (rem and 0xFF)
            }
        }
    }
}
