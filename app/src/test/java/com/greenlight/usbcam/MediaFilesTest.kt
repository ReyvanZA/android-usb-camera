package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilesTest {
    @Test fun freeNameKeepsAnUnusedName() {
        assertEquals("DSC_0001.JPG", MediaFiles.freeName("DSC_0001.JPG") { false })
    }

    @Test fun freeNameCountsUpBeforeTheExtension() {
        val taken = setOf("DSC_0001.JPG", "DSC_0001 (1).JPG")
        assertEquals("DSC_0001 (2).JPG", MediaFiles.freeName("DSC_0001.JPG") { it in taken })
        assertEquals("clip (1)", MediaFiles.freeName("clip") { it == "clip" })
        assertEquals(".nomedia (1)", MediaFiles.freeName(".nomedia") { it == ".nomedia" })
    }

    @Test fun freeNameGivesUpCountingEventually() {
        val counted = Regex("""a \(\d{1,3}\)\.jpg""")
        val name = MediaFiles.freeName("a.jpg") { it == "a.jpg" || counted.matches(it) }
        assertTrue(name, name.startsWith("a (") && name.endsWith(").jpg") && name.length > "a (999).jpg".length)
    }

    @Test fun mediaFoldersMatchTheGalleryFilter() {
        assertEquals("Pictures/USB Cam", MediaFiles.PHOTO_DIR)
        assertEquals("Movies/USB Cam", MediaFiles.VIDEO_DIR)
        assertEquals("Download/USB Cam", MediaFiles.RAW_DIR)
    }
}
