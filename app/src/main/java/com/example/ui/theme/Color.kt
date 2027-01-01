package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Obsidian Phosphor Brand Tokens
val ObsidianBg = Color(0xFF0A0E14)
val ObsidianSurface = Color(0xFF10161F)
val ObsidianElevated = Color(0xFF161E29)
val ObsidianBorder = Color(0xFF232E3D)
val PhosphorGreen = Color(0xFF39D353)
val PhosphorDim = Color(0xFF26A641)
val PhosphorAmber = Color(0xFFFFB86C)
val SignalCoral = Color(0xFFFF5F56)
val SignalYellow = Color(0xFFFFBD2E)
val SignalCyan = Color(0xFF56D4DD)
val TextPrimaryDark = Color(0xFFE6EDF3)
val TextSecondaryDark = Color(0xFF8B949E)

data class TerminalColorScheme(
    val id: String,
    val name: String,
    val subtitle: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val border: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val accent: Color,
    val onAccent: Color,
    val cursor: Color,
    val promptUser: Color,
    val promptPath: Color,
    val selection: Color,
    // Standard 16 ANSI colors
    val ansi: List<Color>,
)

val PhosphorClassicScheme = TerminalColorScheme(
    id = "phosphor",
    name = "Phosphor Classic",
    subtitle = "Termux emerald on deep obsidian",
    isDark = true,
    background = Color(0xFF0A0E14),
    surface = Color(0xFF10161F),
    elevated = Color(0xFF161E29),
    border = Color(0xFF232E3D),
    foreground = Color(0xFFE6EDF3),
    mutedForeground = Color(0xFF8B949E),
    accent = Color(0xFF39D353),
    onAccent = Color(0xFF04210A),
    cursor = Color(0xFF39D353),
    promptUser = Color(0xFF39D353),
    promptPath = Color(0xFF58A6FF),
    selection = Color(0xFF1E3A29),
    ansi = listOf(
        Color(0xFF484F58), // 0 black
        Color(0xFFFF7B72), // 1 red
        Color(0xFF3FB950), // 2 green
        Color(0xFFD29922), // 3 yellow
        Color(0xFF58A6FF), // 4 blue
        Color(0xFFBC8CFF), // 5 magenta
        Color(0xFF39C5CF), // 6 cyan
        Color(0xFFB1BAC4), // 7 white
        Color(0xFF6E7681), // 8 bright black
        Color(0xFFFFA198), // 9 bright red
        Color(0xFF56D364), // 10 bright green
        Color(0xFFE3B341), // 11 bright yellow
        Color(0xFF79C0FF), // 12 bright blue
        Color(0xFFD2A8FF), // 13 bright magenta
        Color(0xFF56D4DD), // 14 bright cyan
        Color(0xFFF0F6FC), // 15 bright white
    ),
)

val DraculaScheme = TerminalColorScheme(
    id = "dracula",
    name = "Dracula",
    subtitle = "Electric violet and cyan night palette",
    isDark = true,
    background = Color(0xFF1E1F29),
    surface = Color(0xFF242633),
    elevated = Color(0xFF2D3042),
    border = Color(0xFF3E4157),
    foreground = Color(0xFFF8F8F2),
    mutedForeground = Color(0xFF9EA4C4),
    accent = Color(0xFFBD93F9),
    onAccent = Color(0xFF1B102E),
    cursor = Color(0xFFFF79C6),
    promptUser = Color(0xFF50FA7B),
    promptPath = Color(0xFF8BE9FD),
    selection = Color(0xFF44475A),
    ansi = listOf(
        Color(0xFF21222C),
        Color(0xFFFF5555),
        Color(0xFF50FA7B),
        Color(0xFFF1FA8C),
        Color(0xFFBD93F9),
        Color(0xFFFF79C6),
        Color(0xFF8BE9FD),
        Color(0xFFF8F8F2),
        Color(0xFF6272A4),
        Color(0xFFFF6E6E),
        Color(0xFF69FF94),
        Color(0xFFFFFFA5),
        Color(0xFFD6ACFF),
        Color(0xFFFF92DF),
        Color(0xFFA4FFFF),
        Color(0xFFFFFFFF),
    ),
)

val MonokaiProScheme = TerminalColorScheme(
    id = "monokai",
    name = "Monokai Pro",
    subtitle = "Warm charcoal with amber syntax highlights",
    isDark = true,
    background = Color(0xFF222023),
    surface = Color(0xFF2B282C),
    elevated = Color(0xFF353136),
    border = Color(0xFF49434B),
    foreground = Color(0xFFFCFCFA),
    mutedForeground = Color(0xFF9E989F),
    accent = Color(0xFFFFD866),
    onAccent = Color(0xFF2A2000),
    cursor = Color(0xFFFFD866),
    promptUser = Color(0xFFA9DC76),
    promptPath = Color(0xFF78DCE8),
    selection = Color(0xFF4A434C),
    ansi = listOf(
        Color(0xFF403E41),
        Color(0xFFFF6188),
        Color(0xFFA9DC76),
        Color(0xFFFFD866),
        Color(0xFFFC9867),
        Color(0xFFAB9DF2),
        Color(0xFF78DCE8),
        Color(0xFFFCFCFA),
        Color(0xFF727072),
        Color(0xFFFF6188),
        Color(0xFFA9DC76),
        Color(0xFFFFD866),
        Color(0xFFFC9867),
        Color(0xFFAB9DF2),
        Color(0xFF78DCE8),
        Color(0xFFFFFFFF),
    ),
)

