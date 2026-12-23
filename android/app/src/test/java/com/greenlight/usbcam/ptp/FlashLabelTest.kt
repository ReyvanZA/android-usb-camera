package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Test

class FlashLabelTest {
    @Test fun standardModes() {
        assertEquals("Auto", Labels.flashMode(1))
        assertEquals("Off", Labels.flashMode(2))
        assertEquals("Fill (always)", Labels.flashMode(3))
        assertEquals("Red-eye auto", Labels.flashMode(4))
    }

    @Test fun unknownModesStayVisible() {
        assertEquals("Flash mode 8099", Labels.flashMode(0x8099))
    }
}
