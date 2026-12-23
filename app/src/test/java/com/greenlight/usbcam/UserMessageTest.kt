package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class UserMessageTest {
    private val texts = TestTexts()

    @Test fun fullStorageIsExplained() {
        assertEquals("the phone's storage is full", userMessage(IOException("write failed", IOException("ENOSPC (No space left on device)")), texts))
    }

    @Test fun permissionAndIoErrors() {
        assertEquals("the app isn't allowed to save files (check its permissions)", userMessage(SecurityException("denied"), texts))
        assertEquals("the file couldn't be written", userMessage(IOException("EIO"), texts))
    }

    @Test fun otherErrorsShowTheirMessageOrType() {
        assertEquals("boom", userMessage(IllegalStateException("boom"), texts))
        assertEquals("an unexpected error (IllegalStateException)", userMessage(IllegalStateException(), texts))
    }

    @Test fun explainedErrorsAreTranslated() {
        val refused = ExplainedException(R.string.err_gallery_refused, "refused")
        assertEquals("the gallery refused to create a new file", userMessage(refused, texts))
        assertEquals("de galerij weigerde een nieuw bestand aan te maken", userMessage(refused, TestTexts("nl")))
    }
}
