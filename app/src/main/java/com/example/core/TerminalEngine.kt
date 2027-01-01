package com.example.core

import com.example.model.BootstrapInstallInfo
import com.example.model.DeviceDiagnostics
import com.example.model.LineKind
import com.example.model.ShellMode
import com.example.model.TerminalLine
import com.example.ui.theme.AllTerminalSchemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

sealed interface BuiltinResult {
    data object NotHandled : BuiltinResult
    data class Output(
        val lines: List<TerminalLine>,
        val newWorkingDir: String? = null,
        val newEnv: Map<String, String>? = null,
        val clearScreen: Boolean = false,
        val closeSession: Boolean = false,
        val openBootstrapScreen: Boolean = false,
        val setupStorage: Boolean = false,
        val switchThemeId: String? = null,
    ) : BuiltinResult
}

class TerminalEngine(
    private val bootstrapManager: TermuxBootstrapManager,
    private val lineIdGenerator: AtomicLong,
) {
    private val activeProcesses = ConcurrentHashMap<String, Process>()

    val builtinCommands = listOf(
        "help", "clear", "cls", "neofetch", "sysinfo", "termux-info",
        "termux-setup-bootstrap", "termux-setup-storage", "pkg", "apt", "cd", "pwd", "export",
        "history", "theme", "exit", "whoami", "echo", "ls", "cat",
        "mkdir", "touch", "rm", "cp", "mv", "grep", "find", "uname",
        "df", "env", "ps", "ping", "getprop", "date", "uptime", "id",
    )

    fun nextId(): Long = lineIdGenerator.incrementAndGet()

    fun welcomeBanner(diagnostics: DeviceDiagnostics, installInfo: BootstrapInstallInfo?): List<TerminalLine> {
        val statusTag = if (installInfo != null) {
            if (installInfo.nativeExecSupported) "\u001B[32mTermux Native (${installInfo.arch})\u001B[0m"
            else "\u001B[33mPREFIX Ready (${installInfo.arch}) · /bin/sh\u001B[0m"
        } else {
            "\u001B[33mSystem Shell (/system/bin/sh)\u001B[0m"
        }

        return listOf(
            TerminalLine(nextId(), "\u001B[1;32m╔══════════════════════════════════════╗\u001B[0m", LineKind.BANNER),
            TerminalLine(nextId(), "\u001B[1;32m║   \u001B[1;97m>_\u001B[1;32m  TERMINAL PRO  v1.0             ║\u001B[0m", LineKind.BANNER),
            TerminalLine(nextId(), "\u001B[1;32m║   \u001B[0;37mOfficial Termux Bootstrap Engine\u001B[1;32m   ║\u001B[0m", LineKind.BANNER),
            TerminalLine(nextId(), "\u001B[1;32m╚══════════════════════════════════════╝\u001B[0m", LineKind.BANNER),
            TerminalLine(nextId(), "Shell : $statusTag", LineKind.SYSTEM),
            TerminalLine(nextId(), "Arch  : \u001B[36m${diagnostics.detectedArch.zipArch}\u001B[0m (${diagnostics.supportedAbis.firstOrNull() ?: "unknown"}) · Android ${diagnostics.androidVersion} (API ${diagnostics.apiLevel})", LineKind.SYSTEM),
            TerminalLine(nextId(), "Pkg   : \u001B[90m${diagnostics.packageName}\u001B[0m", LineKind.SYSTEM),
            TerminalLine(nextId(), "Type \u001B[1;32mhelp\u001B[0m, \u001B[1;32mtermux-setup-storage\u001B[0m, or \u001B[1;32mtermux-setup-bootstrap\u001B[0m.", LineKind.SYSTEM),
            TerminalLine(nextId(), "", LineKind.NORMAL),
        )
    }

    fun handleBuiltin(
        rawCommand: String,
        workingDir: String,
        history: List<String>,
        envOverrides: Map<String, String>,
        diagnostics: DeviceDiagnostics,
        installInfo: BootstrapInstallInfo?,
    ): BuiltinResult {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return BuiltinResult.Output(emptyList())
        val tokens = trimmed.split(Regex("\\s+"))
        val cmd = tokens[0]
        val args = tokens.drop(1)

        return when (cmd) {
            "clear", "cls" -> BuiltinResult.Output(emptyList(), clearScreen = true)

            "exit", "logout" -> BuiltinResult.Output(
                listOf(TerminalLine(nextId(), "\u001B[33m[session closed]\u001B[0m", LineKind.SYSTEM)),
                closeSession = true,
            )

            "help" -> BuiltinResult.Output(
                listOf(
                    "\u001B[1;32mTerminal Pro Built-in Commands\u001B[0m",
                    "  \u001B[36mhelp\u001B[0m                     Show this command reference",
                    "  \u001B[36mneofetch\u001B[0m / \u001B[36msysinfo\u001B[0m       Device, kernel, RAM, storage & Termux status",
                    "  \u001B[36mtermux-info\u001B[0m              Show PREFIX, HOME, ABI & execution mode",
                    "  \u001B[36mtermux-setup-bootstrap\u001B[0m   Open official Termux bootstrapper installer",
                    "  \u001B[36mtermux-setup-storage\u001B[0m     Grant storage access & create ~/storage links",
                    "  \u001B[36mpkg\u001B[0m / \u001B[36mapt\u001B[0m                Run Termux pkg/apt or inspect bootstrap status",
                    "  \u001B[36mcd <dir>\u001B[0m                 Change current working directory",
                    "  \u001B[36mpwd\u001B[0m                      Print working directory",
                    "  \u001B[36mexport KEY=VAL\u001B[0m           Set environment variable in this session",
                    "  \u001B[36mhistory\u001B[0m                  List commands entered in this session",
                    "  \u001B[36mtheme [name]\u001B[0m             List or switch theme (${AllTerminalSchemes.joinToString { it.id }})",
                    "  \u001B[36mclear\u001B[0m / \u001B[36mcls\u001B[0m              Clear terminal buffer",
                    "  \u001B[36mexit\u001B[0m                     Close current terminal session",
                    "",
                    "\u001B[90mAll other POSIX commands (ls, cat, uname, grep, ping, df, getprop, …) run directly in the live shell.\u001B[0m",
                ).map { TerminalLine(nextId(), it) },
            )

            "pwd" -> BuiltinResult.Output(listOf(TerminalLine(nextId(), workingDir)))

            "cd" -> {
                val targetArg = args.firstOrNull() ?: bootstrapManager.homeDir.absolutePath
                val resolved = resolvePath(targetArg, workingDir)
                if (resolved.exists() && resolved.isDirectory) {
                    BuiltinResult.Output(emptyList(), newWorkingDir = resolved.canonicalPath)
                } else {
                    BuiltinResult.Output(
                        listOf(TerminalLine(nextId(), "\u001B[31mcd: $targetArg: No such directory\u001B[0m", LineKind.ERROR)),
                    )
                }
            }

            "export" -> {
                if (args.isEmpty()) return BuiltinResult.NotHandled
                val updated = envOverrides.toMutableMap()
                val outLines = mutableListOf<TerminalLine>()
                args.forEach { arg ->
                    val eqIdx = arg.indexOf('=')
                    if (eqIdx > 0) {
                        val key = arg.substring(0, eqIdx)
                        val value = arg.substring(eqIdx + 1).trim('"', '\'')
                        updated[key] = value
                    } else {
                        outLines.add(TerminalLine(nextId(), "\u001B[33mexport: use KEY=VALUE syntax\u001B[0m"))
                    }
                }
                BuiltinResult.Output(outLines, newEnv = updated)
            }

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
                            TerminalLine(nextId(), "All standard POSIX utilities continue to execute via \u001B[32m/system/bin/sh\u001B[0m."),
                        ),
                    )
                }
            }

            else -> BuiltinResult.NotHandled
        }
    }

    suspend fun executeShellCommand(
        sessionId: String,
        command: String,
        workingDir: String,
        envOverrides: Map<String, String>,
        shellMode: ShellMode,
        installInfo: BootstrapInstallInfo?,
        onLine: (TerminalLine) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val termuxBash = File(bootstrapManager.prefixDir, "bin/bash")
        val termuxSh = File(bootstrapManager.prefixDir, "bin/sh")
        val useTermuxShell = shellMode == ShellMode.AUTO &&
            installInfo?.nativeExecSupported == true &&
            (termuxBash.exists() || termuxSh.exists())

        val shellBinary = when {
            useTermuxShell && termuxBash.exists() -> termuxBash.absolutePath
            useTermuxShell && termuxSh.exists() -> termuxSh.absolutePath
            else -> "/system/bin/sh"
        }

        val dir = File(workingDir).takeIf { it.exists() && it.isDirectory } ?: bootstrapManager.homeDir
        val pb = ProcessBuilder(shellBinary, "-c", command)
            .directory(dir)
            .redirectErrorStream(true)

        val env = pb.environment()
        val prefixPath = bootstrapManager.prefixDir.absolutePath
        env["PREFIX"] = prefixPath
        env["HOME"] = bootstrapManager.homeDir.absolutePath
        env["TMPDIR"] = bootstrapManager.tmpDir.absolutePath.also { bootstrapManager.tmpDir.mkdirs() }
        env["TERM"] = "xterm-256color"
        env["LANG"] = "en_US.UTF-8"
        env["SHELL"] = shellBinary
        val existingPath = env["PATH"] ?: "/system/bin:/system/xbin"
        val termuxBin = File(bootstrapManager.prefixDir, "bin").absolutePath
        env["PATH"] = if (installInfo?.nativeExecSupported == true) "$termuxBin:$existingPath" else "$existingPath:$termuxBin"
        if (installInfo != null) {
            env["LD_LIBRARY_PATH"] = File(bootstrapManager.prefixDir, "lib").absolutePath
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
        envOverrides.forEach { (k, v) -> env[k] = v }

        val process = try {
            pb.start()
        } catch (e: Exception) {
            onLine(TerminalLine(nextId(), "\u001B[31mexec error: ${e.localizedMessage ?: "unable to start shell"}\u001B[0m", LineKind.ERROR))
            return@withContext 127
        }

        activeProcesses[sessionId] = process
        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var lineCount = 0
                while (true) {
                    val line = reader.readLine() ?: break
                    onLine(TerminalLine(nextId(), line, LineKind.NORMAL))
                    lineCount++
                    if (lineCount > 2500) {
                        onLine(TerminalLine(nextId(), "\u001B[33m[output truncated at 2500 lines]\u001B[0m", LineKind.SYSTEM))
                        process.destroy()
                        break
                    }
                }
            }
            process.waitFor()
        } catch (e: Exception) {
            onLine(TerminalLine(nextId(), "\u001B[33m^C [interrupted]\u001B[0m", LineKind.SYSTEM))
            130
        } finally {
            activeProcesses.remove(sessionId)
        }
    }

    fun terminateSessionProcess(sessionId: String) {
        activeProcesses[sessionId]?.let { process ->
            try {
                process.destroy()
            } catch (_: Throwable) {
            }
        }
    }

    fun completeInput(input: String, workingDir: String): List<String> {
        if (input.isBlank()) return emptyList()
        val parts = input.split(" ")
        val lastToken = parts.last()
        if (parts.size == 1 && !lastToken.contains("/")) {
            return builtinCommands.filter { it.startsWith(lastToken, ignoreCase = true) && it != lastToken }.take(8)
        }
        val baseDir: File
        val prefix: String
        if (lastToken.contains("/")) {
            val slashIdx = lastToken.lastIndexOf("/")
            val dirPart = lastToken.substring(0, slashIdx + 1)
            prefix = lastToken.substring(slashIdx + 1)
            baseDir = resolvePath(dirPart, workingDir)
        } else {
            baseDir = File(workingDir)
            prefix = lastToken
        }
        if (!baseDir.exists() || !baseDir.isDirectory) return emptyList()
        return baseDir.listFiles()
            ?.filter { it.name.startsWith(prefix, ignoreCase = true) }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.take(8)
            ?.map { file ->
                val dirPrefix = if (lastToken.contains("/")) lastToken.substring(0, lastToken.lastIndexOf("/") + 1) else ""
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
