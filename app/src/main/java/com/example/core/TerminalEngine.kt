package com.example.core

import com.example.model.BootstrapInstallInfo
import com.example.model.DeviceDiagnostics
import com.example.model.LineKind
import com.example.model.ShellMode
import com.example.model.TerminalLine
import com.example.ui.theme.AllTerminalSchemes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

sealed interface BuiltinResult {
    data object NotHandled : BuiltinResult
    data class Output(
        val lines: List<TerminalLine>,
        val clearScreen: Boolean = false,
        val resetShell: Boolean = false,
        val closeSession: Boolean = false,
        val openBootstrapScreen: Boolean = false,
        val setupStorage: Boolean = false,
        val switchThemeId: String? = null,
        val openUrl: String? = null,
        val clipboardGet: Boolean = false,
        val clipboardSet: String? = null,
        val toastMessage: String? = null,
        val vibrateMs: Long? = null,
    ) : BuiltinResult
}

data class ShellCommandCallbacks(
    val onAppendLine: (TerminalLine) -> Unit,
    val onReplaceLastLine: (TerminalLine) -> Unit,
    val onWorkingDirChanged: (String) -> Unit,
    val onCommandFinished: (exitCode: Int) -> Unit,
)

private sealed interface ShellTransport {
    fun isAlive(): Boolean
    fun writeText(text: String)
    fun readInto(buf: CharArray): Int
    fun resize(rows: Int, cols: Int) {}
    fun interrupt(isRunning: Boolean)
    fun destroy()
}

private class ProcessTransport(
    val process: Process,
    val stdin: BufferedWriter,
    val reader: InputStreamReader,
) : ShellTransport {
    override fun isAlive(): Boolean = try {
        process.exitValue()
        false
    } catch (_: IllegalThreadStateException) {
        true
    }

    override fun writeText(text: String) {
        stdin.write(text)
        stdin.flush()
    }

    override fun readInto(buf: CharArray): Int = reader.read(buf)

    override fun interrupt(isRunning: Boolean) {
        runCatching {
            stdin.write("\u0003")
            stdin.flush()
        }
        runCatching { process.destroy() }
    }

    override fun destroy() {
        runCatching { stdin.close() }
        runCatching { process.destroy() }
    }
}

