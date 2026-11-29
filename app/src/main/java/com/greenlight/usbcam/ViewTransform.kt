/*
 * USB Cam - Android app for UVC USB cameras
 * Copyright (C) 2026 ReyvanZA
 * Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Licensed under the GNU GPL v3 or later, with an additional attribution term
 * (GPL section 7(b)). See the LICENSE and NOTICE files.
 */

package com.greenlight.usbcam

import android.opengl.Matrix
import android.util.Log
import com.herohan.uvcapp.ICameraHelper
import com.serenegiant.opengl.renderer.IRendererHolder

/**
 * Digital zoom and mirroring applied inside the library's OpenGL renderer, so the
 * preview, saved photos and recorded video all get exactly the same picture.
 *
 * The library only exposes a plain rotate, so we reach its renderer's transform matrix by reflection
 * (pinned to UVCAndroid 1.0.13). If that ever fails, these controls just do nothing.
 */
object ViewTransform {
    /** [panX]/[panY]: centre of the visible area in the frame's -1..1 coordinates (y up). */
    fun apply(helper: ICameraHelper?, zoom: Float, panX: Float, panY: Float, mirror: Boolean): Boolean {
        try {
            val holder = rendererHolder(helper) ?: return false
            val field = findField(holder.javaClass, "mRotationMatrix") ?: return false
            val m = field.get(holder) as FloatArray

            Matrix.setIdentityM(m, 0)
            Matrix.scaleM(m, 0, if (mirror) -zoom else zoom, zoom, 1f)
            Matrix.translateM(m, 0, -panX, -panY, 0f)
            holder.rotateBy(0) // recomputes the final matrix from ours
            return true
        } catch (t: Throwable) {
            Log.w(TAG, "view transform unavailable", t)
            return false
        }
    }

    private fun rendererHolder(helper: ICameraHelper?): IRendererHolder? {
        helper ?: return null
        val service = findField(helper.javaClass, "mService")?.get(helper) ?: return null
        val cameras = findField(service.javaClass, "mCameras")?.get(service) as? Map<*, *> ?: return null
        val camera = cameras.values.firstOrNull() ?: return null
        return findField(camera.javaClass, "mRendererHolder")?.get(camera) as? IRendererHolder
    }

    private fun findField(start: Class<*>, name: String): java.lang.reflect.Field? {
        var c: Class<*>? = start
        while (c != null) {
            try { return c.getDeclaredField(name).apply { isAccessible = true } } catch (_: NoSuchFieldException) {}
            c = c.superclass
        }
        return null
    }
}
