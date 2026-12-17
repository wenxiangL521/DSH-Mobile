package com.labteto.dshmobile.ui.screens.settings

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The extra Settings tool strings stay translated in all 11 locales. */
class SettingsToolsStringsTest {
    private val locales = listOf(
        "", "-ar", "-bn", "-es", "-fr", "-hi", "-pt", "-ru", "-th", "-ur", "-zh-rCN",
    )

    private fun keys(locale: String): Set<String> {
        val file = File("src/main/res/values$locale/strings_settings_tools.xml")
        assertTrue("missing $file", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val names = LinkedHashSet<String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            names += node.attributes.getNamedItem("name").nodeValue
            assertTrue("blank ${node.attributes.getNamedItem("name").nodeValue} in values$locale", node.textContent.isNotBlank())
        }
        return names
    }

    @Test fun `all 11 locales share the settings tool keys`() {
        val base = keys("")
        assertTrue(base.contains("settings_search_hint"))
        assertTrue(base.contains("ssh_connect_title"))
        assertTrue(base.contains("settings_notifications_approvals"))
        locales.forEach { locale ->
            assertEquals("values$locale keys differ", base, keys(locale))
        }
    }
}
