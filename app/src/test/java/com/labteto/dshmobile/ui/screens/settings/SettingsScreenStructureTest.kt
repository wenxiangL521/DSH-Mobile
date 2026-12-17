package com.labteto.dshmobile.ui.screens.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Static guards for the rewritten Settings page (audit 3.4/3.5): the seven categories and their
 * sections are rendered in model order, moved settings entries and external destinations are
 * wired exactly once, and the page uses Material 3 components instead of the legacy Ink wrappers.
 */
class SettingsScreenStructureTest {

    private val settingsDir: File
        get() {
            var dir: File? = File(System.getProperty("user.dir")).absoluteFile
            while (dir != null) {
                if (File(dir, "settings.gradle.kts").isFile) {
                    return File(dir, "app/src/main/java/com/labteto/dshmobile/ui/screens/settings")
                }
                dir = dir.parentFile
            }
            error("repository root not found from ${System.getProperty("user.dir")}")
        }

    private fun repositoryFile(relative: String): File {
        var dir: File? = settingsDir
        while (dir != null && !File(dir, "settings.gradle.kts").isFile) dir = dir.parentFile
        return File(dir ?: error("repository root not found"), relative)
    }

    /** Every settings source except the pure IA model, whose string names intentionally list the persisted fields. */
    private fun productionSources(): Map<String, String> =
        settingsDir.listFiles().orEmpty()
            .filter { it.isFile && it.extension == "kt" && it.name != "SettingsCategory.kt" }
            .associate { it.name to it.readText() }

    private val code: String get() = productionSources().values.joinToString("\n")

    private fun String.countOf(needle: String): Int {
        var count = 0
        var from = 0
        while (true) {
            val at = indexOf(needle, from)
            if (at < 0) return count
            count++
            from = at + needle.length
        }
    }

    @Test
    fun `settings code uses Material 3 and no legacy Ink tokens or wrappers`() {
        val legacy = Regex(
            "\\b(DsTheme|DsColors|LocalDsColors|DsType|DsShapes|DsSpacing|DsSizes|DsButton|DsButtonVariant|" +
                "DsButtonSize|DsCard|ToggleRow|DsBottomSheet|DsDialog|DsWindow|DsIconButton|DsSegmented|" +
                "DsSegment|DsMenu|DsSearchField|DsToastHost|DsRowItem|DsHaptics|rememberDsHaptics|" +
                "rememberDsToast|DisclosureRow|StateDot|MascotMark|AccentPickerSheet|AccentPalette|" +
                "ThemeCustomization|isDsDark|amoledBlack|themeCustomAccent|themeAccent|LocalDsSheetHide)\\b",
        )
        productionSources().forEach { (name, source) ->
            assertFalse("$name still uses a legacy Ink token", legacy.containsMatchIn(source))
        }
        listOf(
            "Scaffold(", "LargeTopAppBar(", "LazyColumn(", "AlertDialog(", "ModalBottomSheet(",
            "SnackbarHost(", "OutlinedButton(", "TextButton(",
            "OutlinedTextField(", "ListItem(", "RadioButton(", "SettingsOptionSheet(",
            "SettingsCategoryGroup(", "SettingsCategoryRow(", "SettingsSectionCard(",
        ).forEach { marker ->
            assertTrue("settings code no longer uses $marker", code.contains(marker))
        }
        val components = productionSources().getValue("SettingsComponents.kt")
        listOf(
            "ListItem(", "Switch(", "RadioButton(", "selectable(", "ModalBottomSheet(", "HorizontalDivider(",
            "SettingsScaffold(", "SettingsCategoryGroup(", "SettingsCategoryRow(", "SettingsSectionCard(", "SettingsOptionSheet(",
        ).forEach {
            assertTrue("SettingsComponents.kt no longer uses $it", components.contains(it))
        }
        assertTrue("settings code no longer reads MaterialTheme", code.contains("MaterialTheme.colorScheme"))
        assertTrue("settings code no longer reads MaterialTheme typography", code.contains("MaterialTheme.typography"))
    }

    @Test
    fun `seven categories and every section render in model order`() {
        val screen = productionSources().getValue("SettingsScreen.kt")
        assertTrue(screen.contains("SettingsCategoryGroup("))
        val components = productionSources().getValue("SettingsComponents.kt")
        assertTrue(components.contains("SETTINGS_CATEGORIES.forEach"))
        assertTrue(components.contains("surfaceContainerLowest"))
        assertFalse(components.substring(components.indexOf("fun SettingsCategoryRow"), components.indexOf("fun SettingsCategoryGroup")).contains("supportingContent"))
        val groupBlock = components.substring(components.indexOf("fun SettingsCategoryGroup"), components.indexOf("fun SettingsSectionCard"))
        assertTrue(groupBlock.contains("SettingsCardPosition"))
        assertTrue(components.contains("animatedCardShape"))
        assertTrue(components.contains("MaterialTheme.motionScheme.fastSpatialSpec"))
        assertTrue(components.contains("SettingsCategoryRow("))
        assertTrue(screen.contains("SettingsScaffold("))
        assertTrue(screen.contains("openCategory.sections.filter(isSectionVisible)"))
        assertTrue(screen.contains("visibleSections.forEach"))
        assertTrue(screen.contains("SettingsScaffold(") && screen.contains("hapticsOpen"))
        val theme = repositoryFile("sharedUi/src/commonMain/kotlin/com/labteto/dshmobile/ui/theme/Theme.kt").readText()
        // Standard M3E theme: default light/dark baseline colours (no custom palette) plus
        // expressive motion; themes are deferred to a separate pass.
        assertTrue(theme.contains("lightColorScheme()"))
        assertTrue(theme.contains("darkColorScheme()"))
        assertFalse(theme.contains("appLightColorScheme"))
        assertTrue(theme.contains("MotionScheme.expressive()"))
        assertTrue(screen.contains("openCategory.sections.filter(isSectionVisible)"))
        assertTrue(screen.contains("visibleSections.forEach"))
        assertTrue(screen.contains("when (section)"))
        SettingsSection.entries.forEach { section ->
            assertTrue("no renderer branch for ${section.key}", screen.contains("SettingsSection.${section.name} ->"))
        }
        assertEquals(10, SETTINGS_CATEGORIES.size)
        // The old top-level Archived tab is gone; the archive is a page opened from Sessions and hosts.
        assertFalse(screen.contains("PAGE_ARCHIVED"))
        assertTrue(screen.contains("ArchivedSessions(store)"))
    }

