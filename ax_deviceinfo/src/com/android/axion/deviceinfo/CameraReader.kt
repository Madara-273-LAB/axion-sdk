/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.deviceinfo

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.os.SystemProperties
import android.util.Size
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Finds every lens of the phone, with the full resolution of its sensor. */
internal object CameraReader {

    /** A picture usually has a quarter of the pixels, this is where Qualcomm tells the rest. */
    private val FULL_SIZE =
        CameraCharacteristics.Key(
            "org.codeaurora.qcamera3.quadra_cfa.qcfa_dimension", IntArray::class.java)

    private const val FULL_FRAME_DIAGONAL = 43.27f
    private const val WIDEST_MAIN = 20
    private const val LONGEST_MAIN = 40
    private val COLORLESS =
        setOf(
            CameraMetadata.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_MONO,
            CameraMetadata.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_NIR,
        )

    fun read(context: Context): List<Camera> {
        val manager = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        val sensors = sensors(manager).mapNotNull(::describe)
        val (front, back) = sensors.distinct().partition { it.front }
        val main =
            back.filter { !it.colorless }.let { colorful ->
                colorful.filter { it.focalLength in WIDEST_MAIN..LONGEST_MAIN }
                    .ifEmpty { colorful }
                    .maxByOrNull { it.diagonal }
            }
        val cameras =
            back.map { sensor ->
                sensor.camera(
                    when {
                        sensor === main -> Lens.MAIN
                        sensor.colorless -> Lens.MONO
                        sensor.focalLength == 0 -> Lens.EXTRA
                        sensor.focalLength < WIDEST_MAIN -> Lens.WIDE
                        sensor.focalLength > LONGEST_MAIN -> Lens.TELE
                        else -> Lens.EXTRA
                    }
                )
            }.sortedBy { it.lens }
        return corrected(cameras, "rear") + corrected(front.map { it.camera(Lens.FRONT) }, "front")
    }

    /** The phone may join several lenses to one camera, then only the real ones count. */
    private fun sensors(manager: CameraManager): List<CameraCharacteristics> {
        val found = linkedMapOf<String, CameraCharacteristics>()
        for (id in manager.cameraIdList) {
            val camera = manager.characteristics(id) ?: continue
            val parts =
                camera.physicalCameraIds.sorted().mapNotNull { part ->
                    manager.characteristics(part)?.let { part to it }
                }
            if (parts.isEmpty()) found[id] = camera else found.putAll(parts)
        }
        return found.values.toList()
    }

    private fun CameraManager.characteristics(id: String) =
        runCatching { getCameraCharacteristics(id) }.getOrNull()

    private fun describe(camera: CameraCharacteristics): Sensor? {
        val facing = camera.get(CameraCharacteristics.LENS_FACING)
        if (facing == null || facing == CameraMetadata.LENS_FACING_EXTERNAL) return null
        val filter = camera.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
        // The infrared camera only serves the face unlock
        if (filter == CameraMetadata.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_NIR) return null
        val pixels =
            maxOf(
                camera.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE).pixels(),
                camera.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION)
                    .pixels(),
                fullSize(camera).pixels(),
            )
        if (pixels == 0L) return null
        val size = camera.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val diagonal = size?.let { hypot(it.width, it.height) } ?: 0f
        val focal =
            camera.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        return Sensor(
            front = facing == CameraMetadata.LENS_FACING_FRONT,
            colorless = filter in COLORLESS,
            megapixels = pixels / 1e6,
            diagonal = diagonal,
            focalLength =
                if (focal == null || diagonal <= 0f) 0
                else (focal * FULL_FRAME_DIAGONAL / diagonal).roundToInt(),
            aperture =
                camera.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
                    ?: 0f,
        )
    }

    private fun Size?.pixels() = if (this == null) 0L else width.toLong() * height

    private fun fullSize(camera: CameraCharacteristics): Size? =
        runCatching { camera.get(FULL_SIZE) }.getOrNull()
            ?.takeIf { it.size >= 2 }
            ?.let { Size(it[0], it[1]) }

    /** A maintainer can name the resolutions when the camera hides them, such as "48,50,8,2". */
    private fun corrected(cameras: List<Camera>, side: String): List<Camera> {
        val named =
            SystemProperties.get("persist.sys.device_camera_info_$side")
                .split(",")
                .mapNotNull { it.trim().toDoubleOrNull() }
        if (named.size != cameras.size) return cameras
        return cameras.zip(named) { camera, megapixels -> camera.copy(megapixels = megapixels) }
    }

    private data class Sensor(
        val front: Boolean,
        val colorless: Boolean,
        val megapixels: Double,
        val diagonal: Float,
        val focalLength: Int,
        val aperture: Float,
    ) {
        fun camera(lens: Lens) = Camera(lens, megapixels, focalLength, aperture)
    }
}
