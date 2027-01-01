package com.example.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.ui.theme.TerminalColorScheme

object AnsiParser {
    private val ansiRegex = Regex("\u001B\\[([0-9;]*)m")
    private val otherEscapeRegex = Regex("\u001B\\[[0-9;?]*[A-Za-z]")

    fun stripAnsi(input: String): String =
        input.replace(ansiRegex, "").replace(otherEscapeRegex, "")

    fun parse(input: String, scheme: TerminalColorScheme): AnnotatedString {
        // Clean non-SGR control sequences while preserving SGR color sequences
        val cleaned = input.replace(Regex("\u001B\\[[0-9;?]*[A-LN-Za-z]"), "")
        if (!cleaned.contains('\u001B')) {
            return AnnotatedString(cleaned)
        }

        return buildAnnotatedString {
            var currentFg: Color? = null
            var currentBg: Color? = null
            var bold = false
            var italic = false
            var underline = false
            var dim = false
            var inverse = false

            fun buildCurrentStyle(): SpanStyle {
                val fg = if (inverse) currentBg ?: scheme.background else currentFg ?: scheme.foreground
                val bg = if (inverse) currentFg ?: scheme.foreground else currentBg
                return SpanStyle(
                    color = if (dim) fg.copy(alpha = 0.65f) else fg,
                    background = bg ?: Color.Unspecified,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                    textDecoration = if (underline) TextDecoration.Underline else TextDecoration.None,
                )
            }

            var lastIndex = 0
            ansiRegex.findAll(cleaned).forEach { match ->
                if (match.range.first > lastIndex) {
                    val segment = cleaned.substring(lastIndex, match.range.first)
                    val start = length
                    append(segment)
                    if (currentFg != null || currentBg != null || bold || italic || underline || dim || inverse) {
                        addStyle(buildCurrentStyle(), start, length)
                    }
                }

                val codeStr = match.groupValues[1]
                val codes = if (codeStr.isEmpty()) listOf(0) else codeStr.split(";").mapNotNull { it.toIntOrNull() }
                var i = 0
                while (i < codes.size) {
                    when (val code = codes[i]) {
                        0 -> {
                            currentFg = null
                            currentBg = null
                            bold = false
                            italic = false
                            underline = false
                            dim = false
                            inverse = false
                        }
                        1 -> bold = true
                        2 -> dim = true
                        3 -> italic = true
                        4 -> underline = true
                        7 -> inverse = true
                        22 -> {
                            bold = false
                            dim = false
                        }
                        23 -> italic = false
                        24 -> underline = false
                        27 -> inverse = false
                        in 30..37 -> currentFg = scheme.ansi.getOrNull(code - 30)
                        38 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                currentFg = xterm256Color(codes[i + 2], scheme)
                                i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                currentFg = Color(
                                    codes[i + 2].coerceIn(0, 255),
                                    codes[i + 3].coerceIn(0, 255),
                                    codes[i + 4].coerceIn(0, 255),
                                )
                                i += 4
                            }
                        }
                        39 -> currentFg = null
                        in 40..47 -> currentBg = scheme.ansi.getOrNull(code - 40)
                        48 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                currentBg = xterm256Color(codes[i + 2], scheme)
                                i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                currentBg = Color(
                                    codes[i + 2].coerceIn(0, 255),
                                    codes[i + 3].coerceIn(0, 255),
                                    codes[i + 4].coerceIn(0, 255),
                                )
                                i += 4
                            }
                        }
                        49 -> currentBg = null
                        in 90..97 -> currentFg = scheme.ansi.getOrNull(8 + (code - 90))
                        in 100..107 -> currentBg = scheme.ansi.getOrNull(8 + (code - 100))
                    }
                    i++
                }
                lastIndex = match.range.last + 1
            }

            if (lastIndex < cleaned.length) {
                val tail = cleaned.substring(lastIndex)
                val start = length
                append(tail)
                if (currentFg != null || currentBg != null || bold || italic || underline || dim || inverse) {
                    addStyle(buildCurrentStyle(), start, length)
                }
            }
        }
    }

    private fun xterm256Color(index: Int, scheme: TerminalColorScheme): Color {
        if (index in 0..15) return scheme.ansi.getOrElse(index) { scheme.foreground }
        if (index in 16..231) {
            val n = index - 16
            val r = n / 36
            val g = (n % 36) / 6
            val b = n % 6
            val levels = intArrayOf(0, 95, 135, 175, 215, 255)
            return Color(levels[r], levels[g], levels[b])
        }
        if (index in 232..255) {
            val gray = 8 + (index - 232) * 10
            return Color(gray, gray, gray)
        }
        return scheme.foreground
    }
}
