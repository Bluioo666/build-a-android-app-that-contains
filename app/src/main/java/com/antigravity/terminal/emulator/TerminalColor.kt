package com.antigravity.terminal.emulator

sealed interface TerminalColor {
    data object DefaultForeground : TerminalColor
    data object DefaultBackground : TerminalColor
    data class PaletteIndex(val index: Int) : TerminalColor
    data class TrueColor(val argb: Int) : TerminalColor
}

/**
 * Color palette inspired by Google Antigravity's dark surfaces and muted developer accents.
 */
object AntigravityTerminalPalette {
    const val DEFAULT_BG: Int = 0xFF121317.toInt()
    const val DEFAULT_FG: Int = 0xFFFDFDFE.toInt()
    const val CURSOR_COLOR: Int = 0xFF537FC4.toInt()
    const val SELECTION_BG: Int = 0x55537FC4

    private val ansi16: IntArray = intArrayOf(
        0xFF1C1E24.toInt(), // 0: Black (Deep Slate)
        0xFFE06C75.toInt(), // 1: Red
        0xFF5BB98C.toInt(), // 2: Green
        0xFFE5B567.toInt(), // 3: Yellow / Amber
        0xFF537FC4.toInt(), // 4: Blue (Antigravity Primary)
        0xFF9D8CE0.toInt(), // 5: Magenta / Purple
        0xFF68B0D8.toInt(), // 6: Cyan
        0xFFD4D7DF.toInt(), // 7: White
        0xFF45474D.toInt(), // 8: Bright Black (Antigravity Surface)
        0xFFEA8890.toInt(), // 9: Bright Red
        0xFF79CFA5.toInt(), // 10: Bright Green
        0xFFF0C982.toInt(), // 11: Bright Yellow
        0xFF729CE0.toInt(), // 12: Bright Blue
        0xFFB5A7EB.toInt(), // 13: Bright Magenta
        0xFF86C5E6.toInt(), // 14: Bright Cyan
        0xFFFDFDFE.toInt()  // 15: Bright White (Antigravity Text Main)
    )

    private val full256: IntArray = IntArray(256) { idx ->
        when {
            idx < 16 -> ansi16[idx]
            idx < 232 -> {
                val n = idx - 16
                val r = (n / 36).let { if (it == 0) 0 else 55 + it * 40 }
                val g = ((n % 36) / 6).let { if (it == 0) 0 else 55 + it * 40 }
                val b = (n % 6).let { if (it == 0) 0 else 55 + it * 40 }
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> {
                val v = 8 + (idx - 232) * 10
                (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
    }

    fun resolve(color: TerminalColor, isForeground: Boolean): Int {
        return when (color) {
            TerminalColor.DefaultForeground -> DEFAULT_FG
            TerminalColor.DefaultBackground -> DEFAULT_BG
            is TerminalColor.PaletteIndex -> full256[color.index.coerceIn(0, 255)]
            is TerminalColor.TrueColor -> color.argb
        }
    }
}
