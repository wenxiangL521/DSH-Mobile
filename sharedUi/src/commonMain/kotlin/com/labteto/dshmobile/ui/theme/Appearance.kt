package com.labteto.dshmobile.ui.theme

/** Theme preference, mirroring the harness Appearance row (light|dark|system). */
enum class ThemePreference {
    LIGHT, DARK, SYSTEM;

    companion object {
        fun of(value: String?): ThemePreference = when (value?.lowercase()) {
            "light" -> LIGHT
            "dark" -> DARK
            else -> SYSTEM
        }
    }
}

/** The stored form of a preference, for `AppSettings.themePreference`. */
val ThemePreference.storageKey: String
    get() = when (this) {
        ThemePreference.LIGHT -> "light"
        ThemePreference.DARK -> "dark"
        ThemePreference.SYSTEM -> "system"
    }

/** App-level text size multiplier, applied on top of the system font scale. */
enum class FontSizeOption(val key: String, val label: String, val scale: Float) {
    Compact("compact", "Compact", 0.92f),
    Default("default", "Default", 1f),
    Large("large", "Large", 1.08f),
    Larger("larger", "Larger", 1.16f);

    companion object {
        fun of(key: String?): FontSizeOption = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** How hard the app's haptic effects hit. */
enum class HapticStrength(val key: String, val scale: Float) {
    Light("light", 0.6f),
    Normal("normal", 1f),
    Strong("strong", 1.4f);

    companion object {
        fun of(key: String?): HapticStrength = entries.firstOrNull { it.key == key } ?: Normal
    }
}

/** The appearance configuration read by [DshTheme]. No legacy Ink/Paper tokens remain. */
data class ThemeCustomization(
    val preference: ThemePreference = ThemePreference.SYSTEM,
    val fontSize: FontSizeOption = FontSizeOption.Default,
    val haptics: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.Normal,
) {
    companion object {
        val Default = ThemeCustomization()
    }
}
