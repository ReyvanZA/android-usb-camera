package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Test

class ResponseNameTest {
    @Test fun nikonOutOfFocusIsReadable() {
        assertEquals("out of focus", Ptp.responseName(0xA002))
    }

    @Test fun cardNotReadyIsReadable() {
        assertEquals("card not ready", Ptp.responseName(0x2013))
    }

    @Test fun unknownCodesStayHex() {
        assertEquals("0xA0FF", Ptp.responseName(0xA0FF))
    }

    @Test fun exceptionMessageUsesName() {
        assertEquals("camera answered out of focus to operation 0x100E", PtpException(0xA002, 0x100E).message)
    }
}
