package com.greenlight.usbcam.ptp

import com.greenlight.usbcam.ptp.CameraDriver.Companion.Family
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DriverPickTest {
    private fun pick(vid: Int, ext: Long = 6, ops: Set<Int> = emptySet(), props: Set<Int> = emptySet(),
                     maker: String = "", model: String = "", probe: () -> Boolean = { false }) =
        CameraDriver.pick(vid, ext, ops, props, maker, model, probe)

    @Test fun existingBrandsKeepTheirDrivers() {
        assertEquals(Family.CANON, pick(Ptp.VENDOR_CANON, ops = setOf(CanonDriver.OC_GetEvent)))
        assertEquals(Family.NIKON, pick(Ptp.VENDOR_NIKON))
        assertEquals(Family.NIKON, pick(0x1234, ext = 0x0A))
        assertEquals(Family.SONY, pick(Ptp.VENDOR_SONY, ops = setOf(SonyDriver.OC_SDIOConnect)))
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_CANON))
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_SONY))
    }

    @Test fun fujifilmNeedsItsRemoteProperties() {
        assertEquals(Family.FUJI, pick(Ptp.VENDOR_FUJI, props = setOf(FujiDriver.DPC_PriorityMode)))
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_FUJI, props = setOf(0x5001)))
    }

    @Test fun olympusIsPickedByName() {
        assertEquals(Family.OLYMPUS, pick(Ptp.VENDOR_OLYMPUS, maker = "OLYMPUS", model = "E-M1MarkIII"))
        assertEquals(Family.OLYMPUS, pick(Ptp.VENDOR_OMSYSTEM, maker = "OMSYSTEM", model = "OM-1"))
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_OLYMPUS, maker = "OLYMPUS", model = "E-3"))
    }

    @Test fun panasonicIsPickedByCommandOrByAskingTheCamera() {
        assertEquals(Family.PANASONIC, pick(Ptp.VENDOR_PANASONIC, ops = setOf(PanasonicDriver.OC_GetProperty)))
        assertEquals(Family.PANASONIC, pick(Ptp.VENDOR_PANASONIC, ext = PanasonicDriver.EXTENSION, probe = { true }))
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_PANASONIC, ext = PanasonicDriver.EXTENSION, probe = { false }))
    }

    @Test fun otherCamerasAreNeverAskedThePanasonicQuestion() {
        var asked = false
        assertEquals(Family.STANDARD, pick(Ptp.VENDOR_PENTAX, ext = PanasonicDriver.EXTENSION, probe = { asked = true; true }))
        assertEquals(Family.NIKON, pick(Ptp.VENDOR_NIKON, probe = { asked = true; true }))
        assertFalse(asked)
    }
}
