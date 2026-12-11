package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class UserMessageTest {
    @Test fun fullStorageIsExplained() {
        assertEquals("the phone's storage is full", userMessage(IOException("write failed", IOException("ENOSPC (No space left on device)"))))
    }

    @Test fun permissionAndIoErrors() {
        assertEquals("the app isn't allowed to save files (check its permissions)", userMessage(SecurityException("denied")))
        assertEquals("the file couldn't be written", userMessage(IOException("EIO")))
    }

    @Test fun otherErrorsShowTheirMessageOrType() {
        assertEquals("boom", userMessage(IllegalStateException("boom")))
        assertEquals("an unexpected error (IllegalStateException)", userMessage(IllegalStateException()))
    }
}
