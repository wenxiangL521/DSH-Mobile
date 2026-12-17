package com.labteto.dshmobile.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the Android keycode to X11 keysym mapper and hardware key tracker. */
class VncKeyMapperTest {

    @Test
    fun `android constants mirror KeyEvent values`() {
        assertEquals(4, VncKeyMapper.KEYCODE_BACK)
        assertEquals(7, VncKeyMapper.KEYCODE_0)
        assertEquals(16, VncKeyMapper.KEYCODE_9)
        assertEquals(19, VncKeyMapper.KEYCODE_DPAD_UP)
        assertEquals(20, VncKeyMapper.KEYCODE_DPAD_DOWN)
        assertEquals(21, VncKeyMapper.KEYCODE_DPAD_LEFT)
        assertEquals(22, VncKeyMapper.KEYCODE_DPAD_RIGHT)
        assertEquals(29, VncKeyMapper.KEYCODE_A)
        assertEquals(54, VncKeyMapper.KEYCODE_Z)
        assertEquals(57, VncKeyMapper.KEYCODE_ALT_LEFT)
        assertEquals(59, VncKeyMapper.KEYCODE_SHIFT_LEFT)
        assertEquals(61, VncKeyMapper.KEYCODE_TAB)
        assertEquals(66, VncKeyMapper.KEYCODE_ENTER)
        assertEquals(67, VncKeyMapper.KEYCODE_DEL)
        assertEquals(92, VncKeyMapper.KEYCODE_PAGE_UP)
        assertEquals(93, VncKeyMapper.KEYCODE_PAGE_DOWN)
        assertEquals(111, VncKeyMapper.KEYCODE_ESCAPE)
        assertEquals(112, VncKeyMapper.KEYCODE_FORWARD_DEL)
        assertEquals(113, VncKeyMapper.KEYCODE_CTRL_LEFT)
        assertEquals(117, VncKeyMapper.KEYCODE_META_LEFT)
        assertEquals(122, VncKeyMapper.KEYCODE_MOVE_HOME)
        assertEquals(123, VncKeyMapper.KEYCODE_MOVE_END)
        assertEquals(1, VncKeyMapper.META_SHIFT_ON)
        assertEquals(2, VncKeyMapper.META_ALT_ON)
        assertEquals(0x1000, VncKeyMapper.META_CTRL_ON)
        assertEquals(0x10000, VncKeyMapper.META_META_ON)
    }

