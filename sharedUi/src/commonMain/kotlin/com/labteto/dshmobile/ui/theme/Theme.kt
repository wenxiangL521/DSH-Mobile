package com.labteto.dshmobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.labteto.dshmobile.ui.components.HapticPlatform
import com.labteto.dshmobile.ui.components.LocalHapticPlatform

/** SmartSidebar-derived expressive shapes shared by every Material 3 component. */
private val DshShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** The active appearance configuration. */
val LocalThemeCustomization = staticCompositionLocalOf { ThemeCustomization.Default }

/** Whether the user wants touch feedback; read by rememberDsHaptics. */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

/** How strong the user wants touch feedback; read by rememberDsHaptics. */
val LocalHapticStrength = staticCompositionLocalOf { HapticStrength.Normal }

/** True when the active appearance resolves to the dark scheme right now. */
@Composable
fun isDarkTheme(customization: ThemeCustomization): Boolean = when (customization.preference) {
    ThemePreference.LIGHT -> false
    ThemePreference.DARK -> true
    ThemePreference.SYSTEM -> isSystemInDarkTheme()
}

/**
 * The app theme: standard Material 3 baseline light/dark schemes, Material 3 typography and shapes,
 * with the user's text-size and haptics preferences applied. There is no legacy Ink/Paper palette
 * or custom accent mapping.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DshTheme(
    customization: ThemeCustomization = ThemeCustomization.Default,
    hapticPlatform: HapticPlatform? = null,
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(customization)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    val density = LocalDensity.current
    val scaledDensity = Density(density = density.density, fontScale = density.fontScale * customization.fontSize.scale)
    CompositionLocalProvider(
        LocalThemeCustomization provides customization,
        LocalHapticsEnabled provides customization.haptics,
        LocalHapticStrength provides customization.hapticStrength,
        LocalHapticPlatform provides (hapticPlatform ?: LocalHapticPlatform.current),
        LocalDensity provides scaledDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = Typography(),
            shapes = DshShapes,
            content = content,
        )
    }
}

/** Convenience for previews that only care about the scheme. */
@Composable
fun DshTheme(
    preference: ThemePreference,
    content: @Composable () -> Unit,
) = DshTheme(customization = ThemeCustomization(preference = preference), content = content)
