package com.example.ui.components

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
    onCtrlC: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    val haptics = LocalHapticFeedback.current

    fun press(action: () -> Unit) {
        if (hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        action()
    }

    val rowOne = listOf(
        ExtraKey("ESC", "key_esc") { press(onEscape) },
        ExtraKey("TAB", "key_tab") { press(onTab) },
        ExtraKey("CTRL", "key_ctrl", active = ctrlActive) { press(onToggleCtrl) },
        ExtraKey("ALT", "key_alt", active = altActive) { press(onToggleAlt) },
        ExtraKey("/", "key_slash") { press { onInsert("/") } },
        ExtraKey("-", "key_dash") { press { onInsert("-") } },
        ExtraKey("|", "key_pipe") { press { onInsert("|") } },
        ExtraKey("~", "key_tilde") { press { onInsert("~") } },
        ExtraKey("↑", "key_up") { press(onHistoryUp) },
    )

    val rowTwo = listOf(
        ExtraKey("^C", "key_ctrl_c") { press(onCtrlC) },
        ExtraKey("CLS", "key_cls") { press(onClear) },
        ExtraKey("$", "key_dollar") { press { onInsert("$") } },
        ExtraKey("_", "key_underscore") { press { onInsert("_") } },
        ExtraKey(">", "key_gt") { press { onInsert(">") } },
        ExtraKey("&", "key_amp") { press { onInsert("&& ") } },
        ExtraKey("*", "key_star") { press { onInsert("*") } },
        ExtraKey("..", "key_dotdot") { press { onInsert("..") } },
        ExtraKey("↓", "key_down") { press(onHistoryDown) },
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 0.5.dp, color = colors.border)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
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
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        keys.forEach { key ->
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (key.active) colors.accent else colors.elevated,
                    )
                    .border(
                        width = 0.8.dp,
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
                    color = if (key.active) colors.onAccent else colors.foreground,
                    maxLines = 1,
                )
            }
        }
    }
}
