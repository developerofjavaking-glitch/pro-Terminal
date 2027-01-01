package com.example.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.ui.theme.TerminalColorScheme

/**
 * Immutable ANSI SGR graphics state carried across lines when rendering multi-line terminal output.
 */
data class AnsiState(
    val fg: Color? = null,
    val bg: Color? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val dim: Boolean = false,
    val inverse: Boolean = false,
) {
    fun hasStyle(): Boolean =
        fg != null || bg != null || bold || italic || underline || strikethrough || dim || inverse

    companion object {
        val DEFAULT = AnsiState()
    }
}

object AnsiParser {
    // SGR color/style sequences: ESC [ <params> m
    private val sgrRegex = Regex("\u001B\\[([0-9;:]*)m")

    // ECMA-48 non-SGR CSI sequences: covers parameter bytes (0x30..0x3F: 0-9:;<=>?)
    // and intermediate bytes (0x20..0x2F: space, !, ", #, ..., /).
    // Explicitly EXCLUDES lowercase 'm' in the final byte so SGR colors are preserved!
    private val nonSgrCsiRegex = Regex("\u001B\\[[0-?]*[ -/]*[A-Za-ln-z@`~]")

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

    /**
     * Parses a single line starting from [AnsiState.DEFAULT].
     * For cross-line ANSI style persistence, use [parseWithState] or [parseLines].
     */
    fun parse(input: String, scheme: TerminalColorScheme): AnnotatedString =
        parseWithState(input, scheme, AnsiState.DEFAULT).first

    /**
     * Parses [inputs] sequentially while carrying active ANSI SGR styles across line boundaries.
     */
    fun parseLines(inputs: List<String>, scheme: TerminalColorScheme): List<AnnotatedString> {
        var state = AnsiState.DEFAULT
        return ArrayList<AnnotatedString>(inputs.size).apply {
            for (line in inputs) {
                val (annotated, nextState) = parseWithState(line, scheme, state)
                add(annotated)
                state = nextState
            }
        }
    }