val AmberCrtScheme = TerminalColorScheme(
    id = "amber_crt",
    name = "Amber CRT",
    subtitle = "Vintage VT100 phosphor terminal glow",
    isDark = true,
    background = Color(0xFF100B04),
    surface = Color(0xFF191106),
    elevated = Color(0xFF241909),
    border = Color(0xFF3D2A0F),
    foreground = Color(0xFFFFC14D),
    mutedForeground = Color(0xFFA3762C),
    accent = Color(0xFFFFB000),
    onAccent = Color(0xFF211400),
    cursor = Color(0xFFFFB000),
    promptUser = Color(0xFFFFD36B),
    promptPath = Color(0xFFFF9800),
    selection = Color(0xFF3B2809),
    ansi = listOf(
        Color(0xFF2B1D08),
        Color(0xFFFF6A3D),
        Color(0xFFFFB000),
        Color(0xFFFFD54F),
        Color(0xFFFF9100),
        Color(0xFFE67E22),
        Color(0xFFFFCC80),
        Color(0xFFFFE0A3),
        Color(0xFF7A561F),
        Color(0xFFFF8A65),
        Color(0xFFFFCA28),
        Color(0xFFFFE082),
        Color(0xFFFFAB40),
        Color(0xFFF39C12),
        Color(0xFFFFE5B4),
        Color(0xFFFFF3D6),
    ),
)

val NordArcticScheme = TerminalColorScheme(
    id = "nord",
    name = "Nord Arctic",
    subtitle = "Calm frost blues on polar slate",
    isDark = true,
    background = Color(0xFF242933),
    surface = Color(0xFF2E3440),
    elevated = Color(0xFF3B4252),
    border = Color(0xFF4C566A),
    foreground = Color(0xFFECEFF4),
    mutedForeground = Color(0xFF9AA5B8),
    accent = Color(0xFF88C0D0),
    onAccent = Color(0xFF13272E),
    cursor = Color(0xFF88C0D0),
    promptUser = Color(0xFFA3BE8C),
    promptPath = Color(0xFF81A1C1),
    selection = Color(0xFF434C5E),
    ansi = listOf(
        Color(0xFF3B4252),
        Color(0xFFBF616A),
        Color(0xFFA3BE8C),
        Color(0xFFEBCB8B),
        Color(0xFF81A1C1),
        Color(0xFFB48EAD),
        Color(0xFF88C0D0),
        Color(0xFFE5E9F0),
        Color(0xFF4C566A),
        Color(0xFFBF616A),
        Color(0xFFA3BE8C),
        Color(0xFFEBCB8B),
        Color(0xFF81A1C1),
        Color(0xFFB48EAD),
        Color(0xFF8FBCBB),
        Color(0xFFECEFF4),
    ),
)

val SolarizedLightScheme = TerminalColorScheme(
    id = "solarized_light",
    name = "Solarized Light",
    subtitle = "Crisp parchment contrast for daylight use",
    isDark = false,
    background = Color(0xFFFDF6E3),
    surface = Color(0xFFF5EED6),
    elevated = Color(0xFFEEE8D5),
    border = Color(0xFFD5CCB4),
    foreground = Color(0xFF334146),
    mutedForeground = Color(0xFF6B7B80),
    accent = Color(0xFF268BD2),
    onAccent = Color(0xFFFFFFFF),
    cursor = Color(0xFF268BD2),
    promptUser = Color(0xFF5D7A00),
    promptPath = Color(0xFF268BD2),
    selection = Color(0xFFE0DAC6),
    ansi = listOf(
        Color(0xFF073642),
        Color(0xFFDC322F),
        Color(0xFF5D7A00),
        Color(0xFFB58900),
        Color(0xFF268BD2),
        Color(0xFFD33682),
        Color(0xFF2AA198),
        Color(0xFF586E75),
        Color(0xFF657B83),
        Color(0xFFCB4B16),
        Color(0xFF6D8C00),
        Color(0xFF9C7600),
        Color(0xFF2075C7),
        Color(0xFF6C71C4),
        Color(0xFF1F877F),
        Color(0xFF002B36),
    ),
)

val AllTerminalSchemes = listOf(
    PhosphorClassicScheme,
    DraculaScheme,
    MonokaiProScheme,
    AmberCrtScheme,
    NordArcticScheme,
    SolarizedLightScheme,
)

fun findTerminalScheme(id: String): TerminalColorScheme =
    AllTerminalSchemes.find { it.id == id } ?: PhosphorClassicScheme