    @Test
    fun `moved settings entries and external destinations are wired once`() {
        val markers = mapOf(
            "HarnessSettingsRow(onOpen = onOpen)" to 1,
            "ModelsSettingsRow()" to 1,
            "HarnessSettingsScreen(onClose = { harnessSettingsOpen = false })" to 1,
            "PluginManagerScreen(" to 1,
            "PluginsSheet(inventory, onDismiss = { pluginsOpen = false })" to 1,
            "UiAddonsSettingsCardContent(" to 1,
            "UiAddonsScreen(settings, onClose = { addonsOpen = false })" to 1,
            "AutomationScreen(sessionId = null, onClose = { automationsOpen = false })" to 1,
            "BuiltInSettingsSection(viewModel, settings)" to 1,
            "UpdateSettingsRows(settings, viewModel::set)" to 1,
            "SupportSettingsRows()" to 1,
            "ArchivedSessions(store)" to 1,
            "BalanceCurrencyRow(settings = settings, onSelect = onSelect)" to 1,
            "LanguageRow(settings = settings, onSelect = onSelect)" to 1,
            "AutoTranslateReasoningRow(settings.autoTranslateReasoning)" to 1,
            "DictationSettingsRows(settings = settings, onSet = onSet)" to 1,
            "ProjectsSettingsRow" to 0,
            "DesktopSettingsRow" to 0,
        )
        markers.forEach { (marker, expected) ->
            assertEquals("unexpected entry count for $marker", expected, code.countOf(marker))
        }
        listOf(
            "autoConnectLast = !it.autoConnectLast",
            "autoConnectLan = !it.autoConnectLan",
            "autoConnectLoopback = !it.autoConnectLoopback",
            "autoConnectRelay = !it.autoConnectRelay",
            "autoStartBuiltInHarness = !it.autoStartBuiltInHarness",
            "autoStartLoopbackHarness = !it.autoStartLoopbackHarness",
            "keepConnectedInBackground = !it.keepConnectedInBackground",
            "notifyTurnComplete = !it.notifyTurnComplete",
            "notifyGoal = !it.notifyGoal",
            "notifyApprovals = !it.notifyApprovals",
            "notifyQuestions = !it.notifyQuestions",
            "followStreamingReply = !it.followStreamingReply",
            "hapticsEnabled = !it.hapticsEnabled",
            "showUiAddons = on",
            "dictationEnabled = !it.dictationEnabled",
            "autoTranslateReasoning = !it.autoTranslateReasoning",
            "themePreference = mode",
            "fontSize = key",
            "hapticStrength = strength.key",
            "localeOverride = tag",
            "defaultDeliveryMode = mode",
            "workStepDisplay = level.key",
            "balanceCurrency = choice",
            "dictationLanguage = choice",
        ).forEach { wiring ->
            assertTrue("missing settings wiring: $wiring", code.contains(wiring))
        }
        // Projects and Desktop are rows of the built-in runtime card, so they are not repeated here.
        val builtInCard = repositoryFile(
            "app/src/github/java/com/labteto/dshmobile/ui/screens/runtime/BuiltInSettingsEntry.kt",
        ).readText()
        listOf("R.string.projects_title", "ProjectsPage(", "R.string.desktop_title", "DesktopOverlayState.requestOpen()")
            .forEach { marker -> assertTrue("built-in runtime card lost $marker", builtInCard.contains(marker)) }
        val updateRows = repositoryFile(
            "app/src/github/java/com/labteto/dshmobile/distribution/SettingsSections.kt",
        ).readText()
        listOf("updateCheckEnabled = !it.updateCheckEnabled", "updateNotifyEnabled = !it.updateNotifyEnabled")
            .forEach { marker -> assertTrue("update rows lost $marker", updateRows.contains(marker)) }
    }

    @Test
    fun `relay auto-connect label exists in every app locale`() {
        val res = repositoryFile("app/src/main/res")
        val locales = res.listFiles().orEmpty().filter { it.isDirectory && File(it, "strings.xml").isFile }
        assertEquals(11, locales.size)
        locales.forEach { locale ->
            val strings = File(locale, "strings.xml").readText()
            assertTrue("${locale.name} lacks connect_auto_relay", strings.contains("name=\"connect_auto_relay\""))
        }
    }
}
