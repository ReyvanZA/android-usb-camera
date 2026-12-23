package com.greenlight.usbcam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ScreenTextsTest {
    @Test fun statusSplitsIntoTitleAndExplanation() {
        assertEquals("Title" to "First.\n\nSecond.", StatusView.parts("Title\n\nFirst.\n\nSecond."))
        assertEquals("Only a title" to "", StatusView.parts("Only a title"))
    }

    @Test fun everyDrawableAndStringIsUsed() {
        val source = File("src/main").walkTopDown().filter { it.extension == "kt" || it.extension == "xml" }.associate { it.path to it.readText() }
        fun unused(names: List<String>, kind: String) = names.filterNot { name ->
            val used = Regex("""(?:@$kind/|R\.$kind\.)$name\b""")
            source.values.any(used::containsMatchIn)
        }
        val drawables = File("src/main/res/drawable").listFiles()!!.map { it.nameWithoutExtension }
        assertTrue("unused drawables ${unused(drawables, "drawable")}", unused(drawables, "drawable").isEmpty())
        val strings = TestTexts().strings.keys.toList()
        assertTrue("unused texts ${unused(strings, "string")}", unused(strings, "string").isEmpty())
    }

    @Test fun galleryGroupsByLocalDayNewestFirst() {
        fun item(time: LocalDateTime) = time.toEpochSecond(ZoneOffset.UTC)
        val late = LocalDateTime.of(2026, 12, 22, 23, 30)
        val next = LocalDateTime.of(2026, 12, 23, 9, 0)
        val times = listOf(item(next), item(late))
        assertEquals(listOf(LocalDate.of(2026, 12, 23), LocalDate.of(2026, 12, 22)), times.map { Gallery.dayOf(it, ZoneOffset.UTC) })
        assertEquals(LocalDate.of(2026, 12, 23), Gallery.dayOf(item(late), ZoneId.of("Europe/Amsterdam")))
    }
}
