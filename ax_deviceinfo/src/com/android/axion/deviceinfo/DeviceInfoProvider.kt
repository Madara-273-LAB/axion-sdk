/*
 * Copyright (C) 2025-2026 AxionOS & Project Matrixx
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.axion.deviceinfo

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.fingerprint.FingerprintManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemProperties
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.Display
import com.android.internal.util.MemInfoReader
import com.android.settingslib.DeviceInfoUtils
import com.android.settingslib.deviceinfo.PrivateStorageInfo
import com.android.settingslib.deviceinfo.StorageManagerVolumeProvider
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

object DeviceInfoProvider {

    /** What was found last, so that a page can show it at once. */
    @Volatile
    var lastHardwareInfo: HardwareInfo? = null
        private set

    /** Asks the hardware ahead of time, it takes a moment to answer. */
    @JvmStatic
    fun preload(context: Context) {
        if (lastHardwareInfo != null) return
        val app = context.applicationContext
        thread(name = "DeviceInfo", priority = Thread.MIN_PRIORITY) { getHardwareInfo(app) }
    }

    /** The quick part, it only reads settings and properties. */
    fun getBuildInfo(context: Context): BuildInfo {
        val codename = SystemProperties.get("ro.matrixx.codename")
        val device = SystemProperties.get("ro.matrixx.device").ifEmpty { Build.DEVICE }
        return BuildInfo(
            deviceName = getDeviceName(context),
            model = listOf(Build.MODEL, device).filter { it.isNotEmpty() }.distinct(),
            version =
                SystemProperties.get("ro.matrixx.display.version")
                    .removeSuffix("-$codename")
                    .removePrefix("v")
                    .ifEmpty { SystemProperties.get("ro.matrixx.version") },
            codename = codename,
            type =
                SystemProperties.get("ro.matrixx.release.type")
                    .lowercase()
                    .replaceFirstChar { it.titlecase() },
            maintainer = SystemProperties.get("ro.matrixx.maintainer").replace("_", " "),
            variant = SystemProperties.get("ro.matrixx.build.variant"),
            builtAt = SystemProperties.getLong("ro.build.date.utc", 0) * 1000,
            androidVersion = Build.VERSION.RELEASE_OR_PREVIEW_DISPLAY,
            securityPatch = DeviceInfoUtils.getSecurityPatch().orEmpty(),
            kernelVersion = System.getProperty("os.version").orEmpty(),
        )
    }

    /** Asks the hardware, so not for the main thread. What it does not tell stays empty. */
    fun getHardwareInfo(context: Context): HardwareInfo {
        val last = lastHardwareInfo
        return HardwareInfo(
                processor = last?.processor ?: readProcessor(),
                graphics =
                    last?.graphics ?: runCatching { GraphicsReader.read(context) }.getOrNull(),
                memory = readMemory(),
                storage = runCatching { readStorage(context) }.getOrNull(),
                screen = runCatching { readScreen(context) }.getOrNull(),
                cameras =
                    last?.cameras?.takeIf { it.isNotEmpty() }
                        ?: runCatching { CameraReader.read(context) }.getOrDefault(emptyList()),
            )
            .also { lastHardwareInfo = it }
    }

    fun getDeviceName(context: Context): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            ?: SystemProperties.get("ro.product.marketname").ifEmpty { Build.MODEL }

    fun setDeviceName(context: Context, name: String) {
        Settings.Global.putString(context.contentResolver, Settings.Global.DEVICE_NAME, name)
    }

    @JvmStatic
    fun isFingerprintBiometricSupported(context: Context): Boolean {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)) {
            return false
        }

        return try {
            context.getSystemService(FingerprintManager::class.java)
                ?.sensorPropertiesInternal
                ?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        }
    }

    @JvmStatic
    fun isUdfpsSupported(context: Context): Boolean {
        return try {
            if (context.resources.run {
                    getIdentifier("config_is_powerbutton_fps", "bool", "android")
                        .takeIf { it != 0 }
                        ?.let { getBoolean(it) }
                } == true) {
                return false
            }

            context.resources.run {
                getIdentifier("config_udfps_sensor_props", "array", "android")
                    .takeIf { it != 0 }
                    ?.let { getIntArray(it) }
                    ?.isNotEmpty()
            } == true || context.getSystemService(FingerprintManager::class.java)
                ?.sensorPropertiesInternal
                ?.any { it.isAnyUdfpsType } == true
        } catch (_: Exception) {
            false
        }
    }

    private fun readProcessor(): Processor {
        val cores =
            File(CPU_PATH).list { _, name -> name.matches(CPU_NAME) }.orEmpty().map { name ->
                runCatching {
                    File("$CPU_PATH/$name/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
                }.getOrDefault(0L)
            }
        val clusters =
            cores
                .filter { it > 0 }
                .groupingBy { it }
                .eachCount()
                .map { (speed, count) -> Cluster(count, speed) }
                .sortedByDescending { it.maxKhz }
        val maker =
            SystemProperties.get("ro.soc.manufacturer").let { if (it == "QTI") "Qualcomm" else it }
        val chip = SystemProperties.get("ro.soc.model")
        val named =
            SystemProperties.get("persist.sys.matrixx_cpu_info")
                .ifEmpty { SystemProperties.get("ro.matrixx.processor") }
                .replace("_", " ")
        val full = "$maker $chip".trim()
        return Processor(
            name =
                named
                    .ifEmpty { chipName(chip, clusters.firstOrNull()?.maxKhz ?: 0L).orEmpty() }
                    .ifEmpty { full }
                    .ifEmpty { Build.HARDWARE },
            chip = full,
            platform = SystemProperties.get("ro.board.platform"),
            cores = cores.size.takeIf { it > 0 } ?: Runtime.getRuntime().availableProcessors(),
            clusters = clusters,
        )
    }

    private fun readMemory(): Memory {
        val info = MemInfoReader().apply { readMemInfo() }
        val free = info.freeSize + info.cachedSize
        return Memory(
            sizeGb = max(1, (info.totalSize / 1e9).roundToInt()),
            total = info.totalSize,
            used = (info.totalSize - free).coerceAtLeast(0),
            compressed = info.swapTotalSizeKb * 1024,
        )
    }

    private fun readStorage(context: Context): Storage {
        val volumes =
            StorageManagerVolumeProvider(context.getSystemService(StorageManager::class.java))
        val info = PrivateStorageInfo.getPrivateStorageInfo(volumes)
        val data = Environment.getDataDirectory()
        return Storage(
            total = info.totalBytes,
            used = (info.totalBytes - info.freeBytes).coerceAtLeast(0),
            free = info.freeBytes,
            data = StatFs(data.path).totalBytes,
            fileSystem =
                File("/proc/self/mounts").useLines { lines ->
                    lines.map { it.split(' ') }.firstOrNull { it.getOrNull(1) == data.path }?.get(2)
                }.orEmpty(),
        )
    }

    fun readScreen(context: Context): Screen? {
        val display =
            context.getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val modes = display.supportedModes
        val sharpest = modes.maxByOrNull { it.physicalWidth * it.physicalHeight } ?: return null
        return Screen(
            width = sharpest.physicalWidth,
            height = sharpest.physicalHeight,
            rates = modes.map { it.refreshRate.roundToInt() }.distinct().sorted(),
            hdrTypes = display.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty(),
            density = context.resources.configuration.densityDpi,
            size = SystemProperties.get("persist.sys.matrixx_screen_size"),
        )
    }

    private const val CPU_PATH = "/sys/devices/system/cpu"
    private val CPU_NAME = Regex("cpu\\d+")
}
