package com.greenlight.usbcam

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class LevelSensor(context: Context, private val displayRotation: () -> Int, private val onTilt: (Float?) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var running = false
    private val smooth = FloatArray(3)
    private var primed = false

    val available get() = sensor != null

    fun start() {
        if (running || sensor == null) return
        primed = false
        running = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        if (running) manager.unregisterListener(this)
        running = false
        onTilt(null)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running) return
        for (i in 0..2) smooth[i] = if (primed) smooth[i] + 0.25f * (event.values[i] - smooth[i]) else event.values[i]
        primed = true
        onTilt(tilt(smooth[0], smooth[1], smooth[2], displayRotation()))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        fun tilt(x: Float, y: Float, z: Float, rotation: Int): Float? {
            if (hypot(x, y) < abs(z) * 0.5f) return null
            val (sx, sy) = when (rotation) {
                Surface.ROTATION_90 -> -y to x
                Surface.ROTATION_180 -> -x to -y
                Surface.ROTATION_270 -> y to -x
                else -> x to y
            }
            val degrees = Math.toDegrees(atan2(-sx, sy).toDouble()).toFloat()
            return Math.round(degrees * 10) / 10f
        }
    }
}
