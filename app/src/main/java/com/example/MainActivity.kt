package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppScreen
import com.example.ui.TerminalViewModel
import com.example.ui.components.TerminalDrawerContent
import com.example.ui.components.TerminalTopBar
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BootstrapScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SnippetsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.TerminalProTheme
import com.example.ui.theme.findTerminalScheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: TerminalViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val scheme = remember(preferences.themeId) { findTerminalScheme(preferences.themeId) }

            DisposableEffect(scheme.isDark, scheme.surface) {
                val style = if (scheme.isDark) {
                    SystemBarStyle.dark(scheme.surface.toArgb())
                } else {
                    SystemBarStyle.light(scheme.surface.toArgb(), scheme.surface.toArgb())
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            DisposableEffect(preferences.keepScreenOn) {
                if (preferences.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {}
            }

            TerminalProTheme(terminalScheme = scheme) {
                TerminalProApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun TerminalProApp(viewModel: TerminalViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val ctrlActive by viewModel.ctrlActive.collectAsStateWithLifecycle()
    val altActive by viewModel.altActive.collectAsStateWithLifecycle()
    val completions by viewModel.completions.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val selectedArch by viewModel.selectedArch.collectAsStateWithLifecycle()
    val bootstrapPhase by viewModel.bootstrapPhase.collectAsStateWithLifecycle()
    val bootstrapLogs by viewModel.bootstrapLogs.collectAsStateWithLifecycle()
    val installInfo by viewModel.installInfo.collectAsStateWithLifecycle()
    val symlinksPreview by viewModel.symlinksPreview.collectAsStateWithLifecycle()
    val integrityReport by viewModel.integrityReport.collectAsStateWithLifecycle()
    val customSnippets by viewModel.customSnippets.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importLocalBootstrapZip(uri)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && currentScreen != AppScreen.TERMINAL) {
        viewModel.navigateTo(AppScreen.TERMINAL)
    }

    val activeSession = remember(sessions, activeSessionId) {
        sessions.find { it.id == activeSessionId }
    }
    val scheme = remember(preferences.themeId) { findTerminalScheme(preferences.themeId) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentScreen == AppScreen.TERMINAL,
        drawerContent = {
            TerminalDrawerContent(
                currentScreen = currentScreen,
                sessions = sessions,
                activeSessionId = activeSessionId,
                diagnostics = diagnostics,
                installInfo = installInfo,
                onNavigate = { target ->
                    viewModel.navigateTo(target)
                    scope.launch { drawerState.close() }
                },
                onSelectSession = { id ->
                    viewModel.selectSession(id)
                    viewModel.navigateTo(AppScreen.TERMINAL)
                    scope.launch { drawerState.close() }
                },
                onNewSession = {
                    viewModel.createSession()
                    viewModel.navigateTo(AppScreen.TERMINAL)
                    scope.launch { drawerState.close() }
                },
                onCloseSession = viewModel::closeSession,
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            containerColor = scheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scheme.surface)
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
            ) {
                when (currentScreen) {
                    AppScreen.TERMINAL -> {
                        TerminalTopBar(
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            bootstrapInstalled = installInfo != null,
                            onOpenDrawer = { scope.launch { drawerState.open() } },
                            onSelectSession = viewModel::selectSession,
                            onNewSession = viewModel::createSession,
                            onCloseSession = viewModel::closeSession,
                            onOpenBootstrap = { viewModel.navigateTo(AppScreen.BOOTSTRAP) },
                            onCopyOutput = viewModel::copyActiveOutputToClipboard,
                            onClearOutput = viewModel::clearActiveSession,
                        )
                        TerminalScreen(
                            session = activeSession,
                            promptLabel = viewModel.formatShortPrompt(
                                activeSession?.workingDir ?: viewModel.bootstrapManager.homeDir.absolutePath,
                            ),
                            inputText = inputText,
                            ctrlActive = ctrlActive,
                            altActive = altActive,
                            completions = completions,
                            preferences = preferences,
                            bootstrapPhase = bootstrapPhase,
                            onOpenBootstrap = { viewModel.navigateTo(AppScreen.BOOTSTRAP) },
                            onRetryBootstrap = { viewModel.startBootstrapDownload(streamToTerminal = true) },
                            onCancelBootstrap = viewModel::cancelBootstrap,
                            onDismissBootstrapBanner = viewModel::dismissBootstrapBanner,
                            onInputChange = viewModel::updateInput,
                            onSubmit = viewModel::submitCurrentInput,
                            onInterrupt = viewModel::interruptActiveSession,
                            onClear = viewModel::clearActiveSession,
                            onToggleCtrl = viewModel::toggleCtrl,
                            onToggleAlt = viewModel::toggleAlt,
                            onTab = viewModel::triggerTabCompletion,
                            onApplyCompletion = viewModel::applyCompletion,
                            onInsert = viewModel::insertTextAtEnd,
                            onHistoryUp = viewModel::historyPrevious,
                            onHistoryDown = viewModel::historyNext,
                            onFontSizeChange = viewModel::setFontSize,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    AppScreen.BOOTSTRAP -> {
                        BootstrapScreen(
                            diagnostics = diagnostics,
                            selectedArch = selectedArch,
                            phase = bootstrapPhase,
                            installInfo = installInfo,
                            mirrorBaseUrl = preferences.bootstrapMirrorBaseUrl,
                            logs = bootstrapLogs,
                            integrityReport = integrityReport,
                            symlinksPreview = symlinksPreview,
                            onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                            onSelectArch = viewModel::selectBootstrapArch,
                            onInstallOfficial = { viewModel.startBootstrapDownload(streamToTerminal = true) },
                            onImportLocalZip = {
                                zipPickerLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                            },
                            onCancel = viewModel::cancelBootstrap,
                            onVerify = viewModel::verifyBootstrap,
                            onToggleSymlinks = viewModel::toggleSymlinksPreview,
                            onUninstall = viewModel::uninstallBootstrap,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.SNIPPETS -> {
                        SnippetsScreen(
                            customSnippets = customSnippets,
                            onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                            onRunSnippet = { cmd -> viewModel.runCommand(cmd, navigateToTerminal = true) },
                            onInsertSnippet = { cmd ->
                                viewModel.updateInput(cmd)
                                viewModel.navigateTo(AppScreen.TERMINAL)
                            },
                            onAddSnippet = viewModel::addCustomSnippet,
                            onDeleteSnippet = viewModel::deleteCustomSnippet,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            preferences = preferences,
                            onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                            onSelectTheme = viewModel::setTheme,
                            onFontSizeChange = viewModel::setFontSize,
                            onCursorStyleChange = viewModel::setCursorStyle,
                            onLineWrapChange = viewModel::setLineWrap,
                            onExtraKeysChange = viewModel::setShowExtraKeys,
                            onHapticsChange = viewModel::setHaptics,
                            onKeepScreenOnChange = viewModel::setKeepScreenOn,
                            onShellModeChange = viewModel::setShellMode,
                            onSaveMirrorUrl = viewModel::setMirrorBaseUrl,
                            onResetMirrorUrl = viewModel::resetMirrorUrl,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    AppScreen.ABOUT -> {
                        AboutScreen(
                            diagnostics = diagnostics,
                            installInfo = installInfo,
                            onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}
