package com.greenlight.usbcam.ptp

import com.greenlight.usbcam.ExplainedException
import com.greenlight.usbcam.R
import com.greenlight.usbcam.TestTexts
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraTextsTest {
    private val english = TestTexts()
    private val german = TestTexts("de")

    @Test fun englishLabelsStayAsTheDriversWriteThem() {
        for (label in listOf("Auto", "Off", "Daylight", "Bulb", "ISO Auto", "Custom 2", "Movie P", "Mode 8021", "Flash mode 8099", "Rear-curtain sync"))
            assertEquals(label, CameraTexts.label(english, label))
    }

    @Test fun labelsAreTranslated() {
        assertEquals("Tageslicht", CameraTexts.label(german, "Daylight"))
        assertEquals("Benutzerdefiniert 2", CameraTexts.label(german, "Custom 2"))
        assertEquals("B 门", CameraTexts.label(TestTexts("zh"), "Bulb"))
    }

    @Test fun cameraNotationIsLeftAlone() {
        for (label in listOf("1/250", "2.5\"", "f/5.6", "ISO 100", "+⅓", "AF-C", "M", "Tv", "WB 9999", "?"))
            assertEquals(label, CameraTexts.label(german, label))
    }

    @Test fun cameraAnswersAreExplained() {
        assertEquals("die Kamera ist beschäftigt", CameraTexts.reason(german, PtpException(Ptp.RC_DeviceBusy, 0x100E)))
        assertEquals("the camera answered general error to operation 0x100E", CameraTexts.reason(english, PtpException(Ptp.RC_GeneralError, 0x100E)))
        assertEquals("the camera answered 0xA0FF to operation 0x100E", CameraTexts.reason(english, PtpException(0xA0FF, 0x100E)))
    }

    @Test fun settingsAndValuesInsideAReasonAreTranslated() {
        val e = ExplainedException(R.string.err_not_moved, "log", SettingKey.WB, Choice(4, "Daylight"), CameraTexts.Unknown)
        assertEquals("die Kamera hat Weißabgleich nicht auf Tageslicht geändert (Wert blieb bei unbekannt)", CameraTexts.reason(german, e))
        assertEquals("log", e.message)
    }

    @Test fun otherErrors() {
        assertEquals("this camera doesn't support it", CameraTexts.reason(english, UnsupportedOperationException("bulb")))
        assertEquals("boom", CameraTexts.reason(english, IllegalStateException("boom")))
    }
}
