/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.deviceinfo

data class BuildInfo(
    val deviceName: String,
    val model: List<String>,
    val version: String,
    val codename: String,
    val type: String,
    val maintainer: String,
    val variant: String,
    val builtAt: Long,
    val androidVersion: String,
    val securityPatch: String,
    val kernelVersion: String,
)

data class HardwareInfo(
    val processor: Processor,
    val graphics: Graphics?,
    val memory: Memory,
    val storage: Storage?,
    val screen: Screen?,
    val cameras: List<Camera>,
)

data class Processor(
    val name: String,
    val chip: String,
    val platform: String,
    val cores: Int,
    val clusters: List<Cluster>,
)

/** Cores with the same top speed, the fastest come first. */
data class Cluster(val cores: Int, val maxKhz: Long)

data class Graphics(
    val name: String,
    val driver: String,
    val openGlVersion: String,
    val vulkanVersion: String,
)

data class Memory(val sizeGb: Int, val total: Long, val used: Long, val compressed: Long)

data class Storage(
    val total: Long,
    val used: Long,
    val free: Long,
    val data: Long,
    val fileSystem: String,
)

data class Screen(
    val width: Int,
    val height: Int,
    val rates: List<Int>,
    val hdrTypes: List<Int>,
    val density: Int,
    val size: String,
)

enum class Lens { MAIN, WIDE, TELE, MONO, EXTRA, FRONT }

/** [focalLength] is the one of a 35 mm camera with the same view, 0 when it is not known. */
data class Camera(
    val lens: Lens,
    val megapixels: Double,
    val focalLength: Int,
    val aperture: Float,
)

/** Capacities in mAh, 0 when the battery does not tell. */
data class Battery(
    val design: Int,
    val full: Int,
    val cycles: Int,
    val temperature: Float?,
    val voltage: Float?,
) {
    /** What is left of the capacity by design, in percent. */
    val health: Int
        get() = if (design > 0 && full > 0) (full * 100 / design).coerceAtMost(100) else 0
}
