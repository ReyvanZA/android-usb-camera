package com.greenlight.usbcam.remote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.greenlight.usbcam.R

class HistogramView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    enum class Mode { LUMA, RGB }

    var mode = Mode.LUMA
        set(v) { field = v; invalidate() }

    var histogram: Histogram? = null
        set(v) { field = v; invalidate() }

    init {
        setBackgroundResource(R.drawable.pill_bg)
        clipToOutline = true
    }

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * density }
    private val grid = Paint().apply { color = 0x44FFFFFF; strokeWidth = 1f }
    private val warn = Paint().apply { color = 0xFFFF5252.toInt() }
    private val warnShadow = Paint().apply { color = 0xFF448AFF.toInt() }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        for (i in 1..3) canvas.drawLine(w * i / 4, 0f, w * i / 4, h, grid)
        val hist = histogram ?: return
        val plotTop = 4f * density
        val plotBottom = h - 6f * density
        when (mode) {
            Mode.LUMA -> plot(canvas, hist.luma, fill, true, plotTop, plotBottom, w)
            Mode.RGB -> {
                plot(canvas, hist.red, line.apply { color = 0xFFFF5252.toInt() }, false, plotTop, plotBottom, w)
                plot(canvas, hist.green, line.apply { color = 0xFF69F0AE.toInt() }, false, plotTop, plotBottom, w)
                plot(canvas, hist.blue, line.apply { color = 0xFF448AFF.toInt() }, false, plotTop, plotBottom, w)
            }
        }
        val bar = 4f * density
        if (hist.shadowsClipped > 0.01f) canvas.drawRect(0f, h - bar, w * 0.12f, h, warnShadow)
        val hi = if (mode == Mode.RGB) hist.channelHighlightsClipped else hist.highlightsClipped
        if (hi > 0.01f) canvas.drawRect(w * 0.88f, h - bar, w, h, warn)
    }

    private fun plot(canvas: Canvas, bins: IntArray, paint: Paint, closed: Boolean, top: Float, bottom: Float, w: Float) {
        val peak = Histogram.smoothMax(bins).toFloat()
        path.reset()
        if (closed) path.moveTo(0f, bottom)
        for (i in 0 until Histogram.BINS) {
            val x = w * i / (Histogram.BINS - 1)
            val y = bottom - (bottom - top) * minOf(1f, bins[i] / peak)
            if (i == 0 && !closed) path.moveTo(x, y) else path.lineTo(x, y)
        }
        if (closed) { path.lineTo(w, bottom); path.close() }
        canvas.drawPath(path, paint)
    }
}
