package com.greenlight.usbcam.ptp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NikonTest {
    private fun iso(c: Choice) = Setting(SettingKey.ISO, c, listOf(c), true)
    private fun auto(raw: Long) = Setting(SettingKey.ISO_AUTO, Choice(raw, Labels.onOff(raw)), emptyList(), true)

    @Test fun autoIsoPropertyIsFoundOnOldAndNewBodies() {
        assertEquals(NikonDriver.DPC_ISOAuto, NikonDriver.autoIsoCode(setOf(0x500F, 0xD054, 0xD16A)))
        assertEquals(NikonDriver.DPC_ISOAutoNew, NikonDriver.autoIsoCode(setOf(0x500F, 0xD16A)))
        assertNull(NikonDriver.autoIsoCode(setOf(0x500F)))
    }

    @Test fun autoIsoSwitchWinsOverTheIsoNumber() {
        val fixed = iso(Choice(400, "ISO 400", 400.0))
        assertTrue(CameraDriver.isoAuto(auto(1), fixed))
        assertFalse(CameraDriver.isoAuto(auto(0), fixed))
        assertFalse(CameraDriver.isoAuto(null, fixed))
    }

    @Test fun withoutTheSwitchAnIsoWithoutANumberMeansAuto() {
        assertTrue(CameraDriver.isoAuto(null, iso(Choice(0xFFFF, "ISO Auto"))))
        assertFalse(CameraDriver.isoAuto(null, null))
        assertFalse(CameraDriver.isoAuto(auto(0), iso(Choice(0xFFFF, "ISO Auto"))))
    }

    @Test fun onOffLabels() {
        assertEquals("Off", Labels.onOff(0))
        assertEquals("On", Labels.onOff(1))
    }
}
