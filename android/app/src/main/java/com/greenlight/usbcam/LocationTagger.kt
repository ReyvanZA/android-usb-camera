package com.greenlight.usbcam

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat

class LocationTagger(private val context: Context, private val prefs: Prefs) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var running = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = remember(location)
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!prefs.tagLocation) { last = null; return }
        if (running || !allowed(context)) return
        running = true
        val present = manager.allProviders
        for (provider in PROVIDERS.filter { it in present }) safe("location from $provider") {
            manager.getLastKnownLocation(provider)?.let(::remember)
            manager.requestLocationUpdates(provider, EVERY_MS, 0f, listener, Looper.getMainLooper())
        }
    }

    fun stop() {
        if (running) safe("stop location") { manager.removeUpdates(listener) }
        running = false
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        private val PROVIDERS = listOf("fused", LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        private const val EVERY_MS = 10_000L
        const val MAX_AGE_MS = 30 * 60_000L
        private const val STALE_MS = 60_000L

        @Volatile private var last: Location? = null

        fun allowed(context: Context) = PERMISSIONS.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

        private fun ageMs(location: Location) = SystemClock.elapsedRealtime() - location.elapsedRealtimeNanos / 1_000_000

        private fun remember(location: Location) {
            val old = last
            if (old == null || better(ageMs(location), location.accuracy, ageMs(old), old.accuracy)) last = location
        }

        fun better(newAge: Long, newAccuracy: Float, oldAge: Long, oldAccuracy: Float) =
            oldAge - newAge > STALE_MS || (newAge <= oldAge && newAccuracy <= oldAccuracy)

        fun current(prefs: Prefs, cameraTiedDown: Boolean = false): Location? =
            last?.takeIf { prefs.tagLocation && (cameraTiedDown || ageMs(it) <= MAX_AGE_MS) }
    }
}
