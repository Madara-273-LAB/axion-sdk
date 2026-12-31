/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import com.android.axion.deviceinfo.DeviceInfoProvider
import java.lang.ref.SoftReference
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WALLPAPER_PIXELS = 1500

/** The color at its right [edge], and the [shape] of the screen that shows it. */
internal class Wallpaper(
    val id: Int,
    val picture: ImageBitmap?,
    val edge: Color,
    val shape: Float,
)

/** Shown at once when the page opens again. */
@Volatile private var lastWallpaper = SoftReference<Wallpaper>(null)

/** Follows the wallpaper when it is changed meanwhile. */
@Composable
internal fun rememberWallpaper(): State<Wallpaper?> {
    val context = LocalContext.current
    val manager = remember(context) { WallpaperManager.getInstance(context) }
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(manager) {
        val listener = WallpaperManager.OnColorsChangedListener { _, _ -> version++ }
        manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    return produceState(lastWallpaper.get(), version) {
        value = withContext(Dispatchers.IO) { loadWallpaper(context) }
    }
}

internal fun loadWallpaper(context: Context): Wallpaper {
    val manager = WallpaperManager.getInstance(context)
    val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    lastWallpaper.get()?.let { if (it.id == id) return it }
    val shape =
        DeviceInfoProvider.readScreen(context)?.let { it.width.toFloat() / it.height } ?: 0.45f
    val picture = runCatching { manager.readPicture(context) }.getOrNull()
    val wallpaper =
        Wallpaper(id, picture?.asImageBitmap(), picture?.edge(shape) ?: Color.Black, shape)
    lastWallpaper = SoftReference(wallpaper)
    return wallpaper
}

/** A live wallpaper only has a preview. */
private fun WallpaperManager.readPicture(context: Context): Bitmap? {
    val drawable = wallpaperInfo?.loadThumbnail(context.packageManager) ?: drawable ?: return null
    val scale = minOf(1f, WALLPAPER_PIXELS / drawable.intrinsicHeight.toFloat())
    val bitmap =
        drawable.toBitmap(
            width = max(1, (drawable.intrinsicWidth * scale).toInt()),
            height = max(1, (drawable.intrinsicHeight * scale).toInt()),
        )
    // The colors of a picture in the memory of the GPU cannot be read
    return if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false)
    else bitmap
}

/** The mean color of the last quarter that the screen shows, there the picture dissolves. */
private fun Bitmap.edge(shape: Float): Color {
    val half = minOf(width.toFloat(), height * shape) / 2
    val from = (width / 2 + half / 2).toInt().coerceIn(0, width - 1)
    val to = (width / 2 + half).toInt().coerceIn(from + 1, width)
    val line = IntArray(to - from)
    var red = 0L
    var green = 0L
    var blue = 0L
    var count = 0
    for (y in 0 until height step 8) {
        getPixels(line, 0, line.size, from, y, line.size, 1)
        for (pixel in line) {
            red += android.graphics.Color.red(pixel)
            green += android.graphics.Color.green(pixel)
            blue += android.graphics.Color.blue(pixel)
        }
        count += line.size
    }
    return Color((red / count).toInt(), (green / count).toInt(), (blue / count).toInt())
}
