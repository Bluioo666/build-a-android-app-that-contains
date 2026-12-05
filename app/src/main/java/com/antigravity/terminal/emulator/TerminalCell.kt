package com.antigravity.terminal.emulator

data class CellStyle(
    val fg: TerminalColor = TerminalColor.DefaultForeground,
    val bg: TerminalColor = TerminalColor.DefaultBackground,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val inverse: Boolean = false,
    val strikethrough: Boolean = false
) {
    companion object {
        val DEFAULT = CellStyle()
    }
}

class TerminalRow(cols: Int) {
    var codePoints: IntArray = IntArray(cols) { ' '.code }
        private set
    var styles: Array<CellStyle> = Array(cols) { CellStyle.DEFAULT }
        private set
    var wrapped: Boolean = false

    val width: Int
        get() = codePoints.size

    fun setCell(col: Int, codePoint: Int, style: CellStyle) {
        if (col in codePoints.indices) {
            codePoints[col] = codePoint
            styles[col] = style
        }
    }

    fun clearRange(fromCol: Int, toColExclusive: Int, style: CellStyle = CellStyle.DEFAULT) {
        val start = fromCol.coerceIn(0, width)
        val end = toColExclusive.coerceIn(start, width)
        for (c in start until end) {
            codePoints[c] = ' '.code
            styles[c] = style
        }
    }

    fun resize(newCols: Int) {
        if (newCols == width) return
        val newCp = IntArray(newCols) { ' '.code }
        val newStyles = Array(newCols) { CellStyle.DEFAULT }
        val copyLen = minOf(width, newCols)
        System.arraycopy(codePoints, 0, newCp, 0, copyLen)
        System.arraycopy(styles, 0, newStyles, 0, copyLen)
        codePoints = newCp
        styles = newStyles
    }

    fun copyFrom(other: TerminalRow) {
        val copyLen = minOf(width, other.width)
        clearRange(0, width)
        System.arraycopy(other.codePoints, 0, codePoints, 0, copyLen)
        System.arraycopy(other.styles, 0, styles, 0, copyLen)
        wrapped = other.wrapped
    }

    fun toPlainString(): String {
        val sb = StringBuilder(width)
        var lastNonSpace = -1
        for (i in codePoints.indices) {
            val cp = codePoints[i]
            if (cp != ' '.code && cp != 0) {
                lastNonSpace = i
            }
        }
        for (i in 0..lastNonSpace) {
            val cp = codePoints[i]
            sb.appendCodePoint(if (cp == 0) ' '.code else cp)
        }
        return sb.toString()
    }
}

data class RenderedLine(
    val codePoints: IntArray,
    val styles: Array<CellStyle>
) {
    fun toPlainString(): String {
        val sb = StringBuilder(codePoints.size)
        var lastNonSpace = -1
        for (i in codePoints.indices) {
            val cp = codePoints[i]
            if (cp != ' '.code && cp != 0) {
                lastNonSpace = i
            }
        }
        for (i in 0..lastNonSpace) {
            val cp = codePoints[i]
            sb.appendCodePoint(if (cp == 0) ' '.code else cp)
        }
        return sb.toString()
    }
}

data class TerminalSnapshot(
    val rows: Int,
    val cols: Int,
    val scrollbackCount: Int,
    val scrollOffset: Int,
    val lines: List<RenderedLine>,
    val cursorRow: Int,
    val cursorCol: Int,
    val cursorVisible: Boolean,
    val isAltScreen: Boolean,
    val title: String,
    val bracketedPaste: Boolean,
    val applicationCursorKeys: Boolean
)
