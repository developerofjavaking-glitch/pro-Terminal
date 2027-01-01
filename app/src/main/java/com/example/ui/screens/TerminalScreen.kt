package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AnsiParser
import com.example.core.DeviceSpecs
import com.example.model.BootstrapInstallInfo
import com.example.model.BootstrapPhase
import com.example.model.CursorStyle
import com.example.model.LineKind
import com.example.model.TerminalPreferencesState
import com.example.model.TerminalSession
import com.example.ui.components.ExtraKeysBar
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun TerminalScreen(
    session: TerminalSession?,
    installInfo: BootstrapInstallInfo?,
    promptLabel: String,
    inputField: TextFieldValue,
    ctrlActive: Boolean,
    altActive: Boolean,
    completions: List<String>,
    preferences: TerminalPreferencesState,
    bootstrapPhase: BootstrapPhase,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenBootstrap: () -> Unit,
    onRetryBootstrap: () -> Unit,
    onCancelBootstrap: () -> Unit,
    onDismissBootstrapBanner: () -> Unit,
    onOpenFiles: () -> Unit,
    onInputFieldChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    onInterrupt: () -> Unit,
    onCtrlD: () -> Unit,
    onClear: () -> Unit,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onTab: () -> Unit,
    onApplyCompletion: (String) -> Unit,
    onInsert: (String) -> Unit,
    onHistoryUp: () -> Unit,
    onHistoryDown: () -> Unit,
    onCursorLeft: () -> Unit,
    onCursorRight: () -> Unit,
    onCursorHome: () -> Unit,
    onCursorEnd: () -> Unit,
    onEscape: () -> Unit,
    onTerminalSizeChanged: (rows: Int, cols: Int) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val fontSize = preferences.fontSizeSp.sp
    val lineHeight = (preferences.fontSizeSp * 1.42f).sp

    val lines = session?.lines ?: emptyList()
    val cleanQuery = searchQuery.trim()
    val matchCount = remember(lines, cleanQuery) {
        if (cleanQuery.isEmpty()) 0
        else lines.count { AnsiParser.stripAnsi(it.text).contains(cleanQuery, ignoreCase = true) }
    }

    // Smart auto-scroll: follow output only if already near the bottom, on new session, or when typing
    LaunchedEffect(lines.size, lines.lastOrNull()?.text, session?.id) {
        if (!searchVisible) {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: total
            val nearBottom = total <= 6 || lastVisible >= total - 4
            if (nearBottom) {
                listState.scrollToItem(lines.size)
            }
        }
    }
    LaunchedEffect(inputField.text) {
        if (!searchVisible && inputField.text.isNotEmpty()) {
            listState.scrollToItem(lines.size)
        }
    }

    // Request keyboard focus on initial open, just like Termux
    LaunchedEffect(session?.id) {
        delay(120)
        runCatching { focusRequester.requestFocus() }
    }

    val showScrollToBottom by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 6 && lastVisible < total - 2
        }
    }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(session?.isRunning, session?.startedAtEpochMs) {
        if (session?.isRunning == true && session.startedAtEpochMs > 0L) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - session.startedAtEpochMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val blinkTransition = rememberInfiniteTransition(label = "cursor_blink")
    val cursorAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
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
        // Optional Compact Telemetry Status Strip
        AnimatedVisibility(visible = preferences.showStatusStrip) {
            TerminalStatusStrip(
                shellLabel = when {
                    installInfo?.nativeExecSupported == true -> "bash (${installInfo.arch})"
                    installInfo != null -> "sh + PREFIX"
                    else -> "/system/bin/sh"
                },
                lineCount = lines.size,
                fontSizeSp = preferences.fontSizeSp.roundToInt(),
                isRunning = session?.isRunning == true,
                elapsedSeconds = elapsedSeconds,
                ctrlActive = ctrlActive,
                altActive = altActive,
                onTapFiles = onOpenFiles,
                onTapBootstrap = onOpenBootstrap,
                onTapStop = onInterrupt,
                onTapKeyboard = {
                    focusRequester.requestFocus()
                    keyboard?.show()
                },
            )
        }

        // Animated Search Bar
        AnimatedVisibility(visible = searchVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.elevated)
                    .border(width = 0.5.dp, color = colors.border)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.hint_search_terminal),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = colors.mutedForeground,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = colors.foreground,
                        ),
                        cursorBrush = SolidColor(colors.cursor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .testTag("terminal_search_input"),
                    )
                }
                if (cleanQuery.isNotEmpty()) {
                    Text(
                        text = "$matchCount",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (matchCount > 0) colors.accent else colors.ansi[1],
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surface)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                IconButton(onClick = onCloseSearch, modifier = Modifier.testTag("close_search_button")) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = colors.mutedForeground,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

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

        // Full-screen Termux interactive viewport (tap anywhere to focus inline prompt & open keyboard)
        BoxWithConstraints(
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
            val charWidthDp = (preferences.fontSizeSp * 0.60f).coerceAtLeast(5.5f)
            val lineHeightDp = (preferences.fontSizeSp * 1.42f).coerceAtLeast(12f)
            val computedCols = ((maxWidth.value - 20f) / charWidthDp).toInt().coerceIn(24, 300)
            val computedRows = ((maxHeight.value - 16f) / lineHeightDp).toInt().coerceIn(10, 200)
            LaunchedEffect(computedRows, computedCols) {
                onTerminalSizeChanged(computedRows, computedCols)
            }
            // Zero-chrome hidden input engine driving the live Termux inline prompt & stdin stream
            BasicTextField(
                value = inputField,
                onValueChange = onInputFieldChange,
                textStyle = TextStyle(
                    fontSize = 1.sp,
                    color = Color.Transparent,
                ),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onSubmit() },
                ),
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .focusRequester(focusRequester)
                    .testTag("terminal_command_input"),
            )

            val horizModifier = if (preferences.lineWrap) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.horizontalScroll(rememberScrollState())
            }

            val parsedLines = remember(lines, colors.id) {
                var state = com.example.core.AnsiState.DEFAULT
                lines.map { line ->
                    if (line.kind == LineKind.COMMAND || line.kind == LineKind.SYSTEM || line.kind == LineKind.BANNER) {
                        state = com.example.core.AnsiState.DEFAULT
                        AnsiParser.parse(line.text, colors)
                    } else {
                        val (annotated, nextState) = AnsiParser.parseWithState(line.text, colors, state)
                        state = nextState
                        annotated
                    }
                }
            }

            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(horizModifier)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("terminal_output_list"),
                    verticalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    items(count = lines.size, key = { idx -> lines[idx].id }) { idx ->
                        val line = lines[idx]
                        val baseColor = when (line.kind) {
                            LineKind.COMMAND -> colors.promptUser
                            LineKind.ERROR -> colors.ansi[1]
                            LineKind.SYSTEM -> colors.mutedForeground
                            LineKind.BANNER -> colors.accent
                            LineKind.NORMAL -> colors.foreground
                        }
                        val annotated = parsedLines[idx]
                        val isMatch = cleanQuery.isNotEmpty() &&
                            AnsiParser.stripAnsi(line.text).contains(cleanQuery, ignoreCase = true)
                        val rowModifier = if (preferences.lineWrap) {
                            Modifier.fillMaxWidth()
                        } else {
                            Modifier
                        }
                        Box(
                            modifier = rowModifier
                                .background(
                                    if (isMatch) colors.accent.copy(alpha = 0.16f) else Color.Transparent,
                                    RoundedCornerShape(4.dp),
                                )
                                .padding(horizontal = if (isMatch) 4.dp else 0.dp),
                        ) {
                            Text(
                                text = annotated,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = baseColor,
                                softWrap = preferences.lineWrap,
                            )
                        }
                    }

                    // Authentic Termux inline prompt line right inside the scrollback buffer
                    item(key = "live_termux_prompt") {
                        InlineTermuxPromptLine(
                            promptLabel = promptLabel,
                            inputField = inputField,
                            isRunning = session?.isRunning == true,
                            ctrlActive = ctrlActive,
                            altActive = altActive,
                            cursorStyle = preferences.cursorStyle,
                            cursorAlpha = cursorAlpha,
                            fontSizeSp = preferences.fontSizeSp,
                            softWrap = preferences.lineWrap,
                            onTap = {
                                focusRequester.requestFocus()
                                keyboard?.show()
                            },
                        )
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }
            }

            // Floating Scroll-to-Bottom Pill
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch { listState.animateScrollToItem(lines.size) }
                    },
                    containerColor = colors.elevated,
                    contentColor = colors.accent,
                    shape = CircleShape,
                    modifier = Modifier
                        .border(1.dp, colors.accent.copy(alpha = 0.5f), CircleShape)
                        .testTag("scroll_bottom_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_scroll_bottom),
                    )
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

        // Authentic Termux Extra Keys Bar sitting cleanly at the bottom above the keyboard
        if (preferences.showExtraKeys) {
            ExtraKeysBar(
                ctrlActive = ctrlActive,
                altActive = altActive,
                hapticsEnabled = preferences.hapticsEnabled,
                onToggleCtrl = onToggleCtrl,
                onToggleAlt = onToggleAlt,
                onTab = onTab,
                onEscape = onEscape,
                onInsert = { text ->
                    onInsert(text)
                    focusRequester.requestFocus()
                },
                onHistoryUp = onHistoryUp,
                onHistoryDown = onHistoryDown,
                onCursorLeft = onCursorLeft,
                onCursorRight = onCursorRight,
                onCursorHome = onCursorHome,
                onCursorEnd = onCursorEnd,
                onCtrlC = onInterrupt,
                onCtrlD = onCtrlD,
                onClear = onClear,
            )
        }
    }
}

