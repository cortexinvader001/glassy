package com.glass.launcher.data

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap

data class AppInfo(
    val key: String,            // "package/class" – stable id, also stored in Room
    val label: String,
    val packageName: String,
    val className: String,
    val icon: ImageBitmap,
) {
    val component: ComponentName get() = ComponentName(packageName, className)
}