    /**
     * Parses [input] starting with [initialState] and returns the styled [AnnotatedString]
     * paired with the resulting [AnsiState] to pass to the next line.
     */
    fun parseWithState(
        input: String,
        scheme: TerminalColorScheme,
        initialState: AnsiState = AnsiState.DEFAULT,
    ): Pair<AnnotatedString, AnsiState> {
        if (!input.contains('\u001B') && !input.contains('\u0007') && !input.contains('\u001E')) {
            if (!initialState.hasStyle()) {
                return AnnotatedString(input) to initialState
            }
            val styled = buildAnnotatedString {
                append(input)
                if (input.isNotEmpty()) {
                    addStyle(toSpanStyle(initialState, scheme), 0, input.length)
                }
            }
            return styled to initialState
        }

        // Clean non-SGR control sequences while preserving SGR color sequences (ESC [ ... m)
        val cleaned = input
            .replace(oscRegex, "")
            .replace(nonSgrCsiRegex, "")
            .replace(charsetRegex, "")
            .replace(singleEscapeRegex, "")
            .replace(bellRegex, "")

        if (!cleaned.contains('\u001B')) {
            if (!initialState.hasStyle()) {
                return AnnotatedString(cleaned) to initialState
            }
            val styled = buildAnnotatedString {
                append(cleaned)
                if (cleaned.isNotEmpty()) {
                    addStyle(toSpanStyle(initialState, scheme), 0, cleaned.length)
                }
            }
            return styled to initialState
        }

        var currentFg: Color? = initialState.fg
        var currentBg: Color? = initialState.bg
        var bold = initialState.bold
        var italic = initialState.italic
        var underline = initialState.underline
        var strikethrough = initialState.strikethrough
        var dim = initialState.dim
        var inverse = initialState.inverse

        fun currentState(): AnsiState = AnsiState(
            fg = currentFg,
            bg = currentBg,
            bold = bold,
            italic = italic,
            underline = underline,
            strikethrough = strikethrough,
            dim = dim,
            inverse = inverse,
        )

        val annotated = buildAnnotatedString {
            var lastIndex = 0
            sgrRegex.findAll(cleaned).forEach { match ->
                if (match.range.first > lastIndex) {
                    val segment = cleaned.substring(lastIndex, match.range.first)
                    val start = length
                    append(segment)
                    val state = currentState()
                    if (state.hasStyle()) {
                        addStyle(toSpanStyle(state, scheme), start, length)
                    }
                }

                val codeStr = match.groupValues[1]
                val rawTokens = if (codeStr.isEmpty()) listOf("0") else codeStr.split(";")

                fun applyColonExtendedColor(parts: List<String>, isForeground: Boolean): Boolean {
                    val mode = parts.getOrNull(1)?.toIntOrNull() ?: return false
                    val color = when {
                        mode == 5 && parts.size >= 3 -> {
                            val idx = parts[2].toIntOrNull() ?: return false
                            xterm256Color(idx, scheme)
                        }
                        mode == 2 && parts.size >= 6 -> {
                            // ISO-8613-6 form: 38:2:<colorspace>:R:G:B (colorspace may be empty)
                            val r = parts[3].toIntOrNull() ?: 0
                            val g = parts[4].toIntOrNull() ?: 0
                            val b = parts[5].toIntOrNull() ?: 0
                            Color(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                        }
                        mode == 2 && parts.size == 5 -> {
                            // Legacy colon form without colorspace ID: 38:2:R:G:B
                            val r = parts[2].toIntOrNull() ?: 0
                            val g = parts[3].toIntOrNull() ?: 0
                            val b = parts[4].toIntOrNull() ?: 0
                            Color(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                        }
                        else -> null
                    } ?: return false
                    if (isForeground) currentFg = color else currentBg = color
                    return true
                }

                fun applyExtendedFromTokens(index: Int, isForeground: Boolean): Int {
                    val next = rawTokens.getOrNull(index + 1) ?: return index
                    // Mixed ';' and ':' form, e.g. `38;5:200`, `38;2:255:0:0`, `38;2::255:0:0`
                    if (next.contains(':')) {
                        val combinedParts = listOf(if (isForeground) "38" else "48") + next.split(":")
                        applyColonExtendedColor(combinedParts, isForeground)
                        return index + 1
                    }
                    val mode = next.toIntOrNull() ?: return index
                    if (mode == 5 && index + 2 < rawTokens.size) {
                        val color = xterm256Color(rawTokens[index + 2].toIntOrNull() ?: 0, scheme)
                        if (isForeground) currentFg = color else currentBg = color
                        return index + 2
                    }
                    if (mode == 2) {
                        val slot2 = rawTokens.getOrNull(index + 2)
                        if (slot2 != null && slot2.isEmpty() && index + 5 < rawTokens.size) {
                            // Semicolon form with empty colorspace ID: 38;2;;R;G;B
                            val color = Color(
                                (rawTokens[index + 3].toIntOrNull() ?: 0).coerceIn(0, 255),
                                (rawTokens[index + 4].toIntOrNull() ?: 0).coerceIn(0, 255),
                                (rawTokens[index + 5].toIntOrNull() ?: 0).coerceIn(0, 255),
                            )
                            if (isForeground) currentFg = color else currentBg = color
                            return index + 5
                        }
                        if (index + 4 < rawTokens.size) {
                            // Standard xterm semicolon form: 38;2;R;G;B
                            val color = Color(
                                (rawTokens[index + 2].toIntOrNull() ?: 0).coerceIn(0, 255),
                                (rawTokens[index + 3].toIntOrNull() ?: 0).coerceIn(0, 255),
                                (rawTokens[index + 4].toIntOrNull() ?: 0).coerceIn(0, 255),
                            )
                            if (isForeground) currentFg = color else currentBg = color
                            return index + 4
                        }
                    }
                    return index
                }

                var i = 0
                while (i < rawTokens.size) {
                    val token = rawTokens[i]
                    if (token.contains(':')) {
                        val parts = token.split(":")
                        when (parts.firstOrNull()?.toIntOrNull()) {
                            38 -> applyColonExtendedColor(parts, isForeground = true)
                            48 -> applyColonExtendedColor(parts, isForeground = false)
                        }
                        i++
                        continue
                    }

                    when (val code = token.toIntOrNull() ?: 0) {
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
                        38 -> i = applyExtendedFromTokens(i, isForeground = true)
                        39 -> currentFg = null
                        in 40..47 -> currentBg = scheme.ansi.getOrNull(code - 40)
                        48 -> i = applyExtendedFromTokens(i, isForeground = false)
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
                val state = currentState()
                if (state.hasStyle()) {
                    addStyle(toSpanStyle(state, scheme), start, length)
                }
            }
        }

        return annotated to currentState()
    }

    private fun toSpanStyle(state: AnsiState, scheme: TerminalColorScheme): SpanStyle {
        val fg = if (state.inverse) state.bg ?: scheme.background else state.fg ?: scheme.foreground
        val bg = if (state.inverse) state.fg ?: scheme.foreground else state.bg
        val decoration = when {
            state.underline && state.strikethrough -> TextDecoration.Underline + TextDecoration.LineThrough
            state.underline -> TextDecoration.Underline
            state.strikethrough -> TextDecoration.LineThrough
            else -> TextDecoration.None
        }
        return SpanStyle(
            color = if (state.dim) fg.copy(alpha = 0.65f) else fg,
            background = bg ?: Color.Unspecified,
            fontWeight = if (state.bold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (state.italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = decoration,
        )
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
