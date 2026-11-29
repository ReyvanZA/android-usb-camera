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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/** Small square showing which part of the full camera frame is visible while zoomed. */
class MiniMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    /** Frame shape as shown on screen (already rotated). */
    private var aspect = 16f / 9f
    /** Visible area in display-oriented unit coordinates (0..1). */
    private val visible = RectF(0f, 0f, 1f, 1f)
    private val drawn = RectF()

    private val bg = Paint().apply { color = Color.argb(110, 0, 0, 0) }
    private val frame = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2f * resources.displayMetrics.density; isAntiAlias = true }
    private val area = Paint().apply { color = Color.argb(140, 255, 255, 255); isAntiAlias = true }
    private val areaEdge = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.5f * resources.displayMetrics.density; isAntiAlias = true }

    fun update(aspect: Float, visible: RectF) {
        if (this.aspect != aspect) { this.aspect = aspect; requestLayout() }
        this.visible.set(visible)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val longSide = (96 * resources.displayMetrics.density).toInt()
        val (w, h) = if (aspect >= 1f) longSide to (longSide / aspect).toInt() else (longSide * aspect).toInt() to longSide
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bg)
        drawn.set(visible.left * w, visible.top * h, visible.right * w, visible.bottom * h)
        canvas.drawRect(drawn, area)
        canvas.drawRect(drawn, areaEdge)
        val inset = frame.strokeWidth / 2
        canvas.drawRect(inset, inset, w - inset, h - inset, frame)
    }
}
