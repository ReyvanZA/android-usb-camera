package com.greenlight.usbcam

import android.opengl.Matrix
import android.util.Log
import com.herohan.uvcapp.ICameraHelper
import com.serenegiant.opengl.renderer.IRendererHolder

object ViewTransform {
    fun apply(helper: ICameraHelper?, zoom: Float, panX: Float, panY: Float, mirror: Boolean): Boolean {
        try {
            val holder = rendererHolder(helper) ?: return false
            val field = findField(holder.javaClass, "mRotationMatrix") ?: return false
            val m = field.get(holder) as FloatArray

            Matrix.setIdentityM(m, 0)
            Matrix.scaleM(m, 0, if (mirror) -zoom else zoom, zoom, 1f)
            Matrix.translateM(m, 0, -panX, -panY, 0f)
            holder.rotateBy(0)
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
