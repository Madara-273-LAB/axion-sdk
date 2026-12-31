/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import android.view.Display.HdrCapabilities
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector
import com.android.axion.compose.R
import com.android.axion.deviceinfo.Battery
import com.android.axion.deviceinfo.BuildInfo
import com.android.axion.deviceinfo.Camera
import com.android.axion.deviceinfo.Graphics
import com.android.axion.deviceinfo.HardwareInfo
import com.android.axion.deviceinfo.Lens
import com.android.axion.deviceinfo.Memory
import com.android.axion.deviceinfo.Processor
import com.android.axion.deviceinfo.Screen
import com.android.axion.deviceinfo.Storage
import java.util.Date

/** One card. [details] unfold below it, [fraction] is the bar at its bottom. */
internal class Fact(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val value: String,
    val summary: String,
    val details: List<Detail>,
    val fraction: Float? = null,
)

internal class Detail(val name: String, val value: String)

/** Turns the plain numbers into texts of the language of the user, and leaves out the unknown. */
internal class AboutFacts(private val context: Context) {

    private val locale = context.resources.configuration.locales[0]

    /** The rows of the page, a card without a neighbor takes the whole width. */
    fun rows(info: HardwareInfo, battery: Battery?): List<List<Fact>> =
        listOf(
                listOf(processor(info.processor)),
                listOfNotNull(info.graphics?.let(::graphics), memory(info.memory)),
                listOfNotNull(info.storage?.let(::storage), battery?.let(::battery)),
                listOfNotNull(info.screen?.let(::screen)),
            )
            .filter { it.isNotEmpty() }

    private fun processor(info: Processor): Fact {
        val cores = plural(R.plurals.about_cores, info.cores)
        val fastest = info.clusters.firstOrNull()?.maxKhz
        return Fact(
            key = "processor",
            icon = Icons.Outlined.Memory,
            title = text(R.string.about_processor),
            value = info.name,
            summary =
                if (fastest == null) cores
                else text(R.string.about_processor_summary, cores, gigahertz(fastest)),
            details =
                details(
                    R.string.about_chip to info.chip,
                    R.string.about_platform to info.platform,
                ) +
                    info.clusters.mapIndexed { index, cluster ->
                        val name =
                            when {
                                info.clusters.size == 1 -> R.plurals.about_cores_all
                                index == 0 -> R.plurals.about_cores_fast
                                index == info.clusters.lastIndex -> R.plurals.about_cores_saving
                                else -> R.plurals.about_cores_middle
                            }
                        Detail(
                            plural(name, cluster.cores),
                            "${cluster.cores} × ${gigahertz(cluster.maxKhz)}",
                        )
                    },
        )
    }

    private fun graphics(info: Graphics) =
        Fact(
            key = "graphics",
            icon = Icons.Outlined.ViewInAr,
            title = text(R.string.about_graphics),
            value = info.name,
            summary = info.openGlVersion.prefixed("OpenGL ES "),
            details =
                details(
                    R.string.about_driver to info.driver,
                    R.string.about_opengl to info.openGlVersion,
                    R.string.about_vulkan to info.vulkanVersion,
                ),
        )

    private fun memory(info: Memory): Fact {
        val compressed = if (info.compressed > 0) gibibytes(info.compressed, 0) else ""
        return Fact(
            key = "memory",
            icon = Icons.Outlined.DeveloperBoard,
            title = text(R.string.about_memory),
            value = measure(info.sizeGb, MeasureUnit.GIGABYTE),
            summary =
                if (compressed.isEmpty()) ""
                else text(R.string.about_memory_summary, compressed),
            details =
                details(
                    R.string.about_memory_total to gibibytes(info.total, 1),
                    R.string.about_memory_used to gibibytes(info.used, 1),
                    R.string.about_memory_compressed to compressed,
                ),
        )
    }

    private fun storage(info: Storage) =
        Fact(
            key = "storage",
            icon = Icons.Outlined.Storage,
            title = text(R.string.about_storage),
            value = gigabytes(info.total, 0),
            summary = text(R.string.about_storage_summary, gigabytes(info.used, 0)),
            details =
                details(
                    R.string.about_storage_data to gigabytes(info.data, 0),
                    R.string.about_storage_free to gigabytes(info.free, 0),
                    R.string.about_storage_file_system to info.fileSystem,
                ),
            fraction = if (info.total > 0) info.used.toFloat() / info.total else null,
        )

    private fun battery(info: Battery) =
        Fact(
            key = "battery",
            icon = Icons.Outlined.BatteryStd,
            title = text(R.string.about_battery),
            value = text(R.string.about_battery_capacity, info.design),
            summary =
                if (info.health > 0) text(R.string.about_battery_summary, info.health) else "",
            details =
                details(
                    R.string.about_battery_design to
                        text(R.string.about_battery_capacity, info.design),
                    R.string.about_battery_full to
                        if (info.full > 0) text(R.string.about_battery_capacity, info.full) else "",
                    R.string.about_battery_cycles to
                        if (info.cycles > 0) number(info.cycles) else "",
                    R.string.about_battery_temperature to
                        info.temperature?.let { measure(it, MeasureUnit.CELSIUS, 0) }.orEmpty(),
                    R.string.about_battery_voltage to
                        info.voltage?.let { measure(it, MeasureUnit.VOLT, 2) }.orEmpty(),
                ),
            fraction = if (info.health > 0) info.health / 100f else null,
        )

