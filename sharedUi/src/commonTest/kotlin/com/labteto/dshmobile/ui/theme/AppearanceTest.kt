package com.labteto.dshmobile.ui.theme

import com.labteto.dshmobile.testing.assertEquals
import com.labteto.dshmobile.testing.assertTrue
import kotlin.test.Test

class AppearanceTest {

    @Test
    fun themePreference_readsStoredStrings() {
        assertEquals(ThemePreference.LIGHT, ThemePreference.of("light"))
        assertEquals(ThemePreference.DARK, ThemePreference.of("dark"))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.of("system"))
        assertEquals(ThemePreference.DARK, ThemePreference.of("DARK"))
    }

    @Test
    fun themePreference_fallsBackToSystem() {
        assertEquals(ThemePreference.SYSTEM, ThemePreference.of(null))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.of(""))
        assertEquals(ThemePreference.SYSTEM, ThemePreference.of("purple"))
    }

    @Test
    fun fontSize_readsStoredKeys() {
        FontSizeOption.entries.forEach { option ->
            assertEquals(option, FontSizeOption.of(option.key))
        }
        assertEquals(FontSizeOption.Default, FontSizeOption.of(null))
        assertEquals(FontSizeOption.Default, FontSizeOption.of("huge"))
    }

    @Test
    fun fontSizeScalesAreOrdered_andDefaultIsNeutral() {
        assertEquals(1f, FontSizeOption.Default.scale)
        assertTrue(FontSizeOption.Compact.scale < FontSizeOption.Default.scale)
        assertTrue(FontSizeOption.Default.scale < FontSizeOption.Large.scale)
        assertTrue(FontSizeOption.Large.scale < FontSizeOption.Larger.scale)
    }

    @Test
    fun hapticStrength_readsStoredKeys() {
        HapticStrength.entries.forEach { strength ->
            assertEquals(strength, HapticStrength.of(strength.key))
        }
        assertEquals(HapticStrength.Normal, HapticStrength.of(null))
        assertEquals(HapticStrength.Normal, HapticStrength.of("nope"))
    }

    @Test
    fun defaultCustomization_isSystemScheme() {
        val defaults = ThemeCustomization.Default
        assertEquals(ThemePreference.SYSTEM, defaults.preference)
        assertEquals(FontSizeOption.Default, defaults.fontSize)
        assertEquals(true, defaults.haptics)
        assertEquals(HapticStrength.Normal, defaults.hapticStrength)
    }
}
