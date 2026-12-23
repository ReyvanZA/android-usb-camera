package com.greenlight.usbcam

import android.graphics.Bitmap
import android.view.TextureView
import java.util.concurrent.atomic.AtomicBoolean

class FrameTap(
    private val longSide: Int,
    private val everyMs: Long,
    private val background: (() -> Unit) -> Boolean,
    private val work: (Bitmap) -> Unit,
) {
    private var bitmap: Bitmap? = null
    private val free = AtomicBoolean(true)
    private var lastAt = 0L

    fun offer(view: TextureView, aspect: Float, now: Long) {
        if (now - lastAt < everyMs || !view.isAvailable || !free.compareAndSet(true, false)) return
        lastAt = now
        val queued = try {
            val frame = sized(aspect)
            view.getBitmap(frame)
            background { try { safe("frame work") { work(frame) } } finally { free.set(true) } }
        } catch (t: Throwable) {
            android.util.Log.w(TAG, "couldn't read a preview frame", t)
            false
        }
        if (!queued) free.set(true)
    }

    private fun sized(aspect: Float): Bitmap {
        val (w, h) = size(longSide, aspect)
        bitmap?.let { if (it.width == w && it.height == h) return it }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap = it }
    }

    companion object {
        fun size(longSide: Int, aspect: Float): Pair<Int, Int> =
            if (aspect >= 1f) longSide to even(longSide / aspect) else even(longSide * aspect) to longSide

        private fun even(v: Float) = (v.toInt() / 2 * 2).coerceAtLeast(2)
    }
}
