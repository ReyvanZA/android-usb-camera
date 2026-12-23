package com.greenlight.usbcam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class AssistView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val lines = Paint().apply { color = Color.argb(150, 255, 255, 255); strokeWidth = density; isAntiAlias = true }
    private val shade = Paint().apply { color = Color.argb(90, 0, 0, 0); strokeWidth = 3 * density; isAntiAlias = true }
    private val level = Paint().apply { strokeWidth = 2 * density; isAntiAlias = true }
    private val smooth = Paint().apply { isFilterBitmap = true }

    private var picture: Matrix? = null
    private val whole = RectF()
    private val ends = FloatArray(4)
    private var marks: Bitmap? = null

    var grid = GRID_OFF
        set(v) { field = v; invalidate() }

    var tilt: Float? = null
        set(v) { if (field != v) { field = v; invalidate() } }

    fun follow(matrix: Matrix?) { picture = matrix; invalidate() }

    fun showMarks(bitmap: Bitmap?) { marks = bitmap; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val m = picture
        if (m != null) {
            marks?.let {
                whole.set(0f, 0f, width.toFloat(), height.toFloat())
                val saved = canvas.save()
                canvas.concat(m)
                canvas.drawBitmap(it, null, whole, smooth)
                canvas.restoreToCount(saved)
            }
            when (grid) {
                GRID_THIRDS -> for (n in 1..2) { line(canvas, m, n / 3f, 0f, n / 3f, 1f); line(canvas, m, 0f, n / 3f, 1f, n / 3f) }
                GRID_CROSS -> { line(canvas, m, 0.5f, 0f, 0.5f, 1f); line(canvas, m, 0f, 0.5f, 1f, 0.5f) }
            }
        }
        tilt?.let { drawLevel(canvas, it) }
    }

    private fun line(canvas: Canvas, m: Matrix, x0: Float, y0: Float, x1: Float, y1: Float) {
        ends[0] = x0 * width; ends[1] = y0 * height; ends[2] = x1 * width; ends[3] = y1 * height
        m.mapPoints(ends)
        canvas.drawLine(ends[0], ends[1], ends[2], ends[3], shade)
        canvas.drawLine(ends[0], ends[1], ends[2], ends[3], lines)
    }

    private fun drawLevel(canvas: Canvas, degrees: Float) {
        val cx = width / 2f; val cy = height / 2f
        val half = 70 * density; val gap = 8 * density
        level.color = if (abs(degrees) < LEVEL_WITHIN) Color.rgb(102, 187, 106) else Color.rgb(255, 202, 40)
        canvas.drawLine(cx - half - 3 * gap, cy, cx - half - gap, cy, lines)
        canvas.drawLine(cx + half + gap, cy, cx + half + 3 * gap, cy, lines)
        val saved = canvas.save()
        canvas.rotate(-degrees, cx, cy)
        canvas.drawLine(cx - half, cy, cx + half, cy, shade)
        canvas.drawLine(cx - half, cy, cx + half, cy, level)
        canvas.restoreToCount(saved)
    }

    companion object {
        const val GRID_OFF = 0
        const val GRID_THIRDS = 1
        const val GRID_CROSS = 2
        private const val LEVEL_WITHIN = 1f
    }
}
