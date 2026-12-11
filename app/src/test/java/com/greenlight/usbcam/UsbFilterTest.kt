package com.greenlight.usbcam

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbFilterTest {
    private fun res(name: String) = File("src/main/res/xml/$name").readText()

    @Test fun videoCameraLibraryFilterExcludesStillsCameras() {
        assertFalse(res("device_filter.xml").contains("class=\"6\""))
    }

    @Test fun attachFilterIncludesStillsCameras() {
        assertTrue(res("usb_attach_filter.xml").contains("class=\"6\""))
    }
}
