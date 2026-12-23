package com.greenlight.usbcam.remote

class LinkHealth(private val limit: Int = 5) {
    private var failures = 0

    fun ok() { failures = 0 }

    fun failed(): Boolean {
        failures++
        return failures >= limit
    }
}
