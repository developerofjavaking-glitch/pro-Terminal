package com.example

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.LauncherIconManager
import com.example.core.StorageSetupManager
import com.example.model.AppScreen
import com.example.ui.TerminalViewModel
import com.example.ui.components.TerminalDrawerContent
import com.example.ui.components.TerminalTopBar
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BootstrapScreen
import com.example.ui.screens.FileExplorerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SnippetsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.theme.TerminalProTheme
import com.example.ui.theme.findTerminalScheme
import kotlinx.coroutines.launch
import java.io.File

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
                TerminalProApp(
                    viewModel = viewModel,
                    onExitApp = { finishAndRemoveTask() },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Re-assert persisted icon state when minimizing:
        // stays RED if sessions remain open, GREEN if user closed all sessions & exited.
        LauncherIconManager.syncFromState(this)
    }
}

@Composable
private fun TerminalProApp(
    viewModel: TerminalViewModel,
    onExitApp: () -> Unit,
) {
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val inputField by viewModel.inputField.collectAsStateWithLifecycle()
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
    val searchVisible by viewModel.searchVisible.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val explorerPath by viewModel.explorerPath.collectAsStateWithLifecycle()
    val fileEntries by viewModel.fileEntries.collectAsStateWithLifecycle()
    val explorerError by viewModel.explorerError.collectAsStateWithLifecycle()
    val explorerLoading by viewModel.explorerLoading.collectAsStateWithLifecycle()
    val openFileEntry by viewModel.openFileEntry.collectAsStateWithLifecycle()
    val openFileContent by viewModel.openFileContent.collectAsStateWithLifecycle()
    val openFileError by viewModel.openFileError.collectAsStateWithLifecycle()
    val storageStatus by viewModel.storageStatus.collectAsStateWithLifecycle()
    val activeRedIcon by viewModel.activeRedIcon.collectAsStateWithLifecycle()

    val context = LocalContext.current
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

    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        if (StorageSetupManager.hasStoragePermission(context)) {
            viewModel.completeStorageSetup()
        } else {
            viewModel.handleStoragePermissionDenied()
        }
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val ok = grants.values.all { it } || StorageSetupManager.hasStoragePermission(context)
        if (ok) {
            viewModel.completeStorageSetup()
        } else {
            viewModel.handleStoragePermissionDenied()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.storageSetupRequest.collect {
            if (StorageSetupManager.requiresAllFilesAccess()) {
                allFilesAccessLauncher.launch(StorageSetupManager.createAllFilesAccessIntent(context))
            } else {
                legacyStorageLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ),
                )
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.exitRequested.collect {
            onExitApp()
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
        if (currentScreen == AppScreen.FILES) {
            if (openFileEntry != null) {
                viewModel.closeFilePreview()
            } else if (!viewModel.navigateExplorerUp()) {
                viewModel.navigateTo(AppScreen.TERMINAL)
            }
        } else {
            viewModel.navigateTo(AppScreen.TERMINAL)
        }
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
                activeRedIcon = activeRedIcon,
                storageLinked = storageStatus.permissionGranted && storageStatus.links.isNotEmpty(),
                onNavigate = { target ->
                    viewModel.navigateTo(target)
                    scope.launch { drawerState.close() }
                },
                onSetupStorage = {
                    scope.launch { drawerState.close() }
                    viewModel.requestStorageSetup()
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
                onRenameSession = viewModel::renameSession,
                onCloseSession = { id ->
                    scope.launch { drawerState.close() }
                    viewModel.closeSession(id)
                },
                onCloseAllAndExit = {
                    scope.launch { drawerState.close() }
                    viewModel.closeAllSessionsAndExit()
                },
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
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                    },
                    label = "screen_transition",
                    modifier = Modifier.fillMaxSize(),
                ) { screen ->
                    when (screen) {
                        AppScreen.TERMINAL -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                TerminalTopBar(
                                    sessions = sessions,
                                    activeSessionId = activeSessionId,
                                    bootstrapInstalled = installInfo != null,
                                    searchActive = searchVisible,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onSelectSession = viewModel::selectSession,
                                    onNewSession = viewModel::createSession,
                                    onCloseSession = viewModel::closeSession,
                                    onToggleSearch = viewModel::toggleSearch,
                                    onOpenBootstrap = { viewModel.navigateTo(AppScreen.BOOTSTRAP) },
                                    onCopyOutput = viewModel::copyActiveOutputToClipboard,
                                    onShareOutput = { viewModel.shareActiveOutput(context) },
                                    onClearOutput = viewModel::clearActiveSession,
                                )
                                TerminalScreen(
                                    session = activeSession,
                                    installInfo = installInfo,
                                    promptLabel = viewModel.formatShortPrompt(
                                        activeSession?.workingDir ?: viewModel.bootstrapManager.homeDir.absolutePath,
                                    ),
                                    inputField = inputField,
                                    ctrlActive = ctrlActive,
                                    altActive = altActive,
                                    completions = completions,
                                    preferences = preferences,
                                    bootstrapPhase = bootstrapPhase,
                                    searchVisible = searchVisible,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onCloseSearch = viewModel::toggleSearch,
                                    onOpenBootstrap = { viewModel.navigateTo(AppScreen.BOOTSTRAP) },
                                    onRetryBootstrap = { viewModel.startBootstrapDownload(streamToTerminal = true) },
                                    onCancelBootstrap = viewModel::cancelBootstrap,
                                    onDismissBootstrapBanner = viewModel::dismissBootstrapBanner,
                                    onOpenFiles = { viewModel.navigateTo(AppScreen.FILES) },
                                    onInputFieldChange = viewModel::updateInputField,
                                    onSubmit = viewModel::submitCurrentInput,
                                    onInterrupt = viewModel::interruptActiveSession,
                                    onCtrlD = viewModel::handleCtrlD,
                                    onClear = viewModel::clearActiveSession,
                                    onToggleCtrl = viewModel::toggleCtrl,
                                    onToggleAlt = viewModel::toggleAlt,
                                    onTab = viewModel::triggerTabCompletion,
                                    onApplyCompletion = viewModel::applyCompletion,
                                    onInsert = viewModel::insertTextAtEnd,
                                    onHistoryUp = viewModel::historyPrevious,
                                    onHistoryDown = viewModel::historyNext,
                                    onCursorLeft = viewModel::moveCursorLeft,
                                    onCursorRight = viewModel::moveCursorRight,
                                    onCursorHome = viewModel::moveCursorHome,
                                    onCursorEnd = viewModel::moveCursorEnd,
                                    onEscape = viewModel::handleEscapeKey,
                                    onTerminalSizeChanged = viewModel::onTerminalSizeChanged,
                                    onFontSizeChange = viewModel::setFontSize,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        AppScreen.FILES -> {
                            FileExplorerScreen(
                                currentPath = explorerPath,
                                homePath = viewModel.bootstrapManager.homeDir.absolutePath,
                                prefixPath = viewModel.bootstrapManager.prefixDir.absolutePath,
                                storageStatus = storageStatus,
                                entries = fileEntries,
                                isLoading = explorerLoading,
                                errorMessage = explorerError,
                                openFileEntry = openFileEntry,
                                openFileContent = openFileContent,
                                openFileError = openFileError,
                                onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                                onNavigate = viewModel::loadDirectory,
                                onNavigateUp = { viewModel.navigateExplorerUp() },
                                onRefresh = { viewModel.loadDirectory(explorerPath) },
                                onSetupStorage = viewModel::requestStorageSetup,
                                onOpenFile = viewModel::openFileForPreview,
                                onUpdateOpenFileContent = viewModel::updateOpenFileContent,
                                onSaveOpenFile = viewModel::saveOpenFile,
                                onCloseFile = viewModel::closeFilePreview,
                                onCreateItem = viewModel::createFileOrFolder,
                                onDeleteItem = viewModel::deleteFileEntry,
                                onOpenInTerminal = viewModel::openFolderInTerminal,
                                modifier = Modifier.fillMaxSize(),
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
                                onRepatch = viewModel::repatchBootstrapPrefix,
                                onToggleSymlinks = viewModel::toggleSymlinksPreview,
                                onUninstall = viewModel::uninstallBootstrap,
                                onCopyLogs = viewModel::copyBootstrapLogs,
                                onClearLogs = viewModel::clearBootstrapLogs,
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
                                onCopySnippet = { cmd ->
                                    viewModel.copyTextToClipboard("Command Snippet", cmd, "Copied command")
                                },
                                onAddSnippet = viewModel::addCustomSnippet,
                                onUpdateSnippet = viewModel::updateCustomSnippet,
                                onDeleteSnippet = viewModel::deleteCustomSnippet,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        AppScreen.SETTINGS -> {
                            SettingsScreen(
                                preferences = preferences,
                                storageStatus = storageStatus,
                                activeRedIcon = activeRedIcon,
                                onBack = { viewModel.navigateTo(AppScreen.TERMINAL) },
                                onSelectTheme = viewModel::setTheme,
                                onFontSizeChange = viewModel::setFontSize,
                                onCursorStyleChange = viewModel::setCursorStyle,
                                onLineWrapChange = viewModel::setLineWrap,
                                onExtraKeysChange = viewModel::setShowExtraKeys,
                                onStatusStripChange = viewModel::setShowStatusStrip,
                                onHapticsChange = viewModel::setHaptics,
                                onKeepScreenOnChange = viewModel::setKeepScreenOn,
                                onShellModeChange = viewModel::setShellMode,
                                onSetupStorage = viewModel::requestStorageSetup,
                                onOpenStorageFolder = {
                                    val storagePath = File(viewModel.bootstrapManager.homeDir, "storage").absolutePath
                                    viewModel.loadDirectory(storagePath)
                                    viewModel.navigateTo(AppScreen.FILES)
                                },
                                onSaveMirrorUrl = viewModel::setMirrorBaseUrl,
                                onResetMirrorUrl = viewModel::resetMirrorUrl,
                                onResetAllSettings = viewModel::resetAllPreferences,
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
}
