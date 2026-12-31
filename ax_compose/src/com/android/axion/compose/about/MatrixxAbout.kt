/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import android.content.Context
import com.android.axion.deviceinfo.DeviceInfoProvider
import kotlin.concurrent.thread

object MatrixxAbout {
    /** Reads what the page shows, so that it opens as a whole. */
    @JvmStatic
    fun preload(context: Context) {
        val app = context.applicationContext
        DeviceInfoProvider.preload(app)
        thread(name = "AboutWallpaper") { loadWallpaper(app) }
    }
}