private class NativePtyTransport(
    val masterFd: Int,
    val childPid: Int,
) : ShellTransport {
    private val byteBuf = ByteArray(4096)
    private val utf8Decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
        .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPLACE)
    private var pendingBytes = ByteArray(0)
    private val pendingChars = StringBuilder()

    // AtomicBoolean prevents concurrent destroy() double-close or recycled-PID signaling.
    // fdLock + activeIoCount ensures closePty() never runs while readPty()/writePty()/resizePty()
    // is actively using masterFd (without holding fdLock across blocking read() calls).
    private val closed = AtomicBoolean(false)
    private val fdLock = Any()
    private var fdClosed = false
    private var activeIoCount = 0

    private fun acquireFdForIo(): Boolean = synchronized(fdLock) {
        if (closed.get() || fdClosed) return false
        activeIoCount++
        true
    }

    private fun releaseFdForIo() {
        val closeNow: Boolean
        synchronized(fdLock) {
            activeIoCount--
            closeNow = closed.get() && !fdClosed && activeIoCount == 0
            if (closeNow) fdClosed = true
        }
        if (closeNow) {
            NativeTerminalBridge.closePty(masterFd)
        }
    }

    private fun tryCloseFdNow() {
        val closeNow: Boolean
        synchronized(fdLock) {
            closeNow = !fdClosed && activeIoCount == 0
            if (closeNow) fdClosed = true
        }
        if (closeNow) {
            NativeTerminalBridge.closePty(masterFd)
        }
    }

    override fun isAlive(): Boolean {
        if (closed.get()) return false
        return NativeTerminalBridge.waitForExit(childPid, noHang = true) == NativeTerminalBridge.PTY_STILL_RUNNING
    }

    override fun writeText(text: String) {
        if (!acquireFdForIo()) throw IllegalStateException("PTY closed")
        try {
            val bytes = text.toByteArray(Charsets.UTF_8)
            val written = NativeTerminalBridge.writePty(masterFd, bytes, bytes.size)
            if (written < 0) throw IllegalStateException("PTY write error $written")
        } finally {
            releaseFdForIo()
        }
    }

    override fun readInto(buf: CharArray): Int {
        if (pendingChars.isNotEmpty()) {
            val take = minOf(buf.size, pendingChars.length)
            pendingChars.getChars(0, take, buf, 0)
            pendingChars.delete(0, take)
            return take
        }
        while (true) {
            if (!acquireFdForIo()) return -1
            val n = try {
                NativeTerminalBridge.readPty(masterFd, byteBuf, byteBuf.size)
            } finally {
                releaseFdForIo()
            }
            if (n <= 0) {
                if (pendingBytes.isNotEmpty()) {
                    val tail = String(pendingBytes, Charsets.UTF_8)
                    pendingBytes = ByteArray(0)
                    val take = minOf(buf.size, tail.length)
                    tail.toCharArray(buf, 0, 0, take)
                    if (tail.length > take) pendingChars.append(tail, take, tail.length)
                    return take
                }
                return -1
            }
            val combined = if (pendingBytes.isEmpty()) {
                java.nio.ByteBuffer.wrap(byteBuf, 0, n)
            } else {
                val merged = ByteArray(pendingBytes.size + n)
                System.arraycopy(pendingBytes, 0, merged, 0, pendingBytes.size)
                System.arraycopy(byteBuf, 0, merged, pendingBytes.size, n)
                pendingBytes = ByteArray(0)
                java.nio.ByteBuffer.wrap(merged)
            }
            val out = java.nio.CharBuffer.allocate(combined.remaining() + 4)
            utf8Decoder.decode(combined, out, false)
            if (combined.hasRemaining()) {
                pendingBytes = ByteArray(combined.remaining())
                combined.get(pendingBytes)
            }
            out.flip()
            if (out.hasRemaining()) {
                val decoded = out.toString()
                val take = minOf(buf.size, decoded.length)
                decoded.toCharArray(buf, 0, 0, take)
                if (decoded.length > take) pendingChars.append(decoded, take, decoded.length)
                return take
            }
        }
    }

    override fun resize(rows: Int, cols: Int) {
        if (!acquireFdForIo()) return
        try {
            NativeTerminalBridge.resizePty(masterFd, rows, cols)
        } finally {
            releaseFdForIo()
        }
    }

    override fun interrupt(isRunning: Boolean) {
        if (!acquireFdForIo()) return
        try {
            // Send real ^C into the PTY line discipline (SIGINT to foreground group)
            val ctrlC = byteArrayOf(0x03)
            NativeTerminalBridge.writePty(masterFd, ctrlC, 1)
            if (isRunning) {
                NativeTerminalBridge.sendSignal(childPid, 2) // SIGINT
            }
        } finally {
            releaseFdForIo()
        }
    }

    private fun awaitExitBounded(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val status = NativeTerminalBridge.waitForExit(childPid, noHang = true)
            if (status != NativeTerminalBridge.PTY_STILL_RUNNING) return true
            if (System.currentTimeMillis() >= deadline) return false
            try {
                Thread.sleep(20L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
    }

    override fun destroy() {
        if (!closed.compareAndSet(false, true)) return
        // Politely terminate process group first, then escalate to SIGKILL to avoid zombies
        // and unblock any reader waiting on the master PTY slave side.
        if (NativeTerminalBridge.waitForExit(childPid, noHang = true) == NativeTerminalBridge.PTY_STILL_RUNNING) {
            NativeTerminalBridge.sendSignal(childPid, 1) // SIGHUP
            NativeTerminalBridge.sendSignal(childPid, 15) // SIGTERM
            if (!awaitExitBounded(300L)) {
                NativeTerminalBridge.sendSignal(childPid, 9) // SIGKILL
                awaitExitBounded(250L)
            }
        }
        tryCloseFdNow()
    }
}

private class InteractiveShellSession(
    val sessionId: String,
    val transport: ShellTransport,
    val isNativePty: Boolean,
    val shellBinary: String,
    @Volatile var workingDir: String,
    @Volatile var commandInFlight: Boolean = false,
    @Volatile var lastLineWasPartial: Boolean = false,
    @Volatile var lastLineId: Long = 0L,
    @Volatile var callbacks: ShellCommandCallbacks? = null,
    val ready: CompletableDeferred<Unit> = CompletableDeferred(),
)

class TerminalEngine(
    private val bootstrapManager: TermuxBootstrapManager,
    private val lineIdGenerator: AtomicLong,
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeShells = ConcurrentHashMap<String, InteractiveShellSession>()
    private val sentinelRegex = Regex("""\u001E__TP_DONE__:(\-?\d+):(.*)""")
    private val termRows = AtomicInteger(28)
    private val termCols = AtomicInteger(64)

    val builtinCommands = listOf(
        "help", "clear", "cls", "reset", "neofetch", "sysinfo", "termux-info",
        "termux-setup-bootstrap", "termux-setup-storage", "termux-open-url",
        "termux-clipboard-get", "termux-clipboard-set", "termux-toast",
        "termux-vibrate", "termux-battery-status", "pkg", "apt", "cd", "pwd",
        "export", "history", "theme", "exit", "whoami", "echo", "ls", "ll",
        "la", "cat", "python", "python3", "mkdir", "touch", "rm", "cp", "mv",
        "grep", "find", "uname", "read", "df", "env", "ps", "ping", "getprop",
        "date", "uptime", "id", "alias",
    )

    private val handledArgBuiltins = setOf(
        "theme", "termux-open-url", "termux-clipboard-set", "termux-toast", "termux-vibrate",
    )

    fun nextId(): Long = lineIdGenerator.incrementAndGet()

    fun updateTerminalSize(rows: Int, cols: Int) {
        val safeRows = rows.coerceIn(10, 200)
        val safeCols = cols.coerceIn(24, 300)
        val changed = termRows.getAndSet(safeRows) != safeRows || termCols.getAndSet(safeCols) != safeCols
        if (changed) {
            activeShells.values.forEach { it.transport.resize(safeRows, safeCols) }
        }
    }

    fun isSessionUsingNativePty(sessionId: String): Boolean =
        activeShells[sessionId]?.isNativePty == true

    fun welcomeBanner(diagnostics: DeviceDiagnostics, installInfo: BootstrapInstallInfo?): List<TerminalLine> {
        val backendTag = if (NativeTerminalBridge.isLoaded) {
            "\u001B[1;32mC11 POSIX PTY\u001B[0m"
        } else {
            "\u001B[36mInteractive Shell\u001B[0m"
        }
        val statusTag = if (installInfo != null) {
            if (installInfo.nativeExecSupported) "\u001B[32mTermux Native (${installInfo.arch})\u001B[0m"
            else "\u001B[33mPREFIX Ready (${installInfo.arch}) · /bin/sh\u001B[0m"
        } else {
            "\u001B[33mSystem Shell (/system/bin/sh)\u001B[0m"
        }

        return listOf(
            TerminalLine(nextId(), "\u001B[1;32mWelcome to Terminal Pro!\u001B[0m", LineKind.BANNER),
            TerminalLine(nextId(), "", LineKind.NORMAL),
            TerminalLine(nextId(), "Shell   : $statusTag · $backendTag", LineKind.SYSTEM),
            TerminalLine(nextId(), "Arch    : \u001B[36m${diagnostics.detectedArch.zipArch}\u001B[0m · Android ${diagnostics.androidVersion} (API ${diagnostics.apiLevel})", LineKind.SYSTEM),
            TerminalLine(nextId(), "Pkg     : \u001B[90m${diagnostics.packageName}\u001B[0m", LineKind.SYSTEM),
            TerminalLine(nextId(), "", LineKind.NORMAL),
            TerminalLine(nextId(), "Working with packages & storage:", LineKind.SYSTEM),
            TerminalLine(nextId(), " * Help     : \u001B[1;32mhelp\u001B[0m / \u001B[1;32mneofetch\u001B[0m / \u001B[1;32mtermux-info\u001B[0m", LineKind.SYSTEM),
            TerminalLine(nextId(), " * Storage  : \u001B[1;32mtermux-setup-storage\u001B[0m", LineKind.SYSTEM),
            TerminalLine(nextId(), " * Bootstrap: \u001B[1;32mtermux-setup-bootstrap\u001B[0m", LineKind.SYSTEM),
            TerminalLine(nextId(), "", LineKind.NORMAL),
        )
    }

    fun handleBuiltin(
        rawCommand: String,
        history: List<String>,
        diagnostics: DeviceDiagnostics,
        installInfo: BootstrapInstallInfo?,
    ): BuiltinResult {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return BuiltinResult.Output(emptyList())
        val tokenized = tokenizeCommandStrict(trimmed)
        if (tokenized.tokens.isEmpty()) return BuiltinResult.Output(emptyList())
        val cmd = tokenized.tokens[0]
        if (tokenized.unclosedQuote != null && cmd in handledArgBuiltins) {
            return BuiltinResult.Output(
                listOf(
                    TerminalLine(
                        nextId(),
                        "\u001B[31msyntax error: unclosed quote (${tokenized.unclosedQuote}) in '$cmd'\u001B[0m",
                        LineKind.ERROR,
                    ),
                ),
            )
        }
        val tokens = tokenized.tokens
        val args = tokens.drop(1)
        val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
        val rawArg = if (firstSpace == -1) "" else trimmed.substring(firstSpace + 1).trim()

        return when (cmd) {
            "clear", "cls" -> BuiltinResult.Output(emptyList(), clearScreen = true)

            "reset" -> BuiltinResult.Output(
                listOf(TerminalLine(nextId(), "\u001B[32m[shell session reset]\u001B[0m", LineKind.SYSTEM)),
                clearScreen = true,
                resetShell = true,
            )

            "exit", "logout" -> BuiltinResult.Output(
                listOf(TerminalLine(nextId(), "\u001B[33m[session closed]\u001B[0m", LineKind.SYSTEM)),
                closeSession = true,
            )

            "help" -> BuiltinResult.Output(
                listOf(
                    "\u001B[1;32mTerminal Pro · Interactive Shell Reference\u001B[0m",
                    "  \u001B[36mhelp\u001B[0m                     Show this command reference",
                    "  \u001B[36mneofetch\u001B[0m / \u001B[36msysinfo\u001B[0m       Device, kernel, RAM, storage & Termux status",
                    "  \u001B[36mtermux-info\u001B[0m              Show PREFIX, HOME, ABI, PTY & execution mode",
                    "  \u001B[36mtermux-setup-bootstrap\u001B[0m   Open official Termux bootstrapper installer",
                    "  \u001B[36mtermux-setup-storage\u001B[0m     Grant storage access & create ~/storage links",
                    "  \u001B[36mtermux-battery-status\u001B[0m    Print battery telemetry in JSON format",
                    "  \u001B[36mtermux-open-url <url>\u001B[0m    Open a web URL in Android browser",
                    "  \u001B[36mtermux-clipboard-get/set\u001B[0m Read or write Android clipboard",
                    "  \u001B[36mtermux-toast <msg>\u001B[0m       Display a native Android toast notification",
                    "  \u001B[36mtermux-vibrate [ms]\u001B[0m      Trigger subtle haptic vibration",
                    "  \u001B[36mpkg\u001B[0m / \u001B[36mapt\u001B[0m                Run Termux pkg/apt or inspect bootstrap status",
                    "  \u001B[36mhistory\u001B[0m                  List commands entered in this session",
                    "  \u001B[36mtheme [name]\u001B[0m             List or switch theme (${AllTerminalSchemes.joinToString { it.id }})",
                    "  \u001B[36mclear\u001B[0m / \u001B[36mcls\u001B[0m / \u001B[36mreset\u001B[0m      Clear buffer (^L) or restart shell cleanly",
                    "  \u001B[36mexit\u001B[0m                     Close current session (last restores green logo)",
                    "",
                    "\u001B[90mShortcuts: ^A Home · ^E End · ^W Del word · ^K Kill line · ^U Clear · ^P/^N History · ^C/^D/^L\u001B[0m",
                ).map { TerminalLine(nextId(), it) },
            )

            "history" -> {
                val lines = history.mapIndexed { idx, h ->
                    TerminalLine(nextId(), "\u001B[90m${(idx + 1).toString().padStart(4)}\u001B[0m  $h")
                }
                BuiltinResult.Output(if (lines.isEmpty()) listOf(TerminalLine(nextId(), "(no history yet)")) else lines)
            }

            "theme" -> {
                val requested = args.firstOrNull()?.lowercase()
                if (requested == null) {
                    val list = AllTerminalSchemes.map {
                        TerminalLine(nextId(), "  \u001B[36m${it.id.padEnd(16)}\u001B[0m ${it.name} — \u001B[90m${it.subtitle}\u001B[0m")
                    }
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[1;32mAvailable Themes:\u001B[0m")) + list +
                            listOf(TerminalLine(nextId(), "\u001B[90mUsage: theme <id>\u001B[0m")),
                    )
                } else {
                    val match = AllTerminalSchemes.find { it.id.equals(requested, ignoreCase = true) }
                    if (match != null) {
                        BuiltinResult.Output(
                            listOf(TerminalLine(nextId(), "\u001B[32mSwitched theme to ${match.name}\u001B[0m", LineKind.SYSTEM)),
                            switchThemeId = match.id,
                        )
                    } else {
                        BuiltinResult.Output(
                            listOf(TerminalLine(nextId(), "\u001B[31mUnknown theme '$requested'. Run 'theme' to list options.\u001B[0m", LineKind.ERROR)),
                        )
                    }
                }
            }

            "termux-setup-bootstrap" -> BuiltinResult.Output(
                listOf(TerminalLine(nextId(), "\u001B[36mOpening Official Termux Bootstrapper…\u001B[0m", LineKind.SYSTEM)),
                openBootstrapScreen = true,
            )

            "termux-setup-storage" -> BuiltinResult.Output(
                listOf(TerminalLine(nextId(), "\u001B[36m[STORAGE] Checking Android storage access & linking ~/storage…\u001B[0m", LineKind.SYSTEM)),
                setupStorage = true,
            )

            "termux-open-url" -> {
                if (rawArg.isEmpty()) {
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[33mUsage: termux-open-url <https://example.com>\u001B[0m", LineKind.ERROR)),
                    )
                } else {
                    val normalizedUrl = if (rawArg.startsWith("http://") || rawArg.startsWith("https://")) {
                        rawArg
                    } else {
                        "https://$rawArg"
                    }
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[32mOpening $normalizedUrl\u001B[0m", LineKind.SYSTEM)),
                        openUrl = normalizedUrl,
                    )
                }
            }

            "termux-clipboard-get" -> BuiltinResult.Output(emptyList(), clipboardGet = true)

            "termux-clipboard-set" -> {
                val value = stripSurroundingQuotes(rawArg)
                if (value.isEmpty()) {
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[33mUsage: termux-clipboard-set <text>\u001B[0m", LineKind.ERROR)),
                    )
                } else {
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[32mCopied to Android clipboard.\u001B[0m", LineKind.SYSTEM)),
                        clipboardSet = value,
                    )
                }
            }

            "termux-toast" -> {
                val msg = stripSurroundingQuotes(rawArg).ifEmpty { "Terminal Pro" }
                BuiltinResult.Output(emptyList(), toastMessage = msg)
            }

            "termux-vibrate" -> {
                val ms = args.firstOrNull()?.toLongOrNull()?.coerceIn(10L, 1000L) ?: 80L
                BuiltinResult.Output(emptyList(), vibrateMs = ms)
            }

            "termux-battery-status" -> {
                val pct = diagnostics.batteryPercent ?: -1
                val json = listOf(
                    "{",
                    "  \"percentage\": $pct,",
                    "  \"health\": \"GOOD\",",
                    "  \"device\": \"${diagnostics.manufacturer} ${diagnostics.model}\",",
                    "  \"api_level\": ${diagnostics.apiLevel}",
                    "}",
                )
                BuiltinResult.Output(json.map { TerminalLine(nextId(), it) })
            }

            "neofetch", "sysinfo" -> BuiltinResult.Output(buildNeofetch(diagnostics, installInfo))

            "termux-info" -> BuiltinResult.Output(buildTermuxInfo(diagnostics, installInfo))

            "pkg", "apt" -> {
                if (installInfo != null && installInfo.nativeExecSupported) {
                    BuiltinResult.NotHandled
                } else if (installInfo == null) {
                    BuiltinResult.Output(
                        listOf(
                            TerminalLine(nextId(), "\u001B[33mTermux bootstrapper is not installed yet.\u001B[0m", LineKind.ERROR),
                            TerminalLine(nextId(), "Run \u001B[1;32mtermux-setup-bootstrap\u001B[0m to download the official ${diagnostics.detectedArch.zipArch} archive from termux/termux-packages."),
                        ),
                    )
                } else {
                    BuiltinResult.Output(
                        listOf(
                            TerminalLine(nextId(), "\u001B[33m[Termux PREFIX Installed: ${installInfo.fileCount} files · ${installInfo.symlinkCount} symlinks]\u001B[0m", LineKind.SYSTEM),
                            TerminalLine(nextId(), "Direct execve() of PREFIX/bin/$cmd is restricted by Android W^X SELinux policy on API ${diagnostics.apiLevel} (targetSdk 37)."),
                            TerminalLine(nextId(), "Your files, HOME, PREFIX, and symlinks are ready in \u001B[36m${installInfo.prefixPath}\u001B[0m."),
                            TerminalLine(nextId(), "All standard POSIX utilities run directly in the live \u001B[32m/system/bin/sh\u001B[0m session."),
                        ),
                    )
                }
            }

            else -> BuiltinResult.NotHandled
        }
    }

    /**
     * Writes ONLY the user's command to the interactive shell's stdin — NEVER any trailing
     * sentinel line! Completion is signaled cleanly by bash `PROMPT_COMMAND` (via `--rcfile`)
     * or POSIX sh `PS1` (via `ENV`), so interactive prompts like `pkg install python` `[Y/n]`,
     * `read`, `pip`, `git`, and REPLs receive 100% pure user stdin without ever aborting.
     */
    suspend fun executeCommandInShell(
        sessionId: String,
        command: String,
        workingDir: String,
        shellMode: ShellMode,
        installInfo: BootstrapInstallInfo?,
        callbacks: ShellCommandCallbacks,
    ) = withContext(Dispatchers.IO) {
        val shell = getOrStartShell(sessionId, workingDir, shellMode, installInfo, callbacks)
        if (shell == null) {
            callbacks.onAppendLine(
                TerminalLine(nextId(), "\u001B[31mexec error: unable to start interactive shell\u001B[0m", LineKind.ERROR),
            )
            callbacks.onCommandFinished(127)
            return@withContext
        }

        // Wait for the shell's initial startup prompt hook so it never finishes our first command early
        withTimeoutOrNull(2500L) { shell.ready.await() }

        shell.callbacks = callbacks
        shell.commandInFlight = true
        shell.lastLineWasPartial = false

        val normalizedCommand = expandHomeShorthand(command)
        try {
            shell.transport.writeText("$normalizedCommand\n")
        } catch (e: Exception) {
            activeShells.remove(sessionId)
            shell.transport.destroy()
            shell.commandInFlight = false
            callbacks.onAppendLine(
                TerminalLine(nextId(), "\u001B[31m[shell pipe closed: ${e.localizedMessage ?: "resetting"}]\u001B[0m", LineKind.ERROR),
            )
            callbacks.onCommandFinished(127)
        }
    }

    /**
     * Writes raw interactive input directly to the running process's stdin (e.g., `y`, `n`, `read` replies, REPL lines).
     */
    fun sendStdinLine(sessionId: String, text: String) {
        val shell = activeShells[sessionId] ?: return
        ioScope.launch {
            try {
                shell.lastLineWasPartial = false
                shell.transport.writeText("$text\n")
            } catch (_: Exception) {
            }
        }
    }

    fun sendRawInput(sessionId: String, data: String) {
        val shell = activeShells[sessionId] ?: return
        ioScope.launch {
            try {
                shell.transport.writeText(data)
            } catch (_: Exception) {
            }
        }
    }

    fun sendCtrlD(sessionId: String) = sendRawInput(sessionId, "\u0004")

    fun sendCtrlZ(sessionId: String) = sendRawInput(sessionId, "\u001A")

    fun syncWorkingDir(sessionId: String, path: String) {
        val shell = activeShells[sessionId] ?: return
        shell.workingDir = path
        if (!shell.commandInFlight) {
            ioScope.launch {
                try {
                    val escaped = path.replace("'", "'\\''")
                    shell.transport.writeText("cd '$escaped'\n")
                } catch (_: Exception) {
                }
            }
        }
    }

    fun interruptSession(sessionId: String) {
        val shell = activeShells[sessionId] ?: return
        val cb = shell.callbacks
        val wasRunning = shell.commandInFlight
        if (shell.isNativePty) {
            // In real POSIX PTY mode, ^C interrupts the foreground command while keeping shell state alive!
            ioScope.launch { shell.transport.interrupt(wasRunning) }
            if (wasRunning) {
                cb?.onAppendLine(TerminalLine(nextId(), "\u001B[33m^C\u001B[0m", LineKind.SYSTEM))
            }
        } else {
            // Pipe fallback cannot deliver SIGINT to child group independently, so restart cleanly
            activeShells.remove(sessionId)
            shell.commandInFlight = false
            shell.transport.interrupt(wasRunning)
            if (wasRunning && cb != null) {
                cb.onAppendLine(TerminalLine(nextId(), "\u001B[33m^C\u001B[0m", LineKind.SYSTEM))
                cb.onCommandFinished(130)
            }
        }
    }

    fun terminateSessionProcess(sessionId: String) {
        val shell = activeShells.remove(sessionId) ?: return
        val cb = shell.callbacks
        val wasRunning = shell.commandInFlight
        shell.commandInFlight = false
        shell.transport.destroy()
        if (wasRunning && cb != null) {
            cb.onAppendLine(TerminalLine(nextId(), "\u001B[33m[session terminated]\u001B[0m", LineKind.SYSTEM))
            cb.onCommandFinished(130)
        }
    }

    fun restartShellOnIdle(sessionId: String) {
        activeShells.remove(sessionId)?.transport?.destroy()
    }

    private fun writeShellInitFiles(useBash: Boolean): File {
        bootstrapManager.tmpDir.mkdirs()
        val colorFlag = if (useBash) " --color=auto" else ""
        return if (useBash) {
            File(bootstrapManager.tmpDir, ".tp_bashrc").apply {
                writeText(
                    """
                    # Terminal Pro interactive bash hook (never touches stdin!)
                    [ -f "${'$'}HOME/.bashrc" ] && . "${'$'}HOME/.bashrc"
                    __tp_prompt_hook() {
                        local __tp_ec=${'$'}?
                        printf '\036__TP_DONE__:%d:%s\n' "${'$'}__tp_ec" "${'$'}PWD"
                    }
                    PROMPT_COMMAND='__tp_prompt_hook'
                    PS1=''
                    PS2=''
                    PS4=''
                    alias ls='ls$colorFlag' 2>/dev/null || true
                    alias grep='grep$colorFlag' 2>/dev/null || true
                    alias ll='ls -la$colorFlag' 2>/dev/null || true
                    alias la='ls -a$colorFlag' 2>/dev/null || true
                    """.trimIndent() + "\n",
                    Charsets.UTF_8,
                )
            }
        } else {
            File(bootstrapManager.tmpDir, ".tp_shinit").apply {
                writeText(
                    """
                    # Terminal Pro interactive POSIX sh hook (never touches stdin!)
                    PS1='${'$'}(__tp_ec=${'$'}?; printf "\036__TP_DONE__:%d:%s\n" "${'$'}__tp_ec" "${'$'}PWD")'
                    PS2=''
                    alias ll='ls -la' 2>/dev/null || true
                    alias la='ls -a' 2>/dev/null || true
                    """.trimIndent() + "\n",
                    Charsets.UTF_8,
                )
            }
        }
    }

    private fun buildEnvironmentMap(
        shellBinary: String,
        installInfo: BootstrapInstallInfo?,
        shEnvFile: File?,
    ): LinkedHashMap<String, String> {
        val env = LinkedHashMap<String, String>(System.getenv())
        val prefixPath = bootstrapManager.prefixDir.absolutePath
        env["PREFIX"] = prefixPath
        env["HOME"] = bootstrapManager.homeDir.absolutePath
        env["TMPDIR"] = bootstrapManager.tmpDir.absolutePath.also { bootstrapManager.tmpDir.mkdirs() }
        env["TERM"] = "xterm-256color"
        env["COLORTERM"] = "truecolor"
        env["CLICOLOR"] = "1"
        env["TERMUX_VERSION"] = "0.118.0"
        env["LANG"] = "en_US.UTF-8"
        env["SHELL"] = shellBinary
        env["COLUMNS"] = termCols.get().toString()
        env["LINES"] = termRows.get().toString()
        if (shEnvFile != null) {
            env["ENV"] = shEnvFile.absolutePath
        }

        val existingPath = env["PATH"] ?: "/system/bin:/system/xbin"
        val termuxBin = File(bootstrapManager.prefixDir, "bin").absolutePath
        env["PATH"] = if (installInfo?.nativeExecSupported == true) "$termuxBin:$existingPath" else "$existingPath:$termuxBin"

        if (installInfo != null) {
            if (installInfo.nativeExecSupported) {
                val termuxLib = File(bootstrapManager.prefixDir, "lib").absolutePath
                val existingLd = env["LD_LIBRARY_PATH"]
                env["LD_LIBRARY_PATH"] = if (existingLd.isNullOrBlank()) termuxLib else "$termuxLib:$existingLd"
            }
            val aptConf = File(bootstrapManager.prefixDir, "etc/apt/apt.conf")
            if (aptConf.exists()) env["APT_CONFIG"] = aptConf.absolutePath
            env["DPKG_ADMINDIR"] = File(bootstrapManager.prefixDir, "var/lib/dpkg").absolutePath
            val caCert = File(bootstrapManager.prefixDir, "etc/tls/cert.pem")
            if (caCert.exists()) {
                env["SSL_CERT_FILE"] = caCert.absolutePath
                env["CURL_CA_BUNDLE"] = caCert.absolutePath
            }
            val terminfo = File(bootstrapManager.prefixDir, "share/terminfo")
            if (terminfo.exists()) env["TERMINFO"] = terminfo.absolutePath
            val bashrc = File(bootstrapManager.homeDir, ".bashrc")
            if (bashrc.exists()) env["BASH_ENV"] = bashrc.absolutePath
        }
        return env
    }

    private fun getOrStartShell(
        sessionId: String,
        workingDir: String,
        shellMode: ShellMode,
        installInfo: BootstrapInstallInfo?,
        callbacks: ShellCommandCallbacks,
    ): InteractiveShellSession? {
        activeShells[sessionId]?.let { existing ->
            if (existing.transport.isAlive()) return existing
            activeShells.remove(sessionId)
            existing.transport.destroy()
        }

        val termuxBash = File(bootstrapManager.prefixDir, "bin/bash")
        val termuxSh = File(bootstrapManager.prefixDir, "bin/sh")
        val useTermuxShell = shellMode == ShellMode.AUTO &&
            installInfo?.nativeExecSupported == true &&
            (termuxBash.exists() || termuxSh.exists())

        val isBash = useTermuxShell && termuxBash.exists()
        val shellBinary = when {
            isBash -> termuxBash.absolutePath
            useTermuxShell && termuxSh.exists() -> termuxSh.absolutePath
            else -> "/system/bin/sh"
        }

        val initFile = writeShellInitFiles(useBash = isBash)
        val cmdList = if (isBash) {
            listOf(shellBinary, "--rcfile", initFile.absolutePath, "-i")
        } else {
            listOf(shellBinary, "-i")
        }

        val dir = File(workingDir).takeIf { it.exists() && it.isDirectory } ?: bootstrapManager.homeDir
        val envMap = buildEnvironmentMap(
            shellBinary = shellBinary,
            installInfo = installInfo,
            shEnvFile = if (isBash) null else initFile,
        )

        // Prefer real C11 POSIX PTY when libterminalpro.so is compiled in
        var transport: ShellTransport? = null
        var isNativePty = false
        if (NativeTerminalBridge.isLoaded) {
            val argv = cmdList.toTypedArray()
            val envp = envMap.entries.map { "${it.key}=${it.value}" }.toTypedArray()
            val handle = NativeTerminalBridge.spawnPty(
                cmd = shellBinary,
                cwd = dir.absolutePath,
                argv = argv,
                envp = envp,
                rows = termRows.get(),
                cols = termCols.get(),
            )
            if (handle != null) {
                transport = NativePtyTransport(handle.masterFd, handle.childPid)
                isNativePty = true
            }
        }

        if (transport == null) {
            val process = try {
                ProcessBuilder(cmdList)
                    .directory(dir)
                    .redirectErrorStream(true)
                    .apply {
                        environment().clear()
                        environment().putAll(envMap)
                    }
                    .start()
            } catch (_: Exception) {
                return null
            }
            transport = ProcessTransport(
                process = process,
                stdin = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8)),
                reader = InputStreamReader(process.inputStream, Charsets.UTF_8),
            )
        }

        val session = InteractiveShellSession(
            sessionId = sessionId,
            transport = transport,
            isNativePty = isNativePty,
            shellBinary = shellBinary,
            workingDir = dir.absolutePath,
            callbacks = callbacks,
        )
        activeShells[sessionId] = session
        startStreamReader(session)
        return session
    }

    private fun startStreamReader(shell: InteractiveShellSession) {
        ioScope.launch {
            val charBuf = CharArray(2048)
            val lineBuf = StringBuilder()

            fun isHarmlessInteractiveStartupNoise(text: String): Boolean {
                return text.contains("cannot set terminal process group") ||
                    text.contains("no job control in this shell") ||
                    text.contains("can't access tty; job control turned off")
            }

            fun flushLine(rawText: String, isPartial: Boolean) {
                val cb = shell.callbacks ?: return
                if (!isPartial) {
                    val match = sentinelRegex.find(rawText)
                    if (match != null) {
                        val exitCode = match.groupValues[1].toIntOrNull() ?: 0
                        val newPwd = match.groupValues[2].trim()
                        if (newPwd.isNotEmpty()) {
                            shell.workingDir = newPwd
                            cb.onWorkingDirChanged(newPwd)
                        }
                        val beforeMarker = rawText.substring(0, match.range.first)
                            .trimEnd('\u001E', '\r')
                        if (beforeMarker.isNotEmpty() && !isHarmlessInteractiveStartupNoise(beforeMarker)) {
                            val line = TerminalLine(
                                if (shell.lastLineWasPartial) shell.lastLineId else nextId(),
                                beforeMarker,
                                LineKind.NORMAL,
                            )
                            if (shell.lastLineWasPartial) cb.onReplaceLastLine(line) else cb.onAppendLine(line)
                        }
                        shell.lastLineWasPartial = false
                        if (!shell.ready.isCompleted) {
                            shell.ready.complete(Unit)
                            return
                        }
                        if (shell.commandInFlight) {
                            shell.commandInFlight = false
                            cb.onCommandFinished(exitCode)
                        }
                        return
                    }
                }

                if (rawText.isEmpty() && isPartial) return
                if (isHarmlessInteractiveStartupNoise(rawText)) return

                val cleaned = rawText.replace("\u001E", "")
                if (shell.lastLineWasPartial) {
                    val updated = TerminalLine(shell.lastLineId, cleaned, LineKind.NORMAL)
                    cb.onReplaceLastLine(updated)
                } else {
                    val id = nextId()
                    shell.lastLineId = id
                    cb.onAppendLine(TerminalLine(id, cleaned, LineKind.NORMAL))
                }
                shell.lastLineWasPartial = isPartial
            }

            try {
                while (true) {
                    val count = shell.transport.readInto(charBuf)
                    if (count <= 0) break
                    for (i in 0 until count) {
                        when (val ch = charBuf[i]) {
                            '\r' -> {
                                if (lineBuf.isNotEmpty()) {
                                    flushLine(lineBuf.toString(), isPartial = true)
                                    lineBuf.clear()
                                }
                            }
                            '\n' -> {
                                flushLine(lineBuf.toString(), isPartial = false)
                                lineBuf.clear()
                            }
                            '\b' -> {
                                if (lineBuf.isNotEmpty()) {
                                    lineBuf.deleteCharAt(lineBuf.lastIndex)
                                }
                            }
                            else -> lineBuf.append(ch)
                        }
                    }
                    if (lineBuf.isNotEmpty()) {
                        val partial = lineBuf.toString()
                        if (!partial.contains("__TP_DONE__") && !partial.contains("\u001E")) {
                            flushLine(partial, isPartial = true)
                        }
                    }
                }
            } catch (_: Exception) {
                // Process destroyed or stream closed
            } finally {
                if (!shell.ready.isCompleted) shell.ready.complete(Unit)
                shell.transport.destroy()
                if (activeShells[shell.sessionId] === shell) {
                    activeShells.remove(shell.sessionId)
                    if (shell.commandInFlight) {
                        shell.commandInFlight = false
                        shell.callbacks?.onCommandFinished(0)
                    }
                }
            }
        }
    }

    /**
     * Quote-aware tilde expansion: expands leading `~` and `~/...` outside single/double quotes
     * while preserving literal `~` inside `'~'` or `"~"`.
     */
    private fun expandHomeShorthand(cmd: String): String {
        val home = bootstrapManager.homeDir.absolutePath
        val out = StringBuilder(cmd.length + 16)
        var inSingle = false
        var inDouble = false
        var escaped = false
        var i = 0
        while (i < cmd.length) {
            val ch = cmd[i]
            if (escaped) {
                out.append(ch)
                escaped = false
                i++
                continue
            }
            if (ch == '\\' && !inSingle) {
                out.append(ch)
                escaped = true
                i++
                continue
            }
            if (ch == '\'' && !inDouble) {
                inSingle = !inSingle
                out.append(ch)
                i++
                continue
            }
            if (ch == '"' && !inSingle) {
                inDouble = !inDouble
                out.append(ch)
                i++
                continue
            }
            if (ch == '~' && !inSingle && !inDouble) {
                val prevOk = i == 0 || cmd[i - 1].isWhitespace() || cmd[i - 1] == '=' || cmd[i - 1] == ':'
                val nextOk = i + 1 == cmd.length || cmd[i + 1] == '/' || cmd[i + 1].isWhitespace()
                if (prevOk && nextOk) {
                    out.append(home)
                    i++
                    continue
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun stripSurroundingQuotes(s: String): String {
        if (s.length >= 2 && ((s.startsWith('"') && s.endsWith('"')) || (s.startsWith('\'') && s.endsWith('\'')))) {
            return s.substring(1, s.lastIndex)
        }
        return s
    }

    data class TokenizeResult(
        val tokens: List<String>,
        val unclosedQuote: Char? = null,
    )

    /**
     * Quote-aware POSIX command tokenizer honoring single quotes, double quotes,
     * POSIX double-quote backslash rules (`$`, `` ` ``, `"`, `\`, `\n`), trailing backslashes,
     * and reporting any unclosed quote cleanly.
     */
    fun tokenizeCommandStrict(input: String): TokenizeResult {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var escaped = false
        var hasToken = false
        for (ch in input) {
            when {
                escaped -> {
                    if (inDouble) {
                        when (ch) {
                            '$', '`', '"', '\\' -> current.append(ch)
                            '\n' -> {
                                // Line continuation inside double quotes: omit both \ and newline
                            }
                            else -> current.append('\\').append(ch)
                        }
                    } else {
                        if (ch != '\n') {
                            current.append(ch)
                        }
                    }
                    hasToken = true
                    escaped = false
                }
                ch == '\\' && !inSingle -> {
                    escaped = true
                    hasToken = true
                }
                ch == '\'' && !inDouble -> {
                    inSingle = !inSingle
                    hasToken = true
                }
                ch == '"' && !inSingle -> {
                    inDouble = !inDouble
                    hasToken = true
                }
                ch.isWhitespace() && !inSingle && !inDouble -> {
                    if (hasToken) {
                        tokens.add(current.toString())
                        current.setLength(0)
                        hasToken = false
                    }
                }
                else -> {
                    current.append(ch)
                    hasToken = true
                }
            }
        }
        if (escaped) {
            // Preserve literal trailing backslash instead of silently dropping it
            current.append('\\')
            hasToken = true
        }
        if (hasToken) tokens.add(current.toString())
        val unclosed = when {
            inSingle -> '\''
            inDouble -> '"'
            else -> null
        }
        return TokenizeResult(tokens = tokens, unclosedQuote = unclosed)
    }

    /**
     * Quote-aware command tokenizer returning the parsed token list.
     */
    fun tokenizeCommand(input: String): List<String> = tokenizeCommandStrict(input).tokens

    /**
     * Returns the start index in [input] of the trailing argument token, respecting quotes.
     */
    fun findLastTokenStart(input: String): Int {
        var inSingle = false
        var inDouble = false
        var escaped = false
        var tokenStart = 0
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                escaped -> escaped = false
                ch == '\\' && !inSingle -> escaped = true
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch.isWhitespace() && !inSingle && !inDouble -> tokenStart = i + 1
            }
            i++
        }
        return tokenStart
    }

    fun completeInput(input: String, workingDir: String): List<String> {
        if (input.isBlank()) return emptyList()
        val tokenStart = findLastTokenStart(input)
        val rawLast = input.substring(tokenStart)
        val isQuoted = rawLast.startsWith("\"") || rawLast.startsWith("'")
        val quoteChar = if (isQuoted) rawLast[0] else null
        val lastToken = rawLast.removePrefix("\"").removePrefix("'")
        if (lastToken.isEmpty()) return emptyList()

        val matches = if (tokenStart == 0 && !lastToken.contains("/") && !isQuoted) {
            val builtinMatches = builtinCommands.filter {
                it.startsWith(lastToken, ignoreCase = true) && it != lastToken
            }
            val dirMatches = completePathToken(lastToken, workingDir)
            (builtinMatches + dirMatches).distinct().take(10)
        } else {
            completePathToken(lastToken, workingDir)
        }

        return matches.map { candidate ->
            when {
                quoteChar != null -> "$quoteChar$candidate"
                candidate.contains(' ') -> "\"$candidate\""
                else -> candidate
            }
        }
    }

    private fun completePathToken(lastToken: String, workingDir: String): List<String> {
        val baseDir: File
        val prefix: String
        val dirPrefix: String
        if (lastToken.contains("/")) {
            val slashIdx = lastToken.lastIndexOf("/")
            dirPrefix = lastToken.substring(0, slashIdx + 1)
            prefix = lastToken.substring(slashIdx + 1)
            baseDir = resolvePath(dirPrefix, workingDir)
        } else {
            dirPrefix = ""
            baseDir = File(workingDir)
            prefix = lastToken
        }
        if (!baseDir.exists() || !baseDir.isDirectory) return emptyList()
        return baseDir.listFiles()
            ?.filter { it.name.startsWith(prefix, ignoreCase = true) }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.take(10)
            ?.map { file ->
                dirPrefix + file.name + if (file.isDirectory) "/" else ""
            }
            ?: emptyList()
    }

    private fun resolvePath(path: String, workingDir: String): File {
        return when {
            path == "~" -> bootstrapManager.homeDir
            path.startsWith("~/") -> File(bootstrapManager.homeDir, path.removePrefix("~/"))
            path.startsWith("/") -> File(path)
            else -> File(workingDir, path)
        }
    }

    private fun buildNeofetch(d: DeviceDiagnostics, info: BootstrapInstallInfo?): List<TerminalLine> {
        val ramUsed = (d.totalRamMb - d.availRamMb).coerceAtLeast(0L)
        val storageUsed = (d.totalStorageMb - d.freeStorageMb).coerceAtLeast(0L)
        val bsLabel = when {
            info == null -> "\u001B[33mNot installed\u001B[0m"
            info.nativeExecSupported -> "\u001B[32m${info.arch} (native exec)\u001B[0m"
            else -> "\u001B[36m${info.arch} (${info.fileCount} files · /bin/sh)\u001B[0m"
        }
        val rows = listOf(
            "\u001B[1;32m   ┌──────────┐\u001B[0m   \u001B[1;32mu0\u001B[0m@\u001B[1;36m${d.model.replace(" ", "-").lowercase()}\u001B[0m",
            "\u001B[1;32m   │  > _     │\u001B[0m   ────────────────────────",
            "\u001B[1;32m   │          │\u001B[0m   \u001B[1;32mOS:\u001B[0m Android ${d.androidVersion} (API ${d.apiLevel})",
            "\u001B[1;32m   └──────────┘\u001B[0m   \u001B[1;32mHost:\u001B[0m ${d.manufacturer} ${d.model}",
            "                  \u001B[1;32mKernel:\u001B[0m ${d.kernelVersion}",
            "                  \u001B[1;32mArch:\u001B[0m ${d.detectedArch.zipArch} (${d.supportedAbis.joinToString(", ")})",
            "                  \u001B[1;32mPTY:\u001B[0m ${if (NativeTerminalBridge.isLoaded) "C11 POSIX PTY (${termCols.get()}x${termRows.get()})" else "JVM Pipe (${termCols.get()}x${termRows.get()})"}",
            "                  \u001B[1;32mCPU:\u001B[0m ${d.cpuCores} cores",
            "                  \u001B[1;32mMemory:\u001B[0m ${ramUsed} MiB / ${d.totalRamMb} MiB",
            "                  \u001B[1;32mStorage:\u001B[0m ${storageUsed} MiB / ${d.totalStorageMb} MiB",
            "                  \u001B[1;32mBattery:\u001B[0m ${d.batteryPercent?.let { "$it%" } ?: "N/A"}",
            "                  \u001B[1;32mTermux:\u001B[0m $bsLabel",
            "                  \u001B[1;32mPackage:\u001B[0m ${d.packageName}",
            "",
            "                  \u001B[40m   \u001B[41m   \u001B[42m   \u001B[43m   \u001B[44m   \u001B[45m   \u001B[46m   \u001B[47m   \u001B[0m",
        )
        return rows.map { TerminalLine(nextId(), it) }
    }

    private fun buildTermuxInfo(d: DeviceDiagnostics, info: BootstrapInstallInfo?): List<TerminalLine> {
        return buildList {
            add("\u001B[1;32mTerminal Pro · Termux Environment Info\u001B[0m")
            add("Package name : ${d.packageName}")
            add("TERMUX_APP   : Terminal Pro v1.0")
            add("Shell Engine : ${if (NativeTerminalBridge.isLoaded) "C11 POSIX PTY (live isatty)" else "Persistent Interactive (stdin/stdout)"}")
            add("Native Core  : ${NativeTerminalBridge.engineLabel()}")
            add("Grid Size    : ${termCols.get()} cols × ${termRows.get()} rows")
            add("PREFIX       : ${d.prefixPath}")
            add("HOME         : ${d.homePath}")
            add("TMPDIR       : ${d.prefixPath}/tmp")
            add("Device ABI   : ${d.supportedAbis.joinToString(", ")}")
            add("Termux Arch  : ${d.detectedArch.zipArch}")
            add("Android      : ${d.androidVersion} (SDK ${d.apiLevel})")
            add("Kernel       : ${d.kernelVersion}")
            if (info != null) {
                add("Bootstrap    : \u001B[32mInstalled\u001B[0m (${info.arch})")
                add("Files/Links  : ${info.fileCount} files · ${info.symlinkCount} symlinks")
                add("SHA-256      : ${info.sha256.take(32)}…")
                add("Native exec  : ${if (info.nativeExecSupported) "\u001B[32mYES\u001B[0m" else "\u001B[33mNO (using /system/bin/sh fallback)\u001B[0m"}")
            } else {
                add("Bootstrap    : \u001B[33mNot Installed\u001B[0m — run termux-setup-bootstrap")
            }
        }.map { TerminalLine(nextId(), it) }
    }
}
