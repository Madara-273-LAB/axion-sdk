/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.deviceinfo

import android.content.Context
import android.content.pm.PackageManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20

/** Only the driver knows the name of the graphics, and it only answers a drawing thread. */
internal object GraphicsReader {

    private val NAME = Regex("(Adreno|Mali|Immortalis|Xclipse|PowerVR)[^,()]*")
    private val OPENGL = Regex("OpenGL ES (\\d+\\.\\d+)")
    private val DRIVER =
        listOf(Regex("V@0*(\\d[\\d.]*)"), Regex("\\b(r\\d+p\\d+)"), Regex("build ([\\d.]+)"))

    fun read(context: Context): Graphics? {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        val configs = arrayOfNulls<EGLConfig>(1)
        val wanted =
            intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE,
            )
        EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, IntArray(1), 0)
        val config = configs[0] ?: return null
        val client = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val gl = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, client, 0)
        val size = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, config, size, 0)
        try {
            if (!EGL14.eglMakeCurrent(display, surface, surface, gl)) return null
            val renderer =
                GLES20.glGetString(GLES20.GL_RENDERER)?.replace("(TM)", "") ?: return null
            val answer = GLES20.glGetString(GLES20.GL_VERSION).orEmpty()
            return Graphics(
                name = (NAME.find(renderer)?.value ?: renderer).trim().replace(Regex("\\s+"), " "),
                driver =
                    DRIVER.firstNotNullOfOrNull { it.find(answer) }?.groupValues?.get(1).orEmpty(),
                openGlVersion = OPENGL.find(answer)?.groupValues?.get(1).orEmpty(),
                vulkanVersion = vulkanVersion(context),
            )
        } finally {
            EGL14.eglMakeCurrent(
                display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, gl)
            EGL14.eglReleaseThread()
        }
    }

    private fun vulkanVersion(context: Context): String {
        val version =
            context.packageManager.systemAvailableFeatures
                .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                ?.version ?: return ""
        return "${version shr 22}.${version shr 12 and 0x3ff}"
    }
}
