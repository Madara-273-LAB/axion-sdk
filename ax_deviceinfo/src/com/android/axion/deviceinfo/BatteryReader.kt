/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.deviceinfo

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import com.android.internal.os.PowerProfile
import kotlin.math.roundToInt

object BatteryReader {

    /** Reads the broadcast [Intent.ACTION_BATTERY_CHANGED]. */
    fun read(context: Context, intent: Intent): Battery {
        val design =
            milliampHours(intent.getIntExtra(BatteryManager.EXTRA_DESIGN_CAPACITY, 0))
                .takeIf { it > 0 }
                ?: PowerProfile(context)
                    .getAveragePower(PowerProfile.POWER_BATTERY_CAPACITY)
                    .roundToInt()
        val full = milliampHours(intent.getIntExtra(BatteryManager.EXTRA_MAXIMUM_CAPACITY, 0))
        return Battery(
            design = design,
            // Some batteries answer with a placeholder
            full = full.takeIf { it in design / 5..design * 6 / 5 } ?: 0,
            cycles = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, 0).coerceAtLeast(0),
            temperature = positive(intent, BatteryManager.EXTRA_TEMPERATURE)?.div(10f),
            voltage = positive(intent, BatteryManager.EXTRA_VOLTAGE)?.div(1000f),
        )
    }

    private fun positive(intent: Intent, extra: String) =
        intent.getIntExtra(extra, 0).takeIf { it > 0 }

    /** Meant to be in microampere hours, but some phones already give milliampere hours. */
    private fun milliampHours(value: Int) = if (value > 100_000) value / 1000 else value
}
