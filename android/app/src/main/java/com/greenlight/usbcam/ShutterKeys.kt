package com.greenlight.usbcam

import android.view.KeyEvent

object ShutterKeys {
    enum class Press { NONE, PHOTO, VIDEO }

    const val PHOTO = "photo"
    const val VIDEO = "video"
    const val VOLUME = "off"

    fun meaning(keyCode: Int, volumeKeys: String, nothingFocused: Boolean): Press = when (keyCode) {
        KeyEvent.KEYCODE_CAMERA -> Press.PHOTO
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> chosen(volumeKeys)
        KeyEvent.KEYCODE_ENTER -> if (nothingFocused) chosen(volumeKeys) else Press.NONE
        else -> Press.NONE
    }

    private fun chosen(volumeKeys: String) = when (volumeKeys) {
        PHOTO -> Press.PHOTO
        VIDEO -> Press.VIDEO
        else -> Press.NONE
    }

    fun handle(event: KeyEvent, volumeKeys: String, nothingFocused: Boolean, photo: () -> Unit, video: () -> Unit): Boolean {
        val press = meaning(event.keyCode, volumeKeys, nothingFocused)
        if (press == Press.NONE) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) if (press == Press.PHOTO) photo() else video()
        return true
    }
}
