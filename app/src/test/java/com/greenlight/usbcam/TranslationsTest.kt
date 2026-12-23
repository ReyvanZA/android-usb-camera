package com.greenlight.usbcam

import com.greenlight.usbcam.ptp.CameraTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File

class TranslationsTest {
    private val english = TestTexts()
    private val translated = TestTexts.LANGUAGES.associateWith { TestTexts(it) }
    private val placeholder = Regex("""%(?:(\d+)\$)?[sd%]""")

    private fun placeholders(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

    @Test fun everyLanguageHasEveryText() {
        for ((language, texts) in translated) {
            assertEquals(language, english.strings.keys - english.fixed, texts.strings.keys)
            assertEquals(language, english.plurals.keys, texts.plurals.keys)
        }
    }

    @Test fun placeholdersMatchTheEnglishText() {
        for ((language, texts) in translated) {
            for ((name, text) in texts.strings) assertEquals("$language $name", placeholders(english.strings.getValue(name)), placeholders(text))
            for ((name, forms) in texts.plurals) for (text in forms.values) assertEquals("$language $name", listOf("%1\$d"), placeholders(text))
        }
    }

    @Test fun listsKeepTheirLength() {
        fun sizes(dir: String): Map<String, Int> {
            val arrays = TestTexts.parse(File("src/main/res/$dir/arrays.xml")).getElementsByTagName("string-array")
            return (0 until arrays.length).map { arrays.item(it) as Element }.filter { it.getAttribute("translatable") != "false" }
                .associate { it.getAttribute("name") to it.getElementsByTagName("item").length }
        }
        for (language in TestTexts.LANGUAGES) assertEquals(language, sizes("values"), sizes("values-$language"))
    }

    @Test fun layoutsAndMenusHaveNoHardCodedText() {
        val attribute = Regex("""(?:android|app):(?:text|hint|title|summary|label|contentDescription)="([^"@]*\p{L}{2,}[^"]*)"""")
        val bad = File("src/main/res").walkTopDown().filter { it.extension == "xml" && !it.parentFile.name.startsWith("values") }
            .flatMap { file -> attribute.findAll(file.readText()).map { "${file.name}: ${it.groupValues[1]}" } }.toList()
        assertTrue("hard-coded text in $bad", bad.isEmpty())
    }

    @Test fun screensHaveNoHardCodedMessages() {
        val message = Regex("""\b(?:toast|showStatus|message|status|setTitle|setMessage|setPositiveButton|setNegativeButton|setContentTitle|makeText)\((?:this, )?\s*"[^"\n]*\p{L}{2,}""")
        val bad = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
            .flatMap { file -> message.findAll(file.readText()).map { "${file.name}: ${it.value}" } }.toList()
        assertTrue("hard-coded message in $bad", bad.isEmpty())
    }

    @Test fun everyCameraLabelIsTranslatedOrIsCameraNotation() {
        val notation = Regex("""[A-Z0-9+\-]{1,5}|Tv|Av|Fv|Auto\+|x 200|f/--|1/|[⅓½⅔]""")
        val written = Regex("""(?:\bto|->|Choice\(\w+,|\?:|else) "([^"$%]+)"""")
        val files = File("src/main/java/com/greenlight/usbcam/ptp").listFiles()!!.filter { it.name.endsWith("Driver.kt") || it.name == "Labels.kt" }
        val labels = files.flatMap { file -> written.findAll(file.readText()).map { it.groupValues[1] } }.toSet() - setOf("Camera", "yes", "no", "?")
        assertTrue("found only $labels", labels.size > 60)
        val missing = labels.filterNot { CameraTexts.knows(it) || notation.matches(it) }
        assertTrue("camera labels without a translation: $missing", missing.isEmpty())
    }
}
