package com.greenlight.usbcam

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TestTexts(language: String = "") : Texts {
    private val root = parse(File("src/main/res/values${if (language.isEmpty()) "" else "-$language"}/strings.xml"))

    val strings: Map<String, String> = elements("string").associate { it.getAttribute("name") to clean(it.textContent) }
    val fixed: Set<String> = elements("string").filter { it.getAttribute("translatable") == "false" }.map { it.getAttribute("name") }.toSet()
    val plurals: Map<String, Map<String, String>> = elements("plurals").associate { p ->
        val items = p.getElementsByTagName("item")
        p.getAttribute("name") to (0 until items.length).map { items.item(it) as Element }.associate { it.getAttribute("quantity") to clean(it.textContent) }
    }

    override fun get(id: Int, vararg args: Any): String {
        val text = strings.getValue(STRING_NAMES.getValue(id))
        return if (args.isEmpty()) text else text.format(*args)
    }

    override fun count(id: Int, n: Int): String {
        val forms = plurals.getValue(PLURAL_NAMES.getValue(id))
        return (forms[if (n == 1) "one" else "other"] ?: forms.getValue("other")).format(n)
    }

    private fun elements(tag: String): List<Element> =
        root.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    companion object {
        val LANGUAGES = listOf("de", "fr", "es", "nl", "zh")
        private val STRING_NAMES = R.string::class.java.fields.associate { it.getInt(null) to it.name }
        private val PLURAL_NAMES = R.plurals::class.java.fields.associate { it.getInt(null) to it.name }

        fun parse(file: File): Element = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

        private fun clean(raw: String) = raw.removeSurrounding("\"").replace("\\n", "\n").replace("\\'", "'").replace("\\\"", "\"")
    }
}
