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
import com.example.core.DeviceSpecs
import com.example.model.BootstrapPhase
import com.example.model.CursorStyle
import com.example.model.LineKind
import com.example.model.TerminalPreferencesState
import com.example.model.TerminalSession
import com.example.ui.components.ExtraKeysBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.TextButton

@Composable
fun TerminalScreen(
    session: TerminalSession?,
    promptLabel: String,
    inputText: String,
    ctrlActive: Boolean,
    altActive: Boolean,
    completions: List<String>,
    preferences: TerminalPreferencesState,
    bootstrapPhase: BootstrapPhase,
    onOpenBootstrap: () -> Unit,
    onRetryBootstrap: () -> Unit,
    onCancelBootstrap: () -> Unit,
    onDismissBootstrapBanner: () -> Unit,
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

    val showBootstrapBanner = bootstrapPhase is BootstrapPhase.Downloading ||
        bootstrapPhase is BootstrapPhase.Extracting ||
        bootstrapPhase is BootstrapPhase.Linking ||
        bootstrapPhase is BootstrapPhase.Configuring ||
        bootstrapPhase is BootstrapPhase.Failed

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnimatedVisibility(visible = showBootstrapBanner) {
            LiveBootstrapBanner(
                phase = bootstrapPhase,
                onOpenDetails = onOpenBootstrap,
                onRetry = onRetryBootstrap,
                onCancel = onCancelBootstrap,
                onDismiss = onDismissBootstrapBanner,
            )
        }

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

@Composable
private fun LiveBootstrapBanner(
    phase: BootstrapPhase,
    onOpenDetails: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    val isFailed = phase is BootstrapPhase.Failed
    val borderColor = if (isFailed) colors.ansi[1].copy(alpha = 0.7f) else colors.accent.copy(alpha = 0.5f)

    val title: String
    val subtitle: String
    val progress: Float?

    when (phase) {
        is BootstrapPhase.Downloading -> {
            val pct = if (phase.totalBytes > 0) {
                (phase.bytesRead.toFloat() / phase.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else null
            val pctText = pct?.let { " ${(it * 100).toInt()}%" } ?: ""
            val etaText = phase.etaSeconds?.let { " · ETA ${it}s" } ?: ""
            title = "Installing Termux ${phase.arch.zipArch}$pctText"
            subtitle = if (phase.totalBytes > 0) {
                "${DeviceSpecs.formatBytes(phase.bytesRead)} / ${DeviceSpecs.formatBytes(phase.totalBytes)} · ${DeviceSpecs.formatBytes(phase.speedBytesPerSec)}/s$etaText"
            } else {
                "${DeviceSpecs.formatBytes(phase.bytesRead)} · ${DeviceSpecs.formatBytes(phase.speedBytesPerSec)}/s"
            }
            progress = pct
        }
        is BootstrapPhase.Extracting -> {
            val frac = (phase.bytesProcessed.toFloat() / phase.totalZipBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            title = "Extracting Termux PREFIX ${(frac * 100).toInt()}%"
            subtitle = "${phase.filesExtracted} files · ${phase.currentEntry}"
            progress = frac
        }
        is BootstrapPhase.Linking -> {
            val frac = if (phase.totalSymlinks > 0) {
                (phase.symlinksCreated.toFloat() / phase.totalSymlinks.toFloat()).coerceIn(0f, 1f)
            } else 1f
            title = "Linking POSIX Symlinks ${(frac * 100).toInt()}%"
            subtitle = "${phase.symlinksCreated}/${phase.totalSymlinks} · ${phase.currentLink}"
            progress = frac
        }
        is BootstrapPhase.Configuring -> {
            title = "Finalizing Termux Environment"
            subtitle = phase.message
            progress = null
        }
        is BootstrapPhase.Failed -> {
            title = "Bootstrap install paused"
            subtitle = phase.reason
            progress = null
        }
        else -> {
            title = ""
            subtitle = ""
            progress = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .border(width = 0.8.dp, color = borderColor)
            .clickable(onClick = onOpenDetails)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)
            .testTag("live_bootstrap_banner"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isFailed) Icons.Filled.Refresh else Icons.Filled.Download,
                contentDescription = null,
                tint = if (isFailed) colors.ansi[1] else colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    color = if (isFailed) colors.ansi[1] else colors.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = colors.mutedForeground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isFailed) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("banner_retry_bootstrap"),
                ) {
                    Text(
                        text = "Retry",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = colors.accent,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("banner_dismiss_bootstrap"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("banner_cancel_bootstrap"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (!isFailed) {
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = colors.elevated,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = colors.elevated,
                )
            }
        }
    }
}

