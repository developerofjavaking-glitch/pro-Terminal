package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AnsiParser
import com.example.model.CursorStyle
import com.example.model.LineKind
import com.example.model.TerminalPreferencesState
import com.example.model.TerminalSession
import com.example.ui.components.ExtraKeysBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors

@Composable
fun TerminalScreen(
    session: TerminalSession?,
    promptLabel: String,
    inputText: String,
    ctrlActive: Boolean,
    altActive: Boolean,
    completions: List<String>,
    preferences: TerminalPreferencesState,
    onInputChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onInterrupt: () -> Unit,
    onClear: () -> Unit,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onTab: () -> Unit,
    onApplyCompletion: (String) -> Unit,
    onInsert: (String) -> Unit,
    onHistoryUp: () -> Unit,
    onHistoryDown: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val fontSize = preferences.fontSizeSp.sp
    val lineHeight = (preferences.fontSizeSp * 1.42f).sp

    val lines = session?.lines ?: emptyList()
    LaunchedEffect(lines.size, session?.id) {
        if (lines.isNotEmpty()) {
            listState.scrollToItem(lines.lastIndex)
        }
    }

    val blinkTransition = rememberInfiniteTransition(label = "cursor_blink")
    val cursorAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cursor_alpha",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        if (session?.isRunning == true) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.accent,
                trackColor = colors.surface,
            )
        }

        // Scrollable terminal output viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(preferences.fontSizeSp) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            val next = (preferences.fontSizeSp * zoom).coerceIn(10f, 22f)
                            if (kotlin.math.abs(next - preferences.fontSizeSp) >= 0.4f) {
                                onFontSizeChange(next)
                            }
                        }
                    }
                }
                .clickable(
                    interactionSource = null,
                    indication = null,
                ) {
                    focusRequester.requestFocus()
                    keyboard?.show()
                },
        ) {
            val horizModifier = if (preferences.lineWrap) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.horizontalScroll(rememberScrollState())
            }

            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(horizModifier)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("terminal_output_list"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(items = lines, key = { it.id }) { line ->
                        val baseColor = when (line.kind) {
                            LineKind.COMMAND -> colors.promptUser
                            LineKind.ERROR -> colors.ansi[1]
                            LineKind.SYSTEM -> colors.mutedForeground
                            LineKind.BANNER -> colors.accent
                            LineKind.NORMAL -> colors.foreground
                        }
                        val annotated = remember(line.text, colors.id) {
                            AnsiParser.parse(line.text, colors)
                        }
                        Text(
                            text = annotated,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = fontSize,
                            lineHeight = lineHeight,
                            color = baseColor,
                            softWrap = preferences.lineWrap,
                        )
                    }
                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }

        // Tab completion bar
        AnimatedVisibility(visible = completions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                completions.forEach { item ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.elevated)
                            .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { onApplyCompletion(item) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("completion_chip_$item"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            color = colors.accent,
                        )
                    }
                }
            }
        }

        // Prompt Input Line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .border(width = 0.5.dp, color = colors.border)
                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (ctrlActive) "^" else if (altActive) "M-" else promptLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = (preferences.fontSizeSp).sp,
                fontWeight = FontWeight.Bold,
                color = if (ctrlActive || altActive) colors.ansi[3] else colors.promptUser,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (inputText.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TerminalCursorGlyph(
                            style = preferences.cursorStyle,
                            alpha = cursorAlpha,
                            color = colors.cursor,
                            heightDp = preferences.fontSizeSp * 1.15f,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (session?.isRunning == true) {
                                "Running: ${session.activeCommand.orEmpty()}"
                            } else {
                                stringResource(R.string.hint_command_input)
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = (preferences.fontSizeSp - 0.5f).sp,
                            color = colors.mutedForeground.copy(alpha = 0.7f),
                            maxLines = 1,
                        )
                    }
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = fontSize,
                        color = colors.foreground,
                    ),
                    cursorBrush = SolidColor(colors.cursor),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { onSubmit() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .focusRequester(focusRequester)
                        .testTag("terminal_command_input"),
                )
            }

            if (session?.isRunning == true) {
                IconButton(
                    onClick = onInterrupt,
                    modifier = Modifier.testTag("stop_process_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = stringResource(R.string.cd_stop_process),
                        tint = colors.ansi[1],
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onSubmit,
                    modifier = Modifier.testTag("run_command_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_run_command),
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Termux Extra Keys Bar
        if (preferences.showExtraKeys) {
            ExtraKeysBar(
                ctrlActive = ctrlActive,
                altActive = altActive,
                hapticsEnabled = preferences.hapticsEnabled,
                onToggleCtrl = onToggleCtrl,
                onToggleAlt = onToggleAlt,
                onTab = onTab,
                onEscape = {
                    if (ctrlActive) onToggleCtrl()
                    if (altActive) onToggleAlt()
                    onInputChange("")
                },
                onInsert = onInsert,
                onHistoryUp = onHistoryUp,
                onHistoryDown = onHistoryDown,
                onCtrlC = onInterrupt,
                onClear = onClear,
            )
        }
    }
}

@Composable
private fun TerminalCursorGlyph(
    style: CursorStyle,
    alpha: Float,
    color: androidx.compose.ui.graphics.Color,
    heightDp: Float,
) {
    when (style) {
        CursorStyle.BLOCK -> Box(
            modifier = Modifier
                .width(8.dp)
                .height(heightDp.dp)
                .alpha(alpha)
                .background(color),
        )
        CursorStyle.UNDERLINE -> Box(
            modifier = Modifier
                .width(9.dp)
                .height(heightDp.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .alpha(alpha)
                    .background(color),
            )
        }
        CursorStyle.BAR -> Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(heightDp.dp)
                .alpha(alpha)
                .background(color),
        )
    }
}
