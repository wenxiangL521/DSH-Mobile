package com.labteto.dshmobile.desktop

/**
 * Pure mapping from Android hardware key codes and meta state to X11/RFB keysyms.
 *
 * Key codes and META_* flags are mirrored as plain Int constants matching android.view.KeyEvent so
 * this file has no android.* dependency and can be exercised by plain JVM unit tests. The
 * constants below are the Android values (KEYCODE_A = 29 .. KEYCODE_Z = 54, KEYCODE_0 = 7 ..
 * KEYCODE_9 = 16, META_SHIFT_ON = 1, META_ALT_ON = 2, META_CTRL_ON = 0x1000, ...).
 */
object VncKeyMapper {
    // Android KeyEvent.KEYCODE_* values (only the keys the viewer forwards).
    const val KEYCODE_BACK = 4
    const val KEYCODE_0 = 7
    const val KEYCODE_1 = 8
    const val KEYCODE_9 = 16
    const val KEYCODE_DPAD_UP = 19
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_A = 29
    const val KEYCODE_Z = 54
    const val KEYCODE_COMMA = 55
    const val KEYCODE_PERIOD = 56
    const val KEYCODE_ALT_LEFT = 57
    const val KEYCODE_ALT_RIGHT = 58
    const val KEYCODE_SHIFT_LEFT = 59
    const val KEYCODE_SHIFT_RIGHT = 60
    const val KEYCODE_TAB = 61
    const val KEYCODE_SPACE = 62
    const val KEYCODE_ENTER = 66
    const val KEYCODE_DEL = 67
    const val KEYCODE_GRAVE = 68
    const val KEYCODE_MINUS = 69
    const val KEYCODE_EQUALS = 70
    const val KEYCODE_LEFT_BRACKET = 71
    const val KEYCODE_RIGHT_BRACKET = 72
    const val KEYCODE_BACKSLASH = 73
    const val KEYCODE_SEMICOLON = 74
    const val KEYCODE_APOSTROPHE = 75
    const val KEYCODE_SLASH = 76
    const val KEYCODE_AT = 77
    const val KEYCODE_PLUS = 81
    const val KEYCODE_PAGE_UP = 92
    const val KEYCODE_PAGE_DOWN = 93
    const val KEYCODE_ESCAPE = 111
    const val KEYCODE_FORWARD_DEL = 112
    const val KEYCODE_CTRL_LEFT = 113
    const val KEYCODE_CTRL_RIGHT = 114
    const val KEYCODE_CAPS_LOCK = 115
    const val KEYCODE_SCROLL_LOCK = 116
    const val KEYCODE_META_LEFT = 117
    const val KEYCODE_META_RIGHT = 118
    const val KEYCODE_MOVE_HOME = 122
    const val KEYCODE_MOVE_END = 123
    const val KEYCODE_INSERT = 124
    const val KEYCODE_F1 = 131
    const val KEYCODE_F12 = 142
    const val KEYCODE_NUM_LOCK = 143

    // Android KeyEvent.META_* flags.
    const val META_SHIFT_ON = 0x1
    const val META_ALT_ON = 0x2
    const val META_ALT_LEFT_ON = 0x10
    const val META_ALT_RIGHT_ON = 0x20
    const val META_SHIFT_LEFT_ON = 0x40
    const val META_SHIFT_RIGHT_ON = 0x80
    const val META_CTRL_ON = 0x1000
    const val META_CTRL_LEFT_ON = 0x2000
    const val META_CTRL_RIGHT_ON = 0x4000
    const val META_META_ON = 0x10000
    const val META_META_LEFT_ON = 0x20000
    const val META_META_RIGHT_ON = 0x40000

    private const val META_SHIFT_MASK =
        META_SHIFT_ON or META_SHIFT_LEFT_ON or META_SHIFT_RIGHT_ON
    private const val META_ALT_MASK =
        META_ALT_ON or META_ALT_LEFT_ON or META_ALT_RIGHT_ON
    private const val META_CTRL_MASK =
        META_CTRL_ON or META_CTRL_LEFT_ON or META_CTRL_RIGHT_ON
    private const val META_META_MASK =
        META_META_ON or META_META_LEFT_ON or META_META_RIGHT_ON

    private const val SHIFTED_DIGITS = ")!@#\$%^&*("

    fun isShiftPressed(metaState: Int): Boolean = (metaState and META_SHIFT_MASK) != 0
    fun isCtrlPressed(metaState: Int): Boolean = (metaState and META_CTRL_MASK) != 0
    fun isAltPressed(metaState: Int): Boolean = (metaState and META_ALT_MASK) != 0
    fun isMetaPressed(metaState: Int): Boolean = (metaState and META_META_MASK) != 0