    @Test
    fun `letters and digits map to ASCII keysyms with shift variants`() {
        assertEquals('a'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_A))
        assertEquals('m'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_A + 12))
        assertEquals('z'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_Z))
        assertEquals('A'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_A, VncKeyMapper.META_SHIFT_ON))
        assertEquals('Z'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_Z, VncKeyMapper.META_SHIFT_ON))
        val shiftedDigits = ")!@#\$%^&*("
        for (index in 0..9) {
            val code = VncKeyMapper.KEYCODE_0 + index
            assertEquals('0'.code + index, VncKeyMapper.keysymForAndroidKey(code))
            assertEquals(shiftedDigits[index].code, VncKeyMapper.keysymForAndroidKey(code, VncKeyMapper.META_SHIFT_ON))
        }
    }

    @Test
    fun `punctuation maps both unshifted and shifted glyphs`() {
        assertSymbol(VncKeyMapper.KEYCODE_COMMA, ',', '<')
        assertSymbol(VncKeyMapper.KEYCODE_PERIOD, '.', '>')
        assertSymbol(VncKeyMapper.KEYCODE_SLASH, '/', '?')
        assertSymbol(VncKeyMapper.KEYCODE_SEMICOLON, ';', ':')
        assertSymbol(VncKeyMapper.KEYCODE_APOSTROPHE, '\'', '"')
        assertSymbol(VncKeyMapper.KEYCODE_LEFT_BRACKET, '[', '{')
        assertSymbol(VncKeyMapper.KEYCODE_RIGHT_BRACKET, ']', '}')
        assertSymbol(VncKeyMapper.KEYCODE_BACKSLASH, '\\', '|')
        assertSymbol(VncKeyMapper.KEYCODE_MINUS, '-', '_')
        assertSymbol(VncKeyMapper.KEYCODE_EQUALS, '=', '+')
        assertSymbol(VncKeyMapper.KEYCODE_GRAVE, '`', '~')
        assertEquals(0x20, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_SPACE))
        assertEquals(0x20, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_SPACE, VncKeyMapper.META_SHIFT_ON))
        assertEquals('@'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_AT))
        assertEquals('+'.code, VncKeyMapper.keysymForAndroidKey(VncKeyMapper.KEYCODE_PLUS))
    }

    @Test
    fun `navigation and editing keys map to X11 keysyms`() {
        assertEquals(0xff0d, map(VncKeyMapper.KEYCODE_ENTER))
        assertEquals(0xff08, map(VncKeyMapper.KEYCODE_DEL))
        assertEquals(0xff09, map(VncKeyMapper.KEYCODE_TAB))
        assertEquals(0xff1b, map(VncKeyMapper.KEYCODE_ESCAPE))
        assertEquals(0xffff, map(VncKeyMapper.KEYCODE_FORWARD_DEL))
        assertEquals(0xff63, map(VncKeyMapper.KEYCODE_INSERT))
        assertEquals(0xff51, map(VncKeyMapper.KEYCODE_DPAD_LEFT))
        assertEquals(0xff52, map(VncKeyMapper.KEYCODE_DPAD_UP))
        assertEquals(0xff53, map(VncKeyMapper.KEYCODE_DPAD_RIGHT))
        assertEquals(0xff54, map(VncKeyMapper.KEYCODE_DPAD_DOWN))
        assertEquals(0xff50, map(VncKeyMapper.KEYCODE_MOVE_HOME))
        assertEquals(0xff57, map(VncKeyMapper.KEYCODE_MOVE_END))
        assertEquals(0xff55, map(VncKeyMapper.KEYCODE_PAGE_UP))
        assertEquals(0xff56, map(VncKeyMapper.KEYCODE_PAGE_DOWN))
        assertEquals(0xffbe, map(VncKeyMapper.KEYCODE_F1))
        assertEquals(0xffc9, map(VncKeyMapper.KEYCODE_F12))
    }

    @Test
    fun `modifier keys map to left and right X11 keysyms and meta state helpers`() {
        assertEquals(0xffe1, map(VncKeyMapper.KEYCODE_SHIFT_LEFT))
        assertEquals(0xffe2, map(VncKeyMapper.KEYCODE_SHIFT_RIGHT))
        assertEquals(0xffe3, map(VncKeyMapper.KEYCODE_CTRL_LEFT))
        assertEquals(0xffe4, map(VncKeyMapper.KEYCODE_CTRL_RIGHT))
        assertEquals(0xffe9, map(VncKeyMapper.KEYCODE_ALT_LEFT))
        assertEquals(0xffea, map(VncKeyMapper.KEYCODE_ALT_RIGHT))
        assertEquals(0xffe7, map(VncKeyMapper.KEYCODE_META_LEFT))
        assertEquals(0xffe8, map(VncKeyMapper.KEYCODE_META_RIGHT))
        val all = VncKeyMapper.META_SHIFT_ON or VncKeyMapper.META_CTRL_ON or
            VncKeyMapper.META_ALT_ON or VncKeyMapper.META_META_ON
        assertTrue(VncKeyMapper.isShiftPressed(all))
        assertTrue(VncKeyMapper.isCtrlPressed(all))
        assertTrue(VncKeyMapper.isAltPressed(all))
        assertTrue(VncKeyMapper.isMetaPressed(all))
        assertTrue(VncKeyMapper.isShiftPressed(VncKeyMapper.META_SHIFT_LEFT_ON))
        assertFalse(VncKeyMapper.isShiftPressed(VncKeyMapper.META_CTRL_ON))
        assertFalse(VncKeyMapper.isCtrlPressed(VncKeyMapper.META_SHIFT_ON))
    }

    @Test
    fun `system and unknown keys are left unmapped`() {
        assertNull(map(VncKeyMapper.KEYCODE_BACK))
        assertNull(map(3)) // KEYCODE_HOME
        assertNull(map(24)) // KEYCODE_VOLUME_UP
        assertNull(map(999))
    }

    @Test
    fun `key tracker reuses the pressed keysym when shift is released first`() {
        val keyboard = VncHardwareKeyboard()
        assertEquals(
            VncKeyTransition(0xffe1, true),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_SHIFT_LEFT, VncKeyMapper.META_SHIFT_ON, down = true),
        )
        assertEquals(
            VncKeyTransition('!'.code, true),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_1, VncKeyMapper.META_SHIFT_ON, down = true),
        )
        assertEquals(
            VncKeyTransition('!'.code, false),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_1, 0, down = false),
        )
        assertEquals(
            VncKeyTransition(0xffe1, false),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_SHIFT_LEFT, 0, down = false),
        )
        assertFalse(keyboard.isPressed(VncKeyMapper.KEYCODE_1))
    }

    @Test
    fun `key tracker ignores repeats and unknown keys and can release everything`() {
        val keyboard = VncHardwareKeyboard()
        assertNull(keyboard.onKeyEvent(VncKeyMapper.KEYCODE_BACK, 0, down = true))
        assertNull(keyboard.onKeyEvent(VncKeyMapper.KEYCODE_BACK, 0, down = false))
        assertEquals(
            VncKeyTransition('a'.code, true),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_A, 0, down = true),
        )
        assertNull(keyboard.onKeyEvent(VncKeyMapper.KEYCODE_A, 0, down = true))
        assertNull(keyboard.onKeyEvent(VncKeyMapper.KEYCODE_A, 0, down = true, repeatCount = 2))
        assertTrue(keyboard.isPressed(VncKeyMapper.KEYCODE_A))
        assertEquals(
            VncKeyTransition(0xffe3, true),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_CTRL_LEFT, 0, down = true),
        )
        assertEquals(listOf('a'.code, 0xffe3), keyboard.releaseAll())
        assertFalse(keyboard.isPressed(VncKeyMapper.KEYCODE_A))
        assertTrue(keyboard.releaseAll().isEmpty())
        assertEquals(
            VncKeyTransition(0xff0d, false),
            keyboard.onKeyEvent(VncKeyMapper.KEYCODE_ENTER, 0, down = false),
        )
    }

    private fun map(keyCode: Int, metaState: Int = 0): Int? =
        VncKeyMapper.keysymForAndroidKey(keyCode, metaState)

    private fun assertSymbol(keyCode: Int, plain: Char, shifted: Char) {
        assertEquals(plain.code, VncKeyMapper.keysymForAndroidKey(keyCode))
        assertEquals(shifted.code, VncKeyMapper.keysymForAndroidKey(keyCode, VncKeyMapper.META_SHIFT_ON))
    }
}
