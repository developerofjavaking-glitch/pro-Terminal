package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors

private data class ExtraKey(
    val label: String,
    val tag: String,
    val active: Boolean = false,
    val accentText: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun ExtraKeysBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    hapticsEnabled: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onTab: () -> Unit,
    onEscape: () -> Unit,
    onInsert: (String) -> Unit,
    onHistoryUp: () -> Unit,
    onHistoryDown: () -> Unit,
    onCursorLeft: () -> Unit,
    onCursorRight: () -> Unit,
    onCursorHome: () -> Unit,
    onCursorEnd: () -> Unit,
    onCtrlC: () -> Unit,
    onCtrlD: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    val haptics = LocalHapticFeedback.current
    var showMoreSymbols by remember { mutableStateOf(false) }

    fun press(action: () -> Unit) {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        action()
    }

    // Authentic Termux extra-keys layout
    val rowOne = listOf(
        ExtraKey("ESC", "key_esc") { press(onEscape) },
        ExtraKey("TAB", "key_tab") { press(onTab) },
        ExtraKey("CTRL", "key_ctrl", active = ctrlActive) { press(onToggleCtrl) },
        ExtraKey("ALT", "key_alt", active = altActive) { press(onToggleAlt) },
        ExtraKey("-", "key_dash") { press { onInsert("-") } },
        ExtraKey("/", "key_slash") { press { onInsert("/") } },
        ExtraKey("|", "key_pipe") { press { onInsert("|") } },
        ExtraKey("HOME", "key_home") { press(onCursorHome) },
        ExtraKey("↑", "key_up", accentText = true) { press(onHistoryUp) },
        ExtraKey("END", "key_end") { press(onCursorEnd) },
    )

    val rowTwo = listOf(
        ExtraKey("^C", "key_ctrl_c", accentText = true) { press(onCtrlC) },
        ExtraKey("^D", "key_ctrl_d") { press(onCtrlD) },
        ExtraKey("^L", "key_cls") { press(onClear) },
        ExtraKey("~", "key_tilde") { press { onInsert("~") } },
        ExtraKey("$", "key_dollar") { press { onInsert("$") } },
        ExtraKey("_", "key_underscore") { press { onInsert("_") } },
        ExtraKey("←", "key_left", accentText = true) { press(onCursorLeft) },
        ExtraKey("↓", "key_down", accentText = true) { press(onHistoryDown) },
        ExtraKey("→", "key_right", accentText = true) { press(onCursorRight) },
        ExtraKey(if (showMoreSymbols) "−" else "···", "key_more_symbols", active = showMoreSymbols) {
            press { showMoreSymbols = !showMoreSymbols }
        },
    )

    val rowMore = listOf(
        ExtraKey("{", "key_lbrace") { press { onInsert("{") } },
        ExtraKey("}", "key_rbrace") { press { onInsert("}") } },
        ExtraKey("[", "key_lbrack") { press { onInsert("[") } },
        ExtraKey("]", "key_rbrack") { press { onInsert("]") } },
        ExtraKey("\"", "key_dquote") { press { onInsert("\"") } },
        ExtraKey("'", "key_squote") { press { onInsert("'") } },
        ExtraKey("\\", "key_bslash") { press { onInsert("\\") } },
        ExtraKey(";", "key_semi") { press { onInsert(";") } },
        ExtraKey("=", "key_eq") { press { onInsert("=") } },
        ExtraKey(":", "key_colon") { press { onInsert(":") } },
        ExtraKey(">", "key_gt") { press { onInsert(">") } },
        ExtraKey("&&", "key_amp") { press { onInsert(" && ") } },
        ExtraKey("*", "key_star") { press { onInsert("*") } },
        ExtraKey("..", "key_dotdot") { press { onInsert("..") } },
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 0.5.dp, color = colors.border)
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            AnimatedVisibility(visible = showMoreSymbols) {
                ExtraKeyRow(keys = rowMore)
            }
            ExtraKeyRow(keys = rowOne)
            ExtraKeyRow(keys = rowTwo)
        }
    }
}

@Composable
private fun ExtraKeyRow(keys: List<ExtraKey>) {
    val colors = LocalTerminalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { key ->
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (key.active) colors.accent else colors.elevated)
                    .border(
                        width = if (key.active) 1.2.dp else 0.7.dp,
                        color = if (key.active) colors.accent else colors.border,
                        shape = RoundedCornerShape(6.dp),
                    )
                    .clickable(onClick = key.onClick)
                    .padding(horizontal = 10.dp)
                    .testTag(key.tag),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = key.label,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        key.active -> colors.onAccent
                        key.accentText -> colors.accent
                        else -> colors.foreground
                    },
                    maxLines = 1,
                )
            }
        }
    }
}
