package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

val LocalTerminalColors = staticCompositionLocalOf { PhosphorClassicScheme }

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun TerminalProTheme(
    terminalScheme: TerminalColorScheme = PhosphorClassicScheme,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (terminalScheme.isDark) {
        darkColorScheme(
            primary = terminalScheme.accent,
            onPrimary = terminalScheme.onAccent,
            secondary = terminalScheme.ansi.getOrElse(6) { SignalCyan },
            onSecondary = terminalScheme.background,
            tertiary = terminalScheme.ansi.getOrElse(3) { PhosphorAmber },
            background = terminalScheme.background,
            onBackground = terminalScheme.foreground,
            surface = terminalScheme.surface,
            onSurface = terminalScheme.foreground,
            surfaceVariant = terminalScheme.elevated,
            onSurfaceVariant = terminalScheme.mutedForeground,
            outline = terminalScheme.border,
            outlineVariant = terminalScheme.border.copy(alpha = 0.6f),
            error = terminalScheme.ansi.getOrElse(1) { SignalCoral },
            onError = terminalScheme.background,
        )
    } else {
        lightColorScheme(
            primary = terminalScheme.accent,
            onPrimary = terminalScheme.onAccent,
            secondary = terminalScheme.ansi.getOrElse(6) { SignalCyan },
            onSecondary = terminalScheme.background,
            tertiary = terminalScheme.ansi.getOrElse(3) { PhosphorAmber },
            background = terminalScheme.background,
            onBackground = terminalScheme.foreground,
            surface = terminalScheme.surface,
            onSurface = terminalScheme.foreground,
            surfaceVariant = terminalScheme.elevated,
            onSurfaceVariant = terminalScheme.mutedForeground,
            outline = terminalScheme.border,
            outlineVariant = terminalScheme.border.copy(alpha = 0.6f),
            error = terminalScheme.ansi.getOrElse(1) { SignalCoral },
            onError = terminalScheme.background,
        )
    }

    CompositionLocalProvider(LocalTerminalColors provides terminalScheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
