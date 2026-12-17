package com.labteto.dshmobile.ui.screens.settings

import com.labteto.dshmobile.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Settings IA strings, in all eleven languages: the same keys everywhere, every one filled in,
 * no dash used as punctuation, and the keys are exactly the ones the pure model points at. They stay
 * out of `strings_harness_settings.xml`, `strings_ui_addons.xml` and `strings_account.xml`, whose
 * tests require their own `hs_`/`ua_`/`acct_` prefixes.
 */
class SettingsIaStringsTest {
    private val res = File("src/main/res")
    private val fileName = "strings_settings_ia.xml"
    private val argument = Regex("%[0-9]+[$][sd]")
    private val archivedPageTitle = "settings_archived_page_title"

    private fun strings(directory: File): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(directory, fileName))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) }
            .associate { it.attributes.getNamedItem("name").nodeValue to it.textContent }
    }

    private val locales get() = res.listFiles()!!.filter { File(it, "strings.xml").exists() }.sortedBy { it.name }

    private fun resourceName(id: Int): String =
        R.string::class.java.fields.firstOrNull { it.getInt(null) == id }?.name
            ?: error("R.string has no field with id $id")

    private val expectedKeys: Set<String>
        get() = buildSet {
            SETTINGS_CATEGORIES.forEach { category -> add(resourceName(category.titleRes)) }
            SettingsSection.entries.forEach { section -> add(resourceName(section.titleRes)) }
            add(archivedPageTitle)
        }

    @Test
    fun `every language has the file in its own folder`() {
        assertEquals(11, locales.size)
        locales.forEach { assertTrue(it.name, File(it, fileName).isFile) }
    }

    @Test
    fun `the model title resources and the archived title are the category and section key names`() {
        assertEquals(
            setOf(
                "settings_category_connection",
                "settings_category_notifications",
                "settings_category_appearance",
                "settings_category_general",
                "settings_category_models_account",
                "settings_category_voice",
                "settings_category_extensions",
                "settings_category_runtime",
                "settings_category_data_updates",
                "settings_category_about_support",
            ),
            SETTINGS_CATEGORIES.map { resourceName(it.titleRes) }.toSet(),
        )
        assertEquals(
            SettingsSection.entries.map { "settings_section_${it.key}" }.toSet(),
            SettingsSection.entries.map { resourceName(it.titleRes) }.toSet(),
        )
        assertTrue(archivedPageTitle in R.string::class.java.fields.map { it.name })
    }

    @Test
    fun `every language translates every key and keeps the key set exact`() {
        val expected = expectedKeys
        assertEquals(10 + SettingsSection.entries.size + 1, expected.size)
        val baseline = strings(File(res, "values"))
        assertEquals("values", expected, baseline.keys)
        assertTrue(baseline.keys.all { it.startsWith("settings_") })
        locales.forEach { directory ->
            val translated = strings(directory)
            assertEquals(directory.name, expected, translated.keys)
            translated.forEach { (key, text) ->
                assertTrue("${directory.name}/$key is blank", text.isNotBlank())
            }
        }
    }

    @Test
    fun `no string uses an em dash, an en dash or a spaced hyphen`() {
        locales.forEach { directory ->
            strings(directory).forEach { (key, text) ->
                assertFalse("${directory.name}/$key", text.contains('—') || text.contains('–'))
                assertFalse("${directory.name}/$key", text.contains(" - "))
            }
        }
    }

    @Test
    fun `no string carries a format argument that nothing fills`() {
        locales.forEach { directory ->
            strings(directory).forEach { (key, text) ->
                assertFalse("${directory.name}/$key", argument.containsMatchIn(text))
            }
        }
    }
}