    /**
     * X11/RFB keysym for a physical Android key, or null for keys the viewer leaves to the system
     * (BACK, HOME, volume keys, unknown codes). Modifier keys map to their left/right X11 keysym so
     * the server sees the real modifier state; Shift in [metaState] selects the shifted glyph for
     * letters, digits and punctuation.
     */
    fun keysymForAndroidKey(keyCode: Int, metaState: Int = 0): Int? {
        if (keyCode in KEYCODE_A..KEYCODE_Z) {
            val lower = 'a'.code + (keyCode - KEYCODE_A)
            return if (isShiftPressed(metaState)) lower - ('a'.code - 'A'.code) else lower
        }
        if (keyCode in KEYCODE_0..KEYCODE_9) {
            val index = keyCode - KEYCODE_0
            return if (isShiftPressed(metaState)) {
                SHIFTED_DIGITS[index].code
            } else {
                '0'.code + index
            }
        }
        if (keyCode in KEYCODE_F1..KEYCODE_F12) {
            return 0xffbe + (keyCode - KEYCODE_F1)
        }
        val shifted = isShiftPressed(metaState)
        return when (keyCode) {
            KEYCODE_SHIFT_LEFT -> 0xffe1
            KEYCODE_SHIFT_RIGHT -> 0xffe2
            KEYCODE_CTRL_LEFT -> 0xffe3
            KEYCODE_CTRL_RIGHT -> 0xffe4
            KEYCODE_META_LEFT -> 0xffe7
            KEYCODE_META_RIGHT -> 0xffe8
            KEYCODE_ALT_LEFT -> 0xffe9
            KEYCODE_ALT_RIGHT -> 0xffea
            KEYCODE_CAPS_LOCK -> 0xffe5
            KEYCODE_SCROLL_LOCK -> 0xff14
            KEYCODE_NUM_LOCK -> 0xff7f
            KEYCODE_SPACE -> 0x20
            KEYCODE_ENTER -> 0xff0d
            KEYCODE_DEL -> 0xff08
            KEYCODE_TAB -> 0xff09
            KEYCODE_ESCAPE -> 0xff1b
            KEYCODE_FORWARD_DEL -> 0xffff
            KEYCODE_INSERT -> 0xff63
            KEYCODE_DPAD_LEFT -> 0xff51
            KEYCODE_DPAD_UP -> 0xff52
            KEYCODE_DPAD_RIGHT -> 0xff53
            KEYCODE_DPAD_DOWN -> 0xff54
            KEYCODE_PAGE_UP -> 0xff55
            KEYCODE_PAGE_DOWN -> 0xff56
            KEYCODE_MOVE_HOME -> 0xff50
            KEYCODE_MOVE_END -> 0xff57
            KEYCODE_COMMA -> if (shifted) '<'.code else ','.code
            KEYCODE_PERIOD -> if (shifted) '>'.code else '.'.code
            KEYCODE_SLASH -> if (shifted) '?'.code else '/'.code
            KEYCODE_SEMICOLON -> if (shifted) ':'.code else ';'.code
            KEYCODE_APOSTROPHE -> if (shifted) '"'.code else '\''.code
            KEYCODE_LEFT_BRACKET -> if (shifted) '{'.code else '['.code
            KEYCODE_RIGHT_BRACKET -> if (shifted) '}'.code else ']'.code
            KEYCODE_BACKSLASH -> if (shifted) '|'.code else '\\'.code
            KEYCODE_MINUS -> if (shifted) '_'.code else '-'.code
            KEYCODE_EQUALS -> if (shifted) '+'.code else '='.code
            KEYCODE_GRAVE -> if (shifted) '~'.code else '`'.code
            KEYCODE_AT -> '@'.code
            KEYCODE_PLUS -> '+'.code
            else -> null
        }
    }
}

/** One RFB key transition to send for a hardware key event. */
data class VncKeyTransition(val keysym: Int, val down: Boolean)

/**
 * Tracks hardware keys currently down so a key release reuses the keysym that was pressed. That
 * matters for Shift: releasing Shift before the digit key would otherwise map KeyUp(1) to '1'
 * while KeyDown was '!', leaving the server with a stuck '!'. Unsupported keys and repeats are
 * ignored, and [releaseAll] lets focus loss/disposal lift every key still held.
 */
class VncHardwareKeyboard {
    private val pressed = LinkedHashMap<Int, Int>()

    fun isPressed(keyCode: Int): Boolean = pressed.containsKey(keyCode)

    fun onKeyEvent(
        keyCode: Int,
        metaState: Int,
        down: Boolean,
        repeatCount: Int = 0,
    ): VncKeyTransition? {
        if (down) {
            if (repeatCount > 0 || pressed.containsKey(keyCode)) return null
            val keysym = VncKeyMapper.keysymForAndroidKey(keyCode, metaState) ?: return null
            pressed[keyCode] = keysym
            return VncKeyTransition(keysym, true)
        }
        val keysym = pressed.remove(keyCode)
            ?: VncKeyMapper.keysymForAndroidKey(keyCode, metaState)
            ?: return null
        return VncKeyTransition(keysym, false)
    }

    fun releaseAll(): List<Int> {
        if (pressed.isEmpty()) return emptyList()
        val keysyms = pressed.values.toList()
        pressed.clear()
        return keysyms
    }
}
