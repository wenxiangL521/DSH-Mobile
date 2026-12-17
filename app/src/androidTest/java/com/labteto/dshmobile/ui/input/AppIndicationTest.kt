package com.labteto.dshmobile.ui.input

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.ui.theme.DshTheme
import com.labteto.dshmobile.ui.theme.ThemeCustomization
import com.labteto.dshmobile.ui.theme.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Every plain `clickable` in the app shows that it is pressed through Material 3's standard ripple.
 *
 * These hold a finger on a `clickable` and a `toggleable` inside [DshTheme] and sample a pixel, and
 * check that a target that explicitly opts out of an indication still shows nothing.
 *
 * Runs on API 35 or older (the Compose test rule needs Espresso, which cannot run on Android 16+).
 */
class AppIndicationTest {
    @get:Rule val compose = createComposeRule()

    private fun pixel(tag: String): Int {
        val image = compose.onNodeWithTag(tag).captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels, 0, 0, image.width, image.height)
        return pixels[(image.height / 2) * image.width + image.width - 12]
    }

    private fun hold(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { down(center) }
        compose.waitForIdle()
    }

    private fun release(tag: String) {
        compose.onNodeWithTag(tag).performTouchInput { up() }
        compose.waitForIdle()
    }

    private fun show(dark: Boolean) {
        compose.setContent {
            DshTheme(
                customization = ThemeCustomization.Default.copy(preference = if (dark) ThemePreference.DARK else ThemePreference.LIGHT),
            ) {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.background(colors.background)) {
                    Box(Modifier.testTag("row").size(240.dp, 56.dp).background(colors.surfaceContainerLow).clickable { })
                    Box(Modifier.testTag("switch").size(240.dp, 56.dp).background(colors.surfaceContainerLow).toggleable(false) { })
                    Box(Modifier.testTag("silent").size(240.dp, 56.dp).background(colors.surfaceContainerLow).clickable(interactionSource = null, indication = null) { })
                    Card(onClick = { }, modifier = Modifier.width(240.dp).testTag("card")) { Box(Modifier.size(24.dp)) }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertPressShows(tag: String, dark: Boolean): Int {
        val rest = pixel(tag)
        hold(tag)
        val pressed = pixel(tag)
        assertNotEquals("holding $tag changes it", rest, pressed)
        val restLight = Color(rest).luminance()
        val pressedLight = Color(pressed).luminance()
        assertTrue(
            "the pressed tone moves $tag away from the page (rest $restLight, pressed $pressedLight)",
            if (dark) pressedLight > restLight else pressedLight < restLight,
        )
        release(tag)
        assertEquals("lifting from $tag gives it back", rest, pixel(tag))
        return pressed
    }

    private fun assertEveryKindShowsAPress(dark: Boolean) {
        show(dark)
        val row = assertPressShows("row", dark)
        assertPressShows("switch", dark)
        assertPressShows("card", dark)
        // Keep the computed row tone referenced for debugging failures.
        assertTrue("pressed row colour changed", Color(row) != Color.Unspecified)
    }

    @Test fun aClickableAndAToggleShowAPressInTheDarkTheme() = assertEveryKindShowsAPress(dark = true)

    @Test fun aClickableAndAToggleShowAPressInTheLightTheme() = assertEveryKindShowsAPress(dark = false)

    @Test fun aTargetWithoutAnIndicationStillShowsNothing() {
        show(dark = true)
        val rest = pixel("silent")
        hold("silent")
        assertEquals(rest, pixel("silent"))
        release("silent")
    }
}
