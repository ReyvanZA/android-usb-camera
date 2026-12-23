package com.greenlight.usbcam

import android.graphics.Matrix
import android.graphics.RectF

class PreviewGeometry(
    private val fw: Float, private val fh: Float,
    private val vw: Float, private val vh: Float,
    private val rotation: Int, fill: Boolean,
) {
    private val turned = rotation % 180 != 0

    private val scale: Float = run {
        val rw = if (turned) fh else fw
        val rh = if (turned) fw else fh
        if (fill) maxOf(vw / rw, vh / rh) else minOf(vw / rw, vh / rh)
    }

    fun previewMatrix() = Matrix().apply {
        setScale(fw / vw, fh / vh)
        postTranslate(-fw / 2, -fh / 2)
        postRotate(rotation.toFloat())
        postScale(scale, scale)
        postTranslate(vw / 2, vh / 2)
    }

    fun panDelta(dx: Float, dy: Float, zoom: Float, mirror: Boolean): Pair<Float, Float> {
        val (fx, fy) = when (rotation) {
            90 -> dy to -dx
            180 -> -dx to -dy
            270 -> -dy to dx
            else -> dx to dy
        }
        val mx = if (mirror) -1f else 1f
        return (-mx * 2f * fx / (scale * fw * zoom)) to (2f * fy / (scale * fh * zoom))
    }

    val shownAspect get() = if (turned) fh / fw else fw / fh

    fun visibleArea(zoom: Float, panX: Float, panY: Float, mirror: Boolean): RectF {
        val half = 0.5f / zoom
        var u = (panX + 1f) / 2f
        val v = (1f - panY) / 2f
        if (mirror) u = 1f - u
        val r = RectF(u - half, v - half, u + half, v + half)
        return when (rotation) {
            90 -> RectF(1f - r.bottom, r.left, 1f - r.top, r.right)
            180 -> RectF(1f - r.right, 1f - r.bottom, 1f - r.left, 1f - r.top)
            270 -> RectF(r.top, 1f - r.right, r.bottom, 1f - r.left)
            else -> r
        }
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f

        private const val WIDEST = 2.35

        fun windowShape(w: Int, h: Int, rotation: Int): Pair<Int, Int> {
            val (sw, sh) = if (rotation % 180 != 0) h to w else w to h
            val ratio = sw.toDouble() / sh
            return when {
                ratio > WIDEST -> 235 to 100
                ratio < 1 / WIDEST -> 100 to 235
                else -> sw to sh
            }
        }

        fun panLimit(zoom: Float) = 1f - 1f / zoom
    }
}
