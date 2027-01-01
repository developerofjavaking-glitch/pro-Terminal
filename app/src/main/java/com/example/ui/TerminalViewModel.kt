package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AnsiParser
import com.example.core.BuiltinResult
import com.example.core.DeviceSpecs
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    private var bootstrapJob: Job? = null
    private val sessionCounter = AtomicLong(0L)

    init {
        bootstrapManager.ensureBaseDirectories()
        viewModelScope.launch {
            val savedInfo = prefsRepo.bootstrapInfoFlow.first()
            val liveInfo = bootstrapManager.inspectCurrentInstall(savedInfo)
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
                    val patched = bootstrapManager.ensurePatchedIfNeeded(
                        arch = _selectedArch.value,
                        onLog = { msg ->
                            _bootstrapLogs.update { (it + msg).takeLast(200) }
                            appendSystemLogToActive(colorizeBootstrapLog(msg))
                        },
                    )
                    if (patched) {
                        val refreshed = bootstrapManager.inspectCurrentInstall(liveInfo)
                        if (refreshed != null) {
                            _installInfo.value = refreshed
                            _bootstrapPhase.value = BootstrapPhase.Installed(refreshed)
                            prefsRepo.saveBootstrapInfo(refreshed)
                        }
                    }
                }
            } else {
                // Real-time automatic Termux bootstrap install on first launch
                appendSystemLogToActive("\u001B[1;36m[BOOTSTRAP]\u001B[0m Auto-starting real-time Termux ${_selectedArch.value.zipArch} install…")
                startBootstrapDownload(streamToTerminal = true)
            }
        }
    }

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
        if (screen == AppScreen.BOOTSTRAP || screen == AppScreen.ABOUT) {
            refreshDiagnostics()
        }
    }

    fun refreshDiagnostics() {
        _diagnostics.value = DeviceSpecs.collect(getApplication())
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
            _sessions.value = emptyList()
            createSession()
        } else {
            _sessions.value = remaining
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = remaining.last().id
            }
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim().take(20).ifEmpty { return }
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(title = clean) else it }
        }
    }

    fun updateInput(newText: String) {
        if (_ctrlActive.value && newText.length == _inputText.value.length + 1) {
            val ch = newText.last().lowercaseChar()
            _ctrlActive.value = false
            when (ch) {
                'c' -> {
                    interruptActiveSession()
                    return
                }
                'l' -> {
                    clearActiveSession()
                    return
                }
                'd' -> {
                    closeSession(_activeSessionId.value)
                    return
                }
                'u' -> {
                    _inputText.value = ""
                    return
                }
            }
        }
        _inputText.value = newText
        _historyCursor.value = -1
        if (newText.isBlank()) {
            _completions.value = emptyList()
        }
    }

    fun insertTextAtEnd(text: String) {
        _inputText.value += text
    }

    fun toggleCtrl() {
        _ctrlActive.update { !it }
    }

    fun toggleAlt() {
        _altActive.update { !it }
    }

    fun triggerTabCompletion() {
        val active = currentSession() ?: return
        val matches = engine.completeInput(_inputText.value, active.workingDir)
        when {
            matches.isEmpty() -> _completions.value = emptyList()
            matches.size == 1 -> {
                val parts = _inputText.value.split(" ").toMutableList()
                parts[parts.lastIndex] = matches.first()
                _inputText.value = parts.joinToString(" ")
                _completions.value = emptyList()
            }
            else -> _completions.value = matches
        }
    }

    fun applyCompletion(token: String) {
        val parts = _inputText.value.split(" ").toMutableList()
        if (parts.isEmpty()) {
            _inputText.value = token
        } else {
            parts[parts.lastIndex] = token
            _inputText.value = parts.joinToString(" ")
        }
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
        _inputText.value = active.commandHistory[nextCursor]
    }

    fun historyNext() {
        val active = currentSession() ?: return
        if (_historyCursor.value == -1) return
        val nextCursor = _historyCursor.value + 1
        if (nextCursor >= active.commandHistory.size) {
            _historyCursor.value = -1
            _inputText.value = ""
        } else {
            _historyCursor.value = nextCursor
            _inputText.value = active.commandHistory[nextCursor]
        }
    }

    fun submitCurrentInput() {
        val cmd = _inputText.value
        _inputText.value = ""
        _completions.value = emptyList()
        _historyCursor.value = -1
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

        _sessions.update { list ->
            list.map { s ->
                if (s.id == active.id) {
                    val updatedHistory = if (s.commandHistory.lastOrNull() == trimmed) {
                        s.commandHistory
                    } else {
                        (s.commandHistory + trimmed).takeLast(100)
                    }
                    s.copy(commandHistory = updatedHistory)
                } else {
                    s
                }
            }
        }

        val builtin = engine.handleBuiltin(
            rawCommand = trimmed,
            workingDir = active.workingDir,
            history = active.commandHistory + trimmed,
            envOverrides = active.envOverrides,
            diagnostics = _diagnostics.value,
            installInfo = _installInfo.value,
        )

        if (builtin is BuiltinResult.Output) {
            if (builtin.clearScreen) {
                clearSession(active.id)
                return
            }
            if (builtin.lines.isNotEmpty()) {
                appendLines(active.id, builtin.lines)
            }
            if (builtin.newWorkingDir != null || builtin.newEnv != null) {
                _sessions.update { list ->
                    list.map { s ->
                        if (s.id == active.id) {
                            s.copy(
                                workingDir = builtin.newWorkingDir ?: s.workingDir,
                                envOverrides = builtin.newEnv ?: s.envOverrides,
                            )
                        } else {
                            s
                        }
                    }
                }
            }
            if (builtin.switchThemeId != null) {
                setTheme(builtin.switchThemeId)
            }
            if (builtin.openBootstrapScreen) {
                navigateTo(AppScreen.BOOTSTRAP)
            }
            if (builtin.closeSession) {
                closeSession(active.id)
            }
            return
        }

        // Launch live POSIX shell process
        _sessions.update { list ->
            list.map { if (it.id == active.id) it.copy(isRunning = true, activeCommand = trimmed) else it }
        }
        viewModelScope.launch {
            val exitCode = engine.executeShellCommand(
                sessionId = active.id,
                command = trimmed,
                workingDir = active.workingDir,
                envOverrides = active.envOverrides,
                shellMode = preferences.value.shellMode,
                installInfo = _installInfo.value,
                onLine = { line -> appendLine(active.id, line) },
            )
            if (exitCode != 0 && exitCode != 130) {
                appendLine(
                    active.id,
                    TerminalLine(engine.nextId(), "\u001B[90m[exit $exitCode]\u001B[0m", LineKind.SYSTEM),
                )
            }
            _sessions.update { list ->
                list.map { if (it.id == active.id) it.copy(isRunning = false, activeCommand = null) else it }
            }
        }
    }

    fun interruptActiveSession() {
        val active = currentSession() ?: return
        if (active.isRunning) {
            engine.terminateSessionProcess(active.id)
        } else {
            appendLine(
                active.id,
                TerminalLine(engine.nextId(), "${formatShortPrompt(active.workingDir)} ${_inputText.value}^C", LineKind.SYSTEM),
            )
            _inputText.value = ""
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
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Terminal Pro Output", plain))
        _snackbarMessage.value = "Copied ${active.lines.size} lines to clipboard"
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

    fun startBootstrapDownload(streamToTerminal: Boolean = true) {
        if (bootstrapJob?.isActive == true) return
        val arch = _selectedArch.value
        val mirror = preferences.value.bootstrapMirrorBaseUrl
        _bootstrapLogs.value = emptyList()
        _integrityReport.value = null
        _symlinksPreview.value = emptyList()
        bootstrapJob = viewModelScope.launch {
            val result = bootstrapManager.downloadAndInstall(
                arch = arch,
                mirrorBaseUrl = mirror,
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
            }
        }
    }

    fun importLocalBootstrapZip(uri: Uri) {
        if (bootstrapJob?.isActive == true) return
        val arch = _selectedArch.value
        _bootstrapLogs.value = emptyList()
        _integrityReport.value = null
        bootstrapJob = viewModelScope.launch {
            val result = bootstrapManager.installFromLocalUri(
                uri = uri,
                arch = arch,
                onPhase = { _bootstrapPhase.value = it },
                onLog = { msg -> _bootstrapLogs.update { (it + msg).takeLast(200) } },
            )
            result.onSuccess { info ->
                _installInfo.value = info
                prefsRepo.saveBootstrapInfo(info)
                _snackbarMessage.value = "Imported local bootstrap (${info.arch})"
            }
        }
    }

    fun cancelBootstrap() {
        bootstrapJob?.cancel()
        bootstrapJob = null
    }

    fun verifyBootstrap() {
        viewModelScope.launch {
            val (ok, report) = bootstrapManager.verifyIntegrity()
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
                val lines = bootstrapManager.readSymlinksPreview(80)
                _symlinksPreview.value = if (lines.isEmpty()) listOf("(SYMLINKS.txt not found)") else lines
            }
        }
    }

    fun uninstallBootstrap() {
        viewModelScope.launch {
            bootstrapManager.uninstallBootstrap()
            _installInfo.value = null
            _bootstrapPhase.value = BootstrapPhase.NotInstalled
            _integrityReport.value = null
            _symlinksPreview.value = emptyList()
            _bootstrapLogs.update { it + "[INFO] Removed Termux PREFIX directory." }
            prefsRepo.saveBootstrapInfo(null)
            _snackbarMessage.value = "Bootstrap removed"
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

    override fun onCleared() {
        super.onCleared()
        _sessions.value.forEach { engine.terminateSessionProcess(it.id) }
    }
}
