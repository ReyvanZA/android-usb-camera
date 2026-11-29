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

import android.graphics.Matrix
import android.graphics.RectF

/**
 * Screen geometry for the preview: the camera frame (fw × fh) turned by [rotation] degrees
 * clockwise and scaled to fit or fill a view (vw × vh).
 *
 * Zoom and pan are in the frame's own coordinates (-1..1, y up), the same ones the renderer uses,
 * so photos and videos match what's on screen.
 */
class PreviewGeometry(
    private val fw: Float, private val fh: Float,
    private val vw: Float, private val vh: Float,
    private val rotation: Int, fill: Boolean,
) {
    private val turned = rotation % 180 != 0
    /** Screen pixels per frame pixel. */
    private val scale: Float = run {
        val rw = if (turned) fh else fw
        val rh = if (turned) fw else fh
        if (fill) maxOf(vw / rw, vh / rh) else minOf(vw / rw, vh / rh)
    }

    /** TextureView matrix. The picture arrives stretched to the view, so restore its shape, turn it, then scale it. */
    fun previewMatrix() = Matrix().apply {
        setScale(fw / vw, fh / vh)
        postTranslate(-fw / 2, -fh / 2)
        postRotate(rotation.toFloat())
        postScale(scale, scale)
        postTranslate(vw / 2, vh / 2)
    }

    /** How far to move the pan centre so the picture follows a finger drag of (dx, dy) screen pixels. */
    fun panDelta(dx: Float, dy: Float, zoom: Float, mirror: Boolean): Pair<Float, Float> {
        // Undo the on-screen rotation to get the drag in the frame's own directions
        val (fx, fy) = when (rotation) {
            90 -> dy to -dx
            180 -> -dx to -dy
            270 -> -dy to dx
            else -> dx to dy
        }
        val mx = if (mirror) -1f else 1f
        return (-mx * 2f * fx / (scale * fw * zoom)) to (2f * fy / (scale * fh * zoom))
    }

    /** Shape of the frame as shown on screen. */
    val shownAspect get() = if (turned) fh / fw else fw / fh

    /** The visible part of the frame in screen orientation, as fractions (0..1, y down) of the whole. */
    fun visibleArea(zoom: Float, panX: Float, panY: Float, mirror: Boolean): RectF {
        val half = 0.5f / zoom
        var u = (panX + 1f) / 2f
        val v = (1f - panY) / 2f
        if (mirror) u = 1f - u
        val r = RectF(u - half, v - half, u + half, v + half)
        return when (rotation) { // turn the rectangle the same way as the preview (clockwise)
            90 -> RectF(1f - r.bottom, r.left, 1f - r.top, r.right)
            180 -> RectF(1f - r.right, 1f - r.bottom, 1f - r.left, 1f - r.top)
            270 -> RectF(r.top, 1f - r.right, r.bottom, 1f - r.left)
            else -> r
        }
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 4f
        /** The pan centre can move this far from the middle before the view would leave the frame. */
        fun panLimit(zoom: Float) = 1f - 1f / zoom
    }
}