    private fun screen(info: Screen): Fact {
        val resolution = "${info.width} × ${info.height}"
        val hdr = HDR_NAMES.filterKeys { it in info.hdrTypes }.values
        return Fact(
            key = "screen",
            icon = Icons.Outlined.Smartphone,
            title = text(R.string.about_screen),
            value = measure(info.rates.lastOrNull() ?: 0, MeasureUnit.HERTZ),
            summary = listOfNotNull(resolution, hdr.firstOrNull()).joinToString(),
            details =
                details(
                    R.string.about_screen_size to info.size,
                    R.string.about_screen_resolution to resolution,
                    R.string.about_screen_rates to
                        if (info.rates.size < 2) ""
                        else
                            info.rates.dropLast(1).joinToString { number(it) } +
                                ", " +
                                measure(info.rates.last(), MeasureUnit.HERTZ),
                    R.string.about_screen_hdr to hdr.joinToString(),
                    R.string.about_screen_density to
                        text(R.string.about_screen_density_value, info.density),
                ),
        )
    }

    fun megapixels(camera: Camera): String =
        number(camera.megapixels, if (camera.megapixels < 1) 1 else 0)

    fun shortName(lens: Lens): String =
        text(
            when (lens) {
                Lens.MAIN -> R.string.about_camera_main
                Lens.WIDE -> R.string.about_camera_wide
                Lens.TELE -> R.string.about_camera_tele
                Lens.MONO -> R.string.about_camera_mono
                Lens.EXTRA -> R.string.about_camera_extra
                Lens.FRONT -> R.string.about_camera_front
            }
        )

    fun cameraDetails(cameras: List<Camera>): List<Detail> =
        cameras.map { camera ->
            val name =
                when (camera.lens) {
                    Lens.MAIN -> R.string.about_camera_main_full
                    Lens.WIDE -> R.string.about_camera_wide_full
                    Lens.TELE -> R.string.about_camera_tele_full
                    Lens.MONO -> R.string.about_camera_mono_full
                    Lens.EXTRA -> R.string.about_camera_extra_full
                    Lens.FRONT -> R.string.about_camera_front_full
                }
            val aperture = if (camera.aperture > 0) "f/" + number(camera.aperture, 1) else ""
            val focal =
                if (camera.focalLength > 0) measure(camera.focalLength, MeasureUnit.MILLIMETER)
                else ""
            Detail(
                text(name),
                listOf(text(R.string.about_camera_megapixels, megapixels(camera)), focal, aperture)
                    .filter { it.isNotEmpty() }
                    .joinToString(),
            )
        }

    fun system(info: BuildInfo, uptime: Long): List<Detail> =
        details(
            R.string.about_android_version to info.androidVersion,
            R.string.about_security_patch to info.securityPatch,
            R.string.about_kernel to info.kernelVersion,
            R.string.about_built to
                if (info.builtAt <= 0) ""
                else DateFormat.getLongDateFormat(context).format(Date(info.builtAt)),
            R.string.about_variant to info.variant,
            R.string.about_uptime to duration(uptime),
        )

    private fun duration(millis: Long): String {
        val minutes = millis / 60_000
        val parts =
            listOf(
                    Measure(minutes / 1440, MeasureUnit.DAY),
                    Measure(minutes / 60 % 24, MeasureUnit.HOUR),
                    Measure(minutes % 60, MeasureUnit.MINUTE),
                )
                .dropWhile { it.number.toLong() == 0L }
                .ifEmpty { listOf(Measure(0, MeasureUnit.MINUTE)) }
                .take(2)
        return format(0).formatMeasures(*parts.toTypedArray())
    }

    private fun details(vararg rows: Pair<Int, String>) =
        rows.filter { (_, value) -> value.isNotEmpty() }.map { (name, value) ->
            Detail(text(name), value)
        }

    /** Always with two digits, so that the speeds of the cores stand in one column. */
    private fun gigahertz(khz: Long): String =
        MeasureFormat.getInstance(
                locale,
                MeasureFormat.FormatWidth.SHORT,
                numbers(2).apply { minimumFractionDigits = 2 },
            )
            .formatMeasures(Measure(khz / 1e6, MeasureUnit.GIGAHERTZ))

    /** Decimal, the way it is printed on a phone and shown on the page of the storage. */
    private fun gigabytes(bytes: Long, digits: Int): String {
        val gigabytes = bytes / 1e9
        return if (gigabytes < 1000) measure(gigabytes, MeasureUnit.GIGABYTE, digits)
        else measure(gigabytes / 1000, MeasureUnit.TERABYTE, 1)
    }

    /** Memory is built in powers of two. */
    private fun gibibytes(bytes: Long, digits: Int) =
        measure(bytes / (1024.0 * 1024 * 1024), MeasureUnit.GIGABYTE, digits)

    private fun measure(value: Number, unit: MeasureUnit, digits: Int = 0): String =
        format(digits).formatMeasures(Measure(value, unit))

    private fun format(digits: Int) =
        MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT, numbers(digits))

    private fun number(value: Number, digits: Int = 0): String = numbers(digits).format(value)

    private fun numbers(digits: Int): NumberFormat =
        NumberFormat.getInstance(locale).apply {
            maximumFractionDigits = digits
            isGroupingUsed = false
        }

    private fun String.prefixed(prefix: String) = if (isEmpty()) "" else prefix + this

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private fun plural(id: Int, count: Int) =
        context.resources.getQuantityString(id, count, count)

    private companion object {
        /** The best one comes first. */
        val HDR_NAMES =
            linkedMapOf(
                HdrCapabilities.HDR_TYPE_DOLBY_VISION to "Dolby Vision",
                HdrCapabilities.HDR_TYPE_HDR10_PLUS to "HDR10+",
                HdrCapabilities.HDR_TYPE_HDR10 to "HDR10",
                HdrCapabilities.HDR_TYPE_HLG to "HLG",
            )
    }
}
