package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.core.AnsiParser
import com.example.core.BuiltinResult
import com.example.core.DeviceSpecs
import com.example.core.ShellCommandCallbacks
import com.example.core.TerminalEngine
import com.example.core.TermuxBootstrapManager
import com.example.data.TerminalPreferencesRepository
import com.example.model.AppScreen
import com.example.model.BootstrapInstallInfo
import com.example.model.BootstrapPhase
import com.example.model.CursorStyle
import com.example.model.DeviceDiagnostics
import com.example.model.LineKind
import com.example.model.ShellMode
import com.example.model.SnippetItem
import com.example.model.TerminalLine
import com.example.model.TerminalPreferencesState
import com.example.model.TerminalSession
import com.example.model.TermuxArch
import android.content.Intent
import com.example.core.FileBrowserHelper
import com.example.core.LauncherIconManager
import com.example.core.StorageSetupManager
import com.example.core.StorageSetupStatus
import com.example.model.FileEntry
import kotlinx.coroutines.Job
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class TerminalViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = TerminalPreferencesRepository(application)
    val bootstrapManager = TermuxBootstrapManager(application)
    private val lineIdGenerator = AtomicLong(0L)
    private val engine = TerminalEngine(bootstrapManager, lineIdGenerator)

    val preferences: StateFlow<TerminalPreferencesState> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, TerminalPreferencesState())

    val customSnippets: StateFlow<List<SnippetItem>> = prefsRepo.customSnippetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentScreen = MutableStateFlow(AppScreen.TERMINAL)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _diagnostics = MutableStateFlow(DeviceSpecs.collect(application))
    val diagnostics: StateFlow<DeviceDiagnostics> = _diagnostics.asStateFlow()

    private val _selectedArch = MutableStateFlow(_diagnostics.value.detectedArch)
    val selectedArch: StateFlow<TermuxArch> = _selectedArch.asStateFlow()

    private val _bootstrapPhase = MutableStateFlow<BootstrapPhase>(BootstrapPhase.NotInstalled)
    val bootstrapPhase: StateFlow<BootstrapPhase> = _bootstrapPhase.asStateFlow()

    private val _bootstrapLogs = MutableStateFlow<List<String>>(emptyList())
    val bootstrapLogs: StateFlow<List<String>> = _bootstrapLogs.asStateFlow()

    private val _installInfo = MutableStateFlow<BootstrapInstallInfo?>(null)
    val installInfo: StateFlow<BootstrapInstallInfo?> = _installInfo.asStateFlow()

    private val _sessions = MutableStateFlow<List<TerminalSession>>(emptyList())
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    private val _inputField = MutableStateFlow(TextFieldValue(""))
    val inputField: StateFlow<TextFieldValue> = _inputField.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _ctrlActive = MutableStateFlow(false)
    val ctrlActive: StateFlow<Boolean> = _ctrlActive.asStateFlow()

    private val _altActive = MutableStateFlow(false)
    val altActive: StateFlow<Boolean> = _altActive.asStateFlow()

    private val _historyCursor = MutableStateFlow(-1)

    private val _completions = MutableStateFlow<List<String>>(emptyList())
    val completions: StateFlow<List<String>> = _completions.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _symlinksPreview = MutableStateFlow<List<String>>(emptyList())
    val symlinksPreview: StateFlow<List<String>> = _symlinksPreview.asStateFlow()

    private val _integrityReport = MutableStateFlow<String?>(null)
    val integrityReport: StateFlow<String?> = _integrityReport.asStateFlow()

    // In-terminal search
    private val _searchVisible = MutableStateFlow(false)
    val searchVisible: StateFlow<Boolean> = _searchVisible.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // File Explorer state
    private val _explorerPath = MutableStateFlow(bootstrapManager.homeDir.absolutePath)
    val explorerPath: StateFlow<String> = _explorerPath.asStateFlow()

    private val _fileEntries = MutableStateFlow<List<FileEntry>>(emptyList())
    val fileEntries: StateFlow<List<FileEntry>> = _fileEntries.asStateFlow()

    private val _explorerError = MutableStateFlow<String?>(null)
    val explorerError: StateFlow<String?> = _explorerError.asStateFlow()

    private val _explorerLoading = MutableStateFlow(false)
    val explorerLoading: StateFlow<Boolean> = _explorerLoading.asStateFlow()

    private val _openFileEntry = MutableStateFlow<FileEntry?>(null)
    val openFileEntry: StateFlow<FileEntry?> = _openFileEntry.asStateFlow()

    private val _openFileContent = MutableStateFlow("")
    val openFileContent: StateFlow<String> = _openFileContent.asStateFlow()

    private val _openFileError = MutableStateFlow<String?>(null)
    val openFileError: StateFlow<String?> = _openFileError.asStateFlow()

    // Termux-style storage setup & dynamic launcher icon state
    private val _storageStatus = MutableStateFlow(
        StorageSetupStatus(
            permissionGranted = false,
            storageDirPath = File(bootstrapManager.homeDir, "storage").absolutePath,
        ),
    )
    val storageStatus: StateFlow<StorageSetupStatus> = _storageStatus.asStateFlow()

    private val _activeRedIcon = MutableStateFlow(true)
    val activeRedIcon: StateFlow<Boolean> = _activeRedIcon.asStateFlow()

    private val _storageSetupRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val storageSetupRequest: SharedFlow<Unit> = _storageSetupRequest.asSharedFlow()

    private val _exitRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val exitRequested: SharedFlow<Unit> = _exitRequested.asSharedFlow()

    private var bootstrapJob: Job? = null
    private val sessionCounter = AtomicLong(0L)

    init {
        // Entering the app activates the session -> launcher icon switches to RED
        LauncherIconManager.switchToRed(application)
        _activeRedIcon.value = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                bootstrapManager.ensureBaseDirectories()
            }
            refreshStorageStatus()
            val savedInfo = prefsRepo.bootstrapInfoFlow.first()
            val liveInfo = withContext(Dispatchers.IO) {
                bootstrapManager.inspectCurrentInstall(savedInfo)
            }
            _installInfo.value = liveInfo
            if (_sessions.value.isEmpty()) {
                createSession()
            }
            if (liveInfo != null) {
                _bootstrapPhase.value = BootstrapPhase.Installed(liveInfo)
                _bootstrapLogs.value = listOf(
                    "[OK] Detected existing Termux PREFIX (${liveInfo.arch})",
                    "[INFO] ${liveInfo.fileCount} files · ${liveInfo.symlinkCount} symlinks",
                )
                viewModelScope.launch {
                    val patched = withContext(Dispatchers.IO) {
                        bootstrapManager.ensurePatchedIfNeeded(
                            arch = _selectedArch.value,
                            onLog = { msg ->
                                _bootstrapLogs.update { (it + msg).takeLast(200) }
                                appendSystemLogToActive(colorizeBootstrapLog(msg))
                            },
                        )
                    }
                    if (patched) {
                        val refreshed = withContext(Dispatchers.IO) {
                            bootstrapManager.inspectCurrentInstall(liveInfo)
                        }
                        if (refreshed != null) {
                            _installInfo.value = refreshed
                            _bootstrapPhase.value = BootstrapPhase.Installed(refreshed)
                            prefsRepo.saveBootstrapInfo(refreshed)
                        }
                    }
                }
            } else {
                // Do not silently download the bootstrap on first launch; prompt the user first
                val metered = isActiveNetworkMetered()
                val networkHint = if (metered) {
                    "Metered/mobile connection detected — connect to Wi-Fi if preferred."
                } else {
                    "Unmetered connection detected — ready when you confirm."
                }
                appendSystemLogToActive(
                    "\u001B[1;36m[BOOTSTRAP]\u001B[0m Termux environment (${_selectedArch.value.zipArch}) is not installed yet.",
                )
                appendSystemLogToActive("\u001B[33m[NOTE]\u001B[0m $networkHint")
                appendSystemLogToActive(
                    "Run \u001B[1;32mtermux-setup-bootstrap\u001B[0m or tap the download icon to confirm installation.",
                )
                _snackbarMessage.value = "Run termux-setup-bootstrap to install Termux"
            }
        }
    }

    private fun isActiveNetworkMetered(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        return cm?.isActiveNetworkMetered ?: true
    }

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
        if (screen == AppScreen.BOOTSTRAP || screen == AppScreen.ABOUT) {
            refreshDiagnostics()
            refreshStorageStatus()
        } else if (screen == AppScreen.SETTINGS) {
            refreshStorageStatus()
        } else if (screen == AppScreen.FILES) {
            refreshStorageStatus()
            loadDirectory(_explorerPath.value)
        }
    }

    fun refreshStorageStatus() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) {
                StorageSetupManager.inspectStatus(
                    getApplication(),
                    bootstrapManager.homeDir,
                )
            }
            _storageStatus.value = status
        }
    }

    fun requestStorageSetup() {
        val app = getApplication<Application>()
        if (StorageSetupManager.hasStoragePermission(app)) {
            completeStorageSetup()
        } else {
            _storageSetupRequest.tryEmit(Unit)
        }
    }

    fun completeStorageSetup() {
        val app = getApplication<Application>()
        if (!StorageSetupManager.hasStoragePermission(app)) {
            refreshStorageStatus()
            appendSystemLogToActive("\u001B[33m[STORAGE] Storage permission not granted yet. Allow access and run termux-setup-storage again.\u001B[0m")
            _snackbarMessage.value = "Storage permission required"
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageSetupManager.setupStorageSymlinks(app, bootstrapManager.homeDir)
            }
            refreshStorageStatus()
            val activeId = _activeSessionId.value
            if (result.ok) {
                val outLines = buildList {
                    add(TerminalLine(engine.nextId(), "\u001B[1;32m[OK] Termux storage configured at ~/storage\u001B[0m", LineKind.SYSTEM))
                    result.createdLinks.forEach { link ->
                        add(TerminalLine(engine.nextId(), "  \u001B[36m~/storage/${link.name.padEnd(11)}\u001B[0m -> \u001B[90m${link.targetPath}\u001B[0m", LineKind.NORMAL))
                    }
                    if (result.skippedLinks.isNotEmpty()) {
                        add(TerminalLine(engine.nextId(), "\u001B[33m[SKIP] ${result.skippedLinks.joinToString(", ")}\u001B[0m", LineKind.SYSTEM))
                    }
                }
                if (activeId.isNotEmpty()) appendLines(activeId, outLines)
                _snackbarMessage.value = "Linked ${result.createdLinks.size} folders in ~/storage"
                if (_currentScreen.value == AppScreen.FILES) {
                    loadDirectory(File(bootstrapManager.homeDir, "storage").absolutePath)
                }
            } else {
                appendSystemLogToActive("\u001B[31m[ERR] ${result.error ?: "Failed to create ~/storage symlinks"}\u001B[0m")
                _snackbarMessage.value = result.error ?: "Storage setup failed"
            }
        }
    }

    fun handleStoragePermissionDenied() {
        refreshStorageStatus()
        appendSystemLogToActive("\u001B[33m[STORAGE] Permission denied — run termux-setup-storage anytime to retry.\u001B[0m")
        _snackbarMessage.value = "Storage permission denied"
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _diagnostics.value = withContext(Dispatchers.IO) {
                DeviceSpecs.collect(getApplication())
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun showToast(message: String) {
        _snackbarMessage.value = message
    }

    fun createSession(): String {
        val number = sessionCounter.incrementAndGet()
        val id = "sess_$number"
        val initialLines = engine.welcomeBanner(_diagnostics.value, _installInfo.value)
        val session = TerminalSession(
            id = id,
            title = "shell-$number",
            workingDir = bootstrapManager.homeDir.absolutePath,
            lines = initialLines,
        )
        _sessions.update { it + session }
        _activeSessionId.value = id
        _inputText.value = ""
        _historyCursor.value = -1
        _completions.value = emptyList()
        if (!_activeRedIcon.value) {
            LauncherIconManager.switchToRed(getApplication())
            _activeRedIcon.value = true
        }
        return id
    }

    fun selectSession(sessionId: String) {
        if (_sessions.value.any { it.id == sessionId }) {
            _activeSessionId.value = sessionId
            _historyCursor.value = -1
            _completions.value = emptyList()
        }
    }

    fun closeSession(sessionId: String) {
        engine.terminateSessionProcess(sessionId)
        val remaining = _sessions.value.filterNot { it.id == sessionId }
        if (remaining.isEmpty()) {
            // Last session closed -> restore GREEN launcher icon & exit app
            closeAllSessionsAndExit()
        } else {
            _sessions.value = remaining
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = remaining.last().id
            }
        }
    }

    /**
     * Closes every open session, terminates running processes, switches the launcher
     * icon back to GREEN, and asks the Activity to finish and remove the task.
     */
    fun closeAllSessionsAndExit() {
        bootstrapJob?.cancel()
        bootstrapJob = null
        _sessions.value.forEach { engine.terminateSessionProcess(it.id) }
        _sessions.value = emptyList()
        _activeSessionId.value = ""
        _activeRedIcon.value = false
        LauncherIconManager.switchToGreen(getApplication())
        _exitRequested.tryEmit(Unit)
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim().take(20).ifEmpty { return }
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(title = clean) else it }
        }
    }

    private fun setInput(text: String, cursor: Int = text.length) {
        val clamped = cursor.coerceIn(0, text.length)
        _inputText.value = text
        _inputField.value = TextFieldValue(text = text, selection = TextRange(clamped))
    }

    fun updateInput(newText: String) {
        updateInputField(TextFieldValue(newText, TextRange(newText.length)))
    }

    fun updateInputField(newValue: TextFieldValue) {
        val prevText = _inputField.value.text
        val newNewlineCount = newValue.text.count { it == '\n' }
        val prevNewlineCount = prevText.count { it == '\n' }
        // Distinguish a single Enter keypress from a multi-line paste:
        // Only auto-submit when exactly one '\n' was inserted as a single-char edit on a single line.
        // Multi-line pastes preserve newlines safely instead of concatenating and auto-running.
        if (newNewlineCount > prevNewlineCount) {
            val addedCount = newNewlineCount - prevNewlineCount
            val insertIdx = (newValue.selection.start - 1).coerceIn(0, newValue.text.lastIndex)
            val isSingleEnter = prevNewlineCount == 0 &&
                addedCount == 1 &&
                newValue.text.length == prevText.length + 1 &&
                newValue.text[insertIdx] == '\n'
            if (isSingleEnter) {
                val cleaned = newValue.text.removeRange(insertIdx, insertIdx + 1)
                setInput(cleaned)
                submitCurrentInput()
                return
            }
            val normalizedPaste = newValue.text.replace("\r\n", "\n").replace("\r", "\n")
            val clampedCursor = newValue.selection.start.coerceIn(0, normalizedPaste.length)
            _inputText.value = normalizedPaste
            _inputField.value = TextFieldValue(normalizedPaste, TextRange(clampedCursor))
            _historyCursor.value = -1
            if (addedCount > 1 || newValue.text.length > prevText.length + 1) {
                _snackbarMessage.value = "Multi-line paste detected — review before pressing Enter"
            }
            return
        }
        if (_ctrlActive.value && newValue.text.length == prevText.length + 1) {
            val idx = (newValue.selection.start - 1).coerceIn(0, newValue.text.lastIndex)
            val ch = newValue.text[idx].lowercaseChar()
            _ctrlActive.value = false
            when (ch) {
                'a' -> moveCursorHome()
                'e' -> moveCursorEnd()
                'c' -> interruptActiveSession()
                'l' -> clearActiveSession()
                'd' -> handleCtrlD()
                'z' -> currentSession()?.let { if (it.isRunning) engine.sendCtrlZ(it.id) }
                'u' -> {
                    val cur = _inputField.value
                    val pos = cur.selection.start.coerceIn(0, cur.text.length)
                    setInput(cur.text.substring(pos), 0)
                }
                'k' -> {
                    val cur = _inputField.value
                    val pos = cur.selection.start.coerceIn(0, cur.text.length)
                    setInput(cur.text.substring(0, pos), pos)
                }
                'w' -> deletePreviousWord()
                'p' -> historyPrevious()
                'n' -> historyNext()
                else -> Unit // Do not insert raw character for unhandled Ctrl+<key>
            }
            return
        }
        if (_altActive.value && newValue.text.length == prevText.length + 1) {
            val idx = (newValue.selection.start - 1).coerceIn(0, newValue.text.lastIndex)
            val ch = newValue.text[idx].lowercaseChar()
            _altActive.value = false
            when (ch) {
                'b' -> moveCursorWordLeft()
                'f' -> moveCursorWordRight()
                else -> Unit // Do not insert raw character for unhandled Alt+<key>
            }
            return
        }
        _inputText.value = newValue.text
        _inputField.value = newValue
        _historyCursor.value = -1
        if (newValue.text.isBlank()) {
            _completions.value = emptyList()
        }
    }

    private fun deletePreviousWord() {
        val cur = _inputField.value
        val pos = cur.selection.start.coerceIn(0, cur.text.length)
        if (pos == 0) return
        var start = pos
        while (start > 0 && cur.text[start - 1].isWhitespace()) start--
        while (start > 0 && !cur.text[start - 1].isWhitespace()) start--
        val updated = cur.text.removeRange(start, pos)
        setInput(updated, start)
    }

    private fun moveCursorWordLeft() {
        val cur = _inputField.value
        var pos = cur.selection.start.coerceIn(0, cur.text.length)
        while (pos > 0 && cur.text[pos - 1].isWhitespace()) pos--
        while (pos > 0 && !cur.text[pos - 1].isWhitespace()) pos--
        setInput(cur.text, pos)
    }

    private fun moveCursorWordRight() {
        val cur = _inputField.value
        var pos = cur.selection.start.coerceIn(0, cur.text.length)
        while (pos < cur.text.length && !cur.text[pos].isWhitespace()) pos++
        while (pos < cur.text.length && cur.text[pos].isWhitespace()) pos++
        setInput(cur.text, pos)
    }

    fun handleEscapeKey() {
        if (_ctrlActive.value) {
            _ctrlActive.value = false
            return
        }
        if (_altActive.value) {
            _altActive.value = false
            return
        }
        val active = currentSession()
        if (active?.isRunning == true) {
            engine.sendRawInput(active.id, "\u001B")
        } else if (_inputField.value.text.isNotEmpty()) {
            setInput("")
        }
    }

    fun onTerminalSizeChanged(rows: Int, cols: Int) {
        engine.updateTerminalSize(rows, cols)
    }

    fun insertTextAtEnd(text: String) {
        val current = _inputField.value
        val start = current.selection.min.coerceIn(0, current.text.length)
        val end = current.selection.max.coerceIn(0, current.text.length)
        val updated = current.text.replaceRange(start, end, text)
        setInput(updated, start + text.length)
    }

    fun moveCursorLeft() {
        val cur = _inputField.value
        setInput(cur.text, (cur.selection.start - 1).coerceAtLeast(0))
    }

    fun moveCursorRight() {
        val cur = _inputField.value
        setInput(cur.text, (cur.selection.start + 1).coerceAtMost(cur.text.length))
    }

    fun moveCursorHome() {
        setInput(_inputField.value.text, 0)
    }

    fun moveCursorEnd() {
        val text = _inputField.value.text
        setInput(text, text.length)
    }

    fun toggleCtrl() {
        _ctrlActive.update { !it }
    }

    fun toggleAlt() {
        _altActive.update { !it }
    }

    fun handleCtrlD() {
        val active = currentSession() ?: return
        if (active.isRunning) {
            engine.sendCtrlD(active.id)
        } else {
            closeSession(active.id)
        }
    }

    fun triggerTabCompletion() {
        val active = currentSession() ?: return
        val current = _inputText.value
        val matches = engine.completeInput(current, active.workingDir)
        when {
            matches.isEmpty() -> _completions.value = emptyList()
            matches.size == 1 -> {
                applyCompletion(matches.first())
            }
            else -> _completions.value = matches
        }
    }

    fun applyCompletion(token: String) {
        val current = _inputText.value
        val lastSpace = current.lastIndexOf(' ')
        val updated = if (lastSpace == -1) token else current.substring(0, lastSpace + 1) + token
        setInput(updated)
        _completions.value = emptyList()
    }

    fun historyPrevious() {
        val active = currentSession() ?: return
        if (active.commandHistory.isEmpty()) return
        val nextCursor = if (_historyCursor.value == -1) {
            active.commandHistory.lastIndex
        } else {
            (_historyCursor.value - 1).coerceAtLeast(0)
        }
        _historyCursor.value = nextCursor
        setInput(active.commandHistory[nextCursor])
    }

    fun historyNext() {
        val active = currentSession() ?: return
        if (_historyCursor.value == -1) return
        val nextCursor = _historyCursor.value + 1
        if (nextCursor >= active.commandHistory.size) {
            _historyCursor.value = -1
            setInput("")
        } else {
            _historyCursor.value = nextCursor
            setInput(active.commandHistory[nextCursor])
        }
    }

    fun submitCurrentInput() {
        val cmd = _inputField.value.text
        setInput("")
        _completions.value = emptyList()
        _historyCursor.value = -1

        val active = currentSession() ?: return
        // If a command is currently executing, route input directly to its live stdin (like Termux!)
        if (active.isRunning) {
            if (!engine.isSessionUsingNativePty(active.id)) {
                val last = active.lines.lastOrNull()
                if (last != null && (last.text.trimEnd().endsWith("]") || last.text.trimEnd().endsWith(":") || last.text.trimEnd().endsWith("?"))) {
                    replaceLastLine(active.id, last.copy(text = "${last.text}$cmd"))
                } else {
                    appendLine(active.id, TerminalLine(engine.nextId(), cmd, LineKind.NORMAL))
                }
            }
            engine.sendStdinLine(active.id, cmd)
            return
        }
        runCommand(cmd)
    }

    fun runCommand(rawCommand: String, navigateToTerminal: Boolean = false) {
        if (navigateToTerminal) {
            _currentScreen.value = AppScreen.TERMINAL
        }
        val active = currentSession() ?: return
        val trimmed = rawCommand.trim()
        val promptPrefix = formatShortPrompt(active.workingDir)

        appendLine(
            active.id,
            TerminalLine(engine.nextId(), "$promptPrefix $rawCommand", LineKind.COMMAND),
        )
        if (trimmed.isEmpty()) return

        val updatedHistory = if (active.commandHistory.lastOrNull() == trimmed) {
            active.commandHistory
        } else {
            (active.commandHistory + trimmed).takeLast(100)
        }
        _sessions.update { list ->
            list.map { s ->
                if (s.id == active.id) s.copy(commandHistory = updatedHistory) else s
            }
        }

        val builtin = engine.handleBuiltin(
            rawCommand = trimmed,
            history = updatedHistory,
            diagnostics = _diagnostics.value,
            installInfo = _installInfo.value,
        )

        if (builtin is BuiltinResult.Output) {
            if (builtin.resetShell) {
                engine.restartShellOnIdle(active.id)
                clearSession(active.id)
                if (builtin.lines.isNotEmpty()) appendLines(active.id, builtin.lines)
                return
            }
            if (builtin.clearScreen) {
                clearSession(active.id)
                return
            }
            if (builtin.lines.isNotEmpty()) {
                appendLines(active.id, builtin.lines)
            }
            if (builtin.switchThemeId != null) {
                setTheme(builtin.switchThemeId)
            }
            if (builtin.openBootstrapScreen) {
                navigateTo(AppScreen.BOOTSTRAP)
            }
            if (builtin.setupStorage) {
                requestStorageSetup()
            }
            if (builtin.openUrl != null) {
                openExternalUrl(builtin.openUrl)
            }
            if (builtin.clipboardGet) {
                val clipText = readClipboardText()
                if (clipText != null) {
                    appendLine(active.id, TerminalLine(engine.nextId(), clipText, LineKind.NORMAL))
                } else {
                    appendLine(active.id, TerminalLine(engine.nextId(), "\u001B[90m(clipboard is empty)\u001B[0m", LineKind.SYSTEM))
                }
            }
            if (builtin.clipboardSet != null) {
                copyTextToClipboard("Terminal Pro", builtin.clipboardSet, "Copied to clipboard")
            }
            if (builtin.toastMessage != null) {
                _snackbarMessage.value = builtin.toastMessage
            }
            if (builtin.vibrateMs != null) {
                triggerVibration(builtin.vibrateMs)
            }
            if (builtin.closeSession) {
                closeSession(active.id)
            }
            return
        }

        // Send command into persistent interactive shell process (keeps cd, export, aliases & stdin!)
        val startMs = System.currentTimeMillis()
        _sessions.update { list ->
            list.map {
                if (it.id == active.id) it.copy(isRunning = true, activeCommand = trimmed, startedAtEpochMs = startMs)
                else it
            }
        }
        val callbacks = ShellCommandCallbacks(
            onAppendLine = { line -> appendLine(active.id, line) },
            onReplaceLastLine = { line -> replaceLastLine(active.id, line) },
            onWorkingDirChanged = { newPwd ->
                _sessions.update { list ->
                    list.map { if (it.id == active.id) it.copy(workingDir = newPwd) else it }
                }
            },
            onCommandFinished = { exitCode ->
                if (exitCode != 0 && exitCode != 130) {
                    appendLine(
                        active.id,
                        TerminalLine(engine.nextId(), "\u001B[90m[exit $exitCode]\u001B[0m", LineKind.SYSTEM),
                    )
                }
                _sessions.update { list ->
                    list.map {
                        if (it.id == active.id) it.copy(isRunning = false, activeCommand = null, startedAtEpochMs = 0L)
                        else it
                    }
                }
            },
        )
        viewModelScope.launch {
            engine.executeCommandInShell(
                sessionId = active.id,
                command = trimmed,
                workingDir = active.workingDir,
                shellMode = preferences.value.shellMode,
                installInfo = _installInfo.value,
                callbacks = callbacks,
            )
        }
    }

    fun interruptActiveSession() {
        val active = currentSession() ?: return
        if (active.isRunning) {
            engine.interruptSession(active.id)
        } else {
            appendLine(
                active.id,
                TerminalLine(engine.nextId(), "${formatShortPrompt(active.workingDir)} ${_inputField.value.text}^C", LineKind.SYSTEM),
            )
            setInput("")
        }
    }

    private fun openExternalUrl(url: String) {
        val app = getApplication<Application>()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure { _snackbarMessage.value = "No browser app found to open URL" }
    }

    private fun readClipboardText(): String? {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(getApplication())?.toString()
    }

    private fun triggerVibration(durationMs: Long) {
        val app = getApplication<Application>()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(durationMs)
                }
            }
        }
    }

    fun clearActiveSession() {
        clearSession(_activeSessionId.value)
    }

    private fun clearSession(sessionId: String) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(lines = emptyList()) else it }
        }
    }

    fun copyActiveOutputToClipboard() {
        val active = currentSession() ?: return
        val plain = active.lines.joinToString("\n") { AnsiParser.stripAnsi(it.text) }
        copyTextToClipboard("Terminal Pro Output", plain, "Copied ${active.lines.size} lines to clipboard")
    }

    fun copyTextToClipboard(label: String, text: String, toast: String = "Copied to clipboard") {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        _snackbarMessage.value = toast
    }

    fun shareActiveOutput(context: Context) {
        val active = currentSession() ?: return
        val plain = active.lines.joinToString("\n") { AnsiParser.stripAnsi(it.text) }
        if (plain.isBlank()) {
            _snackbarMessage.value = "Nothing to share yet"
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Terminal Pro · ${active.title}")
            putExtra(Intent.EXTRA_TEXT, plain.take(90_000))
        }
        val chooser = Intent.createChooser(intent, "Share session output")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
            .onFailure { _snackbarMessage.value = "Unable to open share sheet" }
    }

    fun toggleSearch() {
        val next = !_searchVisible.value
        _searchVisible.value = next
        if (!next) _searchQuery.value = ""
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    // File Explorer actions
    fun loadDirectory(path: String) {
        _explorerPath.value = path
        _explorerLoading.value = true
        _explorerError.value = null
        viewModelScope.launch {
            val result = FileBrowserHelper.listDirectory(path)
            _explorerLoading.value = false
            result.onSuccess { entries ->
                _fileEntries.value = entries
            }.onFailure { err ->
                _fileEntries.value = emptyList()
                _explorerError.value = err.localizedMessage ?: "Cannot read folder"
            }
        }
    }

    fun navigateExplorerUp(): Boolean {
        val current = File(_explorerPath.value)
        val parent = current.parentFile ?: return false
        if (parent.absolutePath == current.absolutePath) return false
        loadDirectory(parent.absolutePath)
        return true
    }

    fun openFileForPreview(entry: FileEntry) {
        _openFileEntry.value = entry
        _openFileError.value = null
        _openFileContent.value = ""
        viewModelScope.launch {
            val result = FileBrowserHelper.readTextPreview(entry.path)
            result.onSuccess { content ->
                _openFileContent.value = content
            }.onFailure { err ->
                _openFileError.value = err.localizedMessage ?: "Cannot open file"
            }
        }
    }

    fun updateOpenFileContent(content: String) {
        _openFileContent.value = content
    }

    fun saveOpenFile() {
        val entry = _openFileEntry.value ?: return
        val content = _openFileContent.value
        viewModelScope.launch {
            FileBrowserHelper.writeTextFile(entry.path, content)
                .onSuccess {
                    _snackbarMessage.value = "Saved ${entry.name}"
                    loadDirectory(_explorerPath.value)
                }
                .onFailure { err ->
                    _snackbarMessage.value = "Save failed: ${err.localizedMessage}"
                }
        }
    }

    fun closeFilePreview() {
        _openFileEntry.value = null
        _openFileError.value = null
        _openFileContent.value = ""
    }

    fun createFileOrFolder(name: String, isDirectory: Boolean) {
        viewModelScope.launch {
            FileBrowserHelper.createItem(_explorerPath.value, name, isDirectory)
                .onSuccess { created ->
                    _snackbarMessage.value = "Created ${created.name}"
                    loadDirectory(_explorerPath.value)
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Create failed"
                }
        }
    }

    fun deleteFileEntry(entry: FileEntry) {
        viewModelScope.launch {
            FileBrowserHelper.deleteItem(entry.path)
                .onSuccess {
                    _snackbarMessage.value = "Deleted ${entry.name}"
                    loadDirectory(_explorerPath.value)
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Delete failed"
                }
        }
    }

    fun openFolderInTerminal(path: String) {
        val active = currentSession() ?: return
        engine.syncWorkingDir(active.id, path)
        _sessions.update { list ->
            list.map { if (it.id == active.id) it.copy(workingDir = path) else it }
        }
        _currentScreen.value = AppScreen.TERMINAL
        appendSystemLogToActive("\u001B[36m[CD]\u001B[0m ${formatShortPrompt(path).removeSuffix(" $")}")
    }

    fun formatShortPrompt(workingDir: String): String {
        val home = bootstrapManager.homeDir.absolutePath
        val shortPath = when {
            workingDir == home -> "~"
            workingDir.startsWith("$home/") -> "~" + workingDir.removePrefix(home)
            else -> workingDir
        }
        return "$shortPath $"
    }

    private fun currentSession(): TerminalSession? =
        _sessions.value.find { it.id == _activeSessionId.value }

    private fun replaceLastLine(sessionId: String, updated: TerminalLine) {
        _sessions.update { list ->
            list.map { s ->
                if (s.id == sessionId) {
                    val newLines = if (s.lines.isEmpty()) {
                        listOf(updated)
                    } else {
                        s.lines.dropLast(1) + updated
                    }
                    s.copy(lines = newLines)
                } else s
            }
        }
    }

    private fun appendLine(sessionId: String, line: TerminalLine) {
        appendLines(sessionId, listOf(line))
    }

    private fun appendLines(sessionId: String, newLines: List<TerminalLine>) {
        _sessions.update { list ->
            list.map { s ->
                if (s.id == sessionId) {
                    val combined = s.lines + newLines
                    s.copy(lines = if (combined.size > 3000) combined.takeLast(3000) else combined)
                } else {
                    s
                }
            }
        }
    }

    // Bootstrapper actions
    fun selectBootstrapArch(arch: TermuxArch) {
        _selectedArch.value = arch
    }

    private fun appendSystemLogToActive(text: String) {
        val targetId = _activeSessionId.value.ifEmpty { _sessions.value.firstOrNull()?.id ?: return }
        appendLine(targetId, TerminalLine(engine.nextId(), text, LineKind.SYSTEM))
    }

    private fun shouldMirrorLogToTerminal(msg: String): Boolean {
        return msg.startsWith("[HTTP]") ||
            msg.startsWith("[SHA256]") ||
            msg.startsWith("[OK]") ||
            msg.startsWith("[EXTRACT]") ||
            msg.startsWith("[LINK]") ||
            msg.startsWith("[DONE]") ||
            msg.startsWith("[ERR]") ||
            msg.startsWith("[WARN]") ||
            msg.startsWith("[NOTE]") ||
            msg.startsWith("[PATCH]")
    }

    private fun colorizeBootstrapLog(msg: String): String {
        return when {
            msg.startsWith("[ERR]") -> "\u001B[31m$msg\u001B[0m"
            msg.startsWith("[OK]") || msg.startsWith("[DONE]") -> "\u001B[1;32m$msg\u001B[0m"
            msg.startsWith("[WARN]") || msg.startsWith("[NOTE]") -> "\u001B[33m$msg\u001B[0m"
            msg.startsWith("[HTTP]") || msg.startsWith("[SHA256]") -> "\u001B[36m$msg\u001B[0m"
            else -> msg
        }
    }

    fun dismissBootstrapBanner() {
        if (_bootstrapPhase.value is BootstrapPhase.Failed) {
            _bootstrapPhase.value = BootstrapPhase.NotInstalled
        }
    }

    fun startBootstrapDownload(
        streamToTerminal: Boolean = true,
        expectedSha256: String? = null,
    ) {
        if (bootstrapJob?.isActive == true) return
        val arch = _selectedArch.value
        val mirror = preferences.value.bootstrapMirrorBaseUrl
        val pinnedSha = expectedSha256?.trim()?.takeIf { it.isNotEmpty() }
        _bootstrapLogs.value = emptyList()
        _integrityReport.value = null
        _symlinksPreview.value = emptyList()
        bootstrapJob = viewModelScope.launch {
            val result = bootstrapManager.downloadAndInstall(
                arch = arch,
                mirrorBaseUrl = mirror,
                expectedSha256 = pinnedSha,
                onPhase = { _bootstrapPhase.value = it },
                onLog = { msg ->
                    _bootstrapLogs.update { (it + msg).takeLast(200) }
                    if (streamToTerminal && shouldMirrorLogToTerminal(msg)) {
                        appendSystemLogToActive(colorizeBootstrapLog(msg))
                    }
                },
            )
            result.onSuccess { info ->
                _installInfo.value = info
                prefsRepo.saveBootstrapInfo(info)
                _snackbarMessage.value = "Termux bootstrap (${info.arch}) installed"
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Download failed"
                _snackbarMessage.value = "Bootstrap failed: $message"
                _bootstrapPhase.value = BootstrapPhase.Failed(message)
                _bootstrapLogs.update { (it + "[ERR] $message").takeLast(200) }
                if (streamToTerminal) {
                    appendSystemLogToActive("\u001B[31m[ERR] Bootstrap failed: $message\u001B[0m")
                }
            }
        }
    }

    fun importLocalBootstrapZip(
        uri: Uri,
        expectedSha256: String? = null,
    ) {
        if (bootstrapJob?.isActive == true) return
        val arch = _selectedArch.value
        val pinnedSha = expectedSha256?.trim()?.takeIf { it.isNotEmpty() }
        _bootstrapLogs.value = emptyList()
        _integrityReport.value = null
        bootstrapJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                bootstrapManager.installFromLocalUri(
                    uri = uri,
                    arch = arch,
                    expectedSha256 = pinnedSha,
                    onPhase = { _bootstrapPhase.value = it },
                    onLog = { msg -> _bootstrapLogs.update { (it + msg).takeLast(200) } },
                )
            }
            result.onSuccess { info ->
                _installInfo.value = info
                prefsRepo.saveBootstrapInfo(info)
                _snackbarMessage.value = "Imported local bootstrap (${info.arch})"
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Import failed"
                _snackbarMessage.value = "Import failed: $message"
                _bootstrapPhase.value = BootstrapPhase.Failed(message)
                _bootstrapLogs.update { (it + "[ERR] $message").takeLast(200) }
            }
        }
    }

    fun cancelBootstrap() {
        bootstrapJob?.cancel()
        bootstrapJob = null
    }

    fun verifyBootstrap() {
        viewModelScope.launch {
            val (ok, report) = withContext(Dispatchers.IO) {
                bootstrapManager.verifyIntegrity()
            }
            _integrityReport.value = report
            _bootstrapLogs.update { it + "[VERIFY] ${if (ok) "Integrity OK" else "Incomplete"}" }
            _snackbarMessage.value = if (ok) "Bootstrap integrity verified" else "Bootstrap incomplete"
        }
    }

    fun toggleSymlinksPreview() {
        if (_symlinksPreview.value.isNotEmpty()) {
            _symlinksPreview.value = emptyList()
        } else {
            viewModelScope.launch {
                val lines = withContext(Dispatchers.IO) {
                    bootstrapManager.readSymlinksPreview(80)
                }
                _symlinksPreview.value = if (lines.isEmpty()) listOf("(SYMLINKS.txt not found)") else lines
            }
        }
    }

    fun uninstallBootstrap() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                bootstrapManager.uninstallBootstrap()
            }
            _installInfo.value = null
            _bootstrapPhase.value = BootstrapPhase.NotInstalled
            _integrityReport.value = null
            _symlinksPreview.value = emptyList()
            _bootstrapLogs.update { it + "[INFO] Removed Termux PREFIX directory." }
            prefsRepo.saveBootstrapInfo(null)
            _snackbarMessage.value = "Bootstrap removed"
        }
    }

    fun repatchBootstrapPrefix() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                bootstrapManager.ensurePatchedIfNeeded(
                    arch = _selectedArch.value,
                    force = true,
                    onLog = { msg ->
                        _bootstrapLogs.update { (it + msg).takeLast(200) }
                        appendSystemLogToActive(colorizeBootstrapLog(msg))
                    },
                )
            }
            if (ok) {
                val refreshed = withContext(Dispatchers.IO) {
                    bootstrapManager.inspectCurrentInstall(_installInfo.value)
                }
                if (refreshed != null) {
                    _installInfo.value = refreshed
                    _bootstrapPhase.value = BootstrapPhase.Installed(refreshed)
                    prefsRepo.saveBootstrapInfo(refreshed)
                }
                _snackbarMessage.value = "Re-patched Termux prefix & apt.conf"
            } else {
                _snackbarMessage.value = "Install Termux bootstrap first"
            }
        }
    }

    fun clearBootstrapLogs() {
        _bootstrapLogs.value = emptyList()
    }

    fun copyBootstrapLogs() {
        val text = _bootstrapLogs.value.joinToString("\n")
        if (text.isBlank()) {
            _snackbarMessage.value = "No bootstrap logs yet"
        } else {
            copyTextToClipboard("Bootstrap Logs", text, "Copied bootstrap logs")
        }
    }

    // Snippets CRUD
    fun addCustomSnippet(title: String, command: String, description: String, category: String) {
        val cleanTitle = title.trim()
        val cleanCmd = command.trim()
        if (cleanTitle.isEmpty() || cleanCmd.isEmpty()) return
        val newItem = SnippetItem(
            id = "custom_${UUID.randomUUID()}",
            title = cleanTitle,
            command = cleanCmd,
            description = description.trim().ifEmpty { "Custom shell command" },
            category = category.trim().ifEmpty { "Custom" },
            isCustom = true,
        )
        viewModelScope.launch {
            prefsRepo.saveCustomSnippets(customSnippets.value + newItem)
            _snackbarMessage.value = "Saved snippet '$cleanTitle'"
        }
    }

    fun updateCustomSnippet(snippetId: String, title: String, command: String, description: String, category: String) {
        val cleanTitle = title.trim()
        val cleanCmd = command.trim()
        if (cleanTitle.isEmpty() || cleanCmd.isEmpty()) return
        viewModelScope.launch {
            val updated = customSnippets.value.map { item ->
                if (item.id == snippetId) {
                    item.copy(
                        title = cleanTitle,
                        command = cleanCmd,
                        description = description.trim().ifEmpty { "Custom shell command" },
                        category = category.trim().ifEmpty { "Custom" },
                    )
                } else {
                    item
                }
            }
            prefsRepo.saveCustomSnippets(updated)
            _snackbarMessage.value = "Updated snippet '$cleanTitle'"
        }
    }

    fun deleteCustomSnippet(snippetId: String) {
        viewModelScope.launch {
            prefsRepo.saveCustomSnippets(customSnippets.value.filterNot { it.id == snippetId })
            _snackbarMessage.value = "Snippet deleted"
        }
    }

    // Settings updates
    fun setTheme(id: String) {
        viewModelScope.launch { prefsRepo.updateTheme(id) }
    }

    fun setFontSize(sizeSp: Float) {
        viewModelScope.launch { prefsRepo.updateFontSize(sizeSp) }
    }

    fun setCursorStyle(style: CursorStyle) {
        viewModelScope.launch { prefsRepo.updateCursorStyle(style) }
    }

    fun setLineWrap(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateLineWrap(enabled) }
    }

    fun setShowExtraKeys(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowExtraKeys(enabled) }
    }

    fun setShowStatusStrip(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowStatusStrip(enabled) }
    }

    fun setHaptics(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateHaptics(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateKeepScreenOn(enabled) }
    }

    fun setShellMode(mode: ShellMode) {
        viewModelScope.launch { prefsRepo.updateShellMode(mode) }
    }

    fun setMirrorBaseUrl(url: String) {
        viewModelScope.launch {
            prefsRepo.updateMirrorBaseUrl(url)
            _snackbarMessage.value = "Bootstrap mirror updated"
        }
    }

    fun resetMirrorUrl() {
        setMirrorBaseUrl(TerminalPreferencesState.DEFAULT_TERMUX_MIRROR)
    }

    fun resetAllPreferences() {
        viewModelScope.launch {
            prefsRepo.resetAllPreferences()
            _snackbarMessage.value = "All settings reset to defaults"
        }
    }

    override fun onCleared() {
        super.onCleared()
        _sessions.value.forEach { engine.terminateSessionProcess(it.id) }
    }
}
