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
    // SGR color/style sequences: ESC [ <params> m
    private val sgrRegex = Regex("\u001B\\[([0-9;:]*)m")

    // Non-SGR CSI sequences: explicitly EXCLUDES lowercase 'm' so colors are preserved!
    private val nonSgrCsiRegex = Regex("\u001B\\[[0-9;?]*[A-Za-ln-z@`~]")

    // OSC sequences: ESC ] ... BEL or ST (ESC \)
    private val oscRegex = Regex("\u001B\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)")

    // Charset selection & single-character VT escapes (e.g. ESC ( B, ESC =, ESC >)
    private val charsetRegex = Regex("\u001B[()*+][A-Za-z0-9]")
    private val singleEscapeRegex = Regex("\u001B[=>c78M]")

    // ASCII control chars that should not render as tofu boxes
    private val bellRegex = Regex("[\u0007\u001E]")

    fun stripAnsi(input: String): String {
        if (!input.contains('\u001B') && !input.contains('\u0007') && !input.contains('\u001E')) {
            return input
        }
        return input
            .replace(oscRegex, "")
            .replace(sgrRegex, "")
            .replace(nonSgrCsiRegex, "")
            .replace(charsetRegex, "")
            .replace(singleEscapeRegex, "")
            .replace(bellRegex, "")
    }

    fun parse(input: String, scheme: TerminalColorScheme): AnnotatedString {
        if (!input.contains('\u001B') && !input.contains('\u0007') && !input.contains('\u001E')) {
            return AnnotatedString(input)
        }

        // Clean non-SGR control sequences while preserving SGR color sequences (ESC [ ... m)
        val cleaned = input
            .replace(oscRegex, "")
            .replace(nonSgrCsiRegex, "")
            .replace(charsetRegex, "")
            .replace(singleEscapeRegex, "")
            .replace(bellRegex, "")

        if (!cleaned.contains('\u001B')) {
            return AnnotatedString(cleaned)
        }

        return buildAnnotatedString {
            var currentFg: Color? = null
            var currentBg: Color? = null
            var bold = false
            var italic = false
            var underline = false
            var strikethrough = false
            var dim = false
            var inverse = false

            fun hasStyle(): Boolean =
                currentFg != null || currentBg != null || bold || italic || underline || strikethrough || dim || inverse

            fun buildCurrentStyle(): SpanStyle {
                val fg = if (inverse) currentBg ?: scheme.background else currentFg ?: scheme.foreground
                val bg = if (inverse) currentFg ?: scheme.foreground else currentBg
                val decoration = when {
                    underline && strikethrough -> TextDecoration.Underline + TextDecoration.LineThrough
                    underline -> TextDecoration.Underline
                    strikethrough -> TextDecoration.LineThrough
                    else -> TextDecoration.None
                }
                return SpanStyle(
                    color = if (dim) fg.copy(alpha = 0.65f) else fg,
                    background = bg ?: Color.Unspecified,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                    textDecoration = decoration,
                )
            }

            var lastIndex = 0
            sgrRegex.findAll(cleaned).forEach { match ->
                if (match.range.first > lastIndex) {
                    val segment = cleaned.substring(lastIndex, match.range.first)
                    val start = length
                    append(segment)
                    if (hasStyle()) {
                        addStyle(buildCurrentStyle(), start, length)
                    }
                }

                val codeStr = match.groupValues[1]
                val normalizedCodes = codeStr.replace(':', ';')
                val codes = if (normalizedCodes.isEmpty()) {
                    listOf(0)
                } else {
                    normalizedCodes.split(";").map { it.toIntOrNull() ?: 0 }
                }

                var i = 0
                while (i < codes.size) {
                    when (val code = codes[i]) {
                        0 -> {
                            currentFg = null
                            currentBg = null
                            bold = false
                            italic = false
                            underline = false
                            strikethrough = false
                            dim = false
                            inverse = false
                        }
                        1 -> bold = true
                        2 -> dim = true
                        3 -> italic = true
                        4 -> underline = true
                        7 -> inverse = true
                        9 -> strikethrough = true
                        22 -> {
                            bold = false
                            dim = false
                        }
                        23 -> italic = false
                        24 -> underline = false
                        27 -> inverse = false
                        29 -> strikethrough = false
                        in 30..37 -> currentFg = scheme.ansi.getOrNull(code - 30)
                        38 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                currentFg = xterm256Color(codes[i + 2], scheme)
                                i += 2
                            } else if (mode == 2) {
                                // Handle both 38;2;R;G;B and ITU 38:2::R:G:B (extra empty -> 0)
                                val hasColorSpace = (i + 5 < codes.size) && codeStr.contains(':')
                                val offset = if (hasColorSpace) i + 3 else i + 2
                                if (offset + 2 < codes.size) {
                                    currentFg = Color(
                                        codes[offset].coerceIn(0, 255),
                                        codes[offset + 1].coerceIn(0, 255),
                                        codes[offset + 2].coerceIn(0, 255),
                                    )
                                    i = offset + 2
                                }
                            }
                        }
                        39 -> currentFg = null
                        in 40..47 -> currentBg = scheme.ansi.getOrNull(code - 40)
                        48 -> {
                            val mode = codes.getOrNull(i + 1)
                            if (mode == 5 && i + 2 < codes.size) {
                                currentBg = xterm256Color(codes[i + 2], scheme)
                                i += 2
                            } else if (mode == 2) {
                                val hasColorSpace = (i + 5 < codes.size) && codeStr.contains(':')
                                val offset = if (hasColorSpace) i + 3 else i + 2
                                if (offset + 2 < codes.size) {
                                    currentBg = Color(
                                        codes[offset].coerceIn(0, 255),
                                        codes[offset + 1].coerceIn(0, 255),
                                        codes[offset + 2].coerceIn(0, 255),
                                    )
                                    i = offset + 2
                                }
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
                if (hasStyle()) {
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
