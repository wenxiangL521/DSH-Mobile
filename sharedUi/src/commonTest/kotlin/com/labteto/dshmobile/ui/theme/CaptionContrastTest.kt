package com.labteto.dshmobile.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.labteto.dshmobile.testing.assertTrue
import kotlin.test.Test

/**
 * Caption and secondary text now use Material 3's semantic roles (`onSurfaceVariant` on the
 * surface container rungs) instead of the legacy Ink palette. These pin the M3 baseline contrast
 * so a future theme edit cannot make small labels unreadable.
 */
class CaptionContrastTest {

    private fun ratio(fg: Color, bg: Color) = contrastRatio(fg, bg)

    @Test
    fun `light M3 secondary text clears 4_5 on every surface container`() {
        val scheme = lightColorScheme()
        val label = scheme.onSurfaceVariant
        listOf(
            "background" to scheme.background,
            "surface" to scheme.surface,
            "low" to scheme.surfaceContainerLow,
            "container" to scheme.surfaceContainer,
            "high" to scheme.surfaceContainerHigh,
            "highest" to scheme.surfaceContainerHighest,
        ).forEach { (name, fill) ->
            assertTrue("light $name ${ratio(label, fill)}", ratio(label, fill) >= 4.5)
        }
    }

    @Test
    fun `dark M3 secondary text clears 4_5 on every surface container`() {
        val scheme = darkColorScheme()
        val label = scheme.onSurfaceVariant
        listOf(
            "background" to scheme.background,
            "surface" to scheme.surface,
            "low" to scheme.surfaceContainerLow,
            "container" to scheme.surfaceContainer,
            "high" to scheme.surfaceContainerHigh,
            "highest" to scheme.surfaceContainerHighest,
        ).forEach { (name, fill) ->
            assertTrue("dark $name ${ratio(label, fill)}", ratio(label, fill) >= 4.5)
        }
    }

    @Test
    fun `primary M3 text clears 4_5 on light and dark surfaces`() {
        listOf("light" to lightColorScheme(), "dark" to darkColorScheme()).forEach { (name, scheme) ->
            assertTrue("$name primary ${ratio(scheme.primary, scheme.surface)}", ratio(scheme.primary, scheme.surface) >= 4.5)
            assertTrue("$name onContainer ${ratio(scheme.onPrimaryContainer, scheme.primaryContainer)}", ratio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5)
        }
    }

    @Test
    fun `onSurface outranks onSurfaceVariant in both schemes`() {
        listOf("light" to lightColorScheme(), "dark" to darkColorScheme()).forEach { (name, scheme) ->
            val strong = ratio(scheme.onSurface, scheme.surface)
            val secondary = ratio(scheme.onSurfaceVariant, scheme.surface)
            assertTrue("$name onSurface $strong >= onSurfaceVariant $secondary", strong >= secondary)
            assertTrue("$name onSurface $strong >= 4.5", strong >= 4.5)
        }
    }
}