/**
 * Renders the live Termux prompt (`~ $ <beforeCursor><cursor><afterCursor>`) directly inside
 * the terminal scrollback buffer with zero chat-box chrome. When a command is executing, the
 * prompt yields to raw interactive stdin echo with the blinking cursor.
 */
@Composable
private fun InlineTermuxPromptLine(
    promptLabel: String,
    inputField: TextFieldValue,
    isRunning: Boolean,
    ctrlActive: Boolean,
    altActive: Boolean,
    cursorStyle: CursorStyle,
    cursorAlpha: Float,
    fontSizeSp: Float,
    softWrap: Boolean,
    onTap: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    val text = inputField.text
    val caret = inputField.selection.start.coerceIn(0, text.length)
    val charLen = if (caret < text.length) {
        Character.charCount(text.codePointAt(caret))
    } else 0
    val safeEnd = (caret + charLen).coerceAtMost(text.length)
    val beforeCaret = text.substring(0, caret)
    val charAtCaret = if (caret < text.length) text.substring(caret, safeEnd) else " "
    val afterCaret = if (safeEnd < text.length) text.substring(safeEnd) else ""

    val annotated = buildAnnotatedString {
        if (!isRunning) {
            val prefixColor = if (ctrlActive || altActive) colors.ansi[3] else colors.promptUser
            val prefix = when {
                ctrlActive -> "^ "
                altActive -> "M- "
                else -> "$promptLabel "
            }
            pushStyle(SpanStyle(color = prefixColor, fontWeight = FontWeight.Bold))
            append(prefix)
            pop()
        } else if (ctrlActive || altActive) {
            pushStyle(SpanStyle(color = colors.ansi[3], fontWeight = FontWeight.Bold))
            append(if (ctrlActive) "^" else "M-")
            pop()
        }

        pushStyle(SpanStyle(color = colors.foreground))
        append(beforeCaret)
        pop()

        when (cursorStyle) {
            CursorStyle.BLOCK -> {
                pushStyle(
                    SpanStyle(
                        background = colors.cursor.copy(alpha = cursorAlpha),
                        color = if (cursorAlpha > 0.5f) colors.background else colors.foreground,
                    ),
                )
                append(charAtCaret)
                pop()
            }
            CursorStyle.UNDERLINE -> {
                pushStyle(
                    SpanStyle(
                        color = colors.foreground,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        background = colors.cursor.copy(alpha = cursorAlpha * 0.25f),
                    ),
                )
                append(charAtCaret)
                pop()
            }
            CursorStyle.BAR -> {
                pushStyle(
                    SpanStyle(
                        color = colors.cursor.copy(alpha = cursorAlpha),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                append("▏")
                pop()
                pushStyle(SpanStyle(color = colors.foreground))
                if (caret < text.length) append(charAtCaret)
                pop()
            }
        }

        if (afterCaret.isNotEmpty()) {
            pushStyle(SpanStyle(color = colors.foreground))
            append(afterCaret)
            pop()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onTap)
            .padding(top = 1.dp, bottom = 2.dp)
            .testTag("inline_terminal_prompt"),
    ) {
        Text(
            text = annotated,
            fontFamily = JetBrainsMonoFamily,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp * 1.42f).sp,
            softWrap = softWrap,
        )
    }
}

@Composable
private fun TerminalStatusStrip(
    shellLabel: String,
    lineCount: Int,
    fontSizeSp: Int,
    isRunning: Boolean,
    elapsedSeconds: Long,
    ctrlActive: Boolean,
    altActive: Boolean,
    onTapFiles: () -> Unit,
    onTapBootstrap: () -> Unit,
    onTapStop: () -> Unit,
    onTapKeyboard: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background.copy(alpha = 0.96f))
            .border(width = 0.5.dp, color = colors.border.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = shellLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.accent.copy(alpha = 0.12f))
                    .clickable(onClick = onTapBootstrap)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Text(
                text = "FILES",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.ansi[6],
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.ansi[6].copy(alpha = 0.12f))
                    .clickable(onClick = onTapFiles)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("status_strip_files"),
            )
            if (ctrlActive || altActive) {
                Text(
                    text = if (ctrlActive) "CTRL" else "ALT",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.ansi[3],
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.ansi[3].copy(alpha = 0.15f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isRunning) {
                val mins = elapsedSeconds / 60
                val secs = elapsedSeconds % 60
                Text(
                    text = "● ${mins}:%02d  ^C".format(secs),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.ansi[3],
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.ansi[1].copy(alpha = 0.14f))
                        .clickable(onClick = onTapStop)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("status_stop_running"),
                )
            }
            Text(
                text = "${lineCount}L · ${fontSizeSp}sp",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = colors.mutedForeground,
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onTapKeyboard)
                    .testTag("toggle_keyboard_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Keyboard,
                    contentDescription = stringResource(R.string.cd_toggle_keyboard),
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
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
            title = "Finalizing & Patching Termux Prefix"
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
