package com.example.model

enum class AppScreen {
    TERMINAL,
    FILES,
    BOOTSTRAP,
    SNIPPETS,
    SETTINGS,
    ABOUT,
}

enum class CursorStyle(val label: String) {
    BLOCK("Block"),
    UNDERLINE("Underline"),
    BAR("Bar"),
}

enum class ShellMode(val label: String, val description: String) {
    AUTO("Auto (Termux / System)", "Uses Termux bash when executable, else Android /system/bin/sh"),
    SYSTEM("System /bin/sh", "Always run built-in Android POSIX shell with PREFIX env vars"),
}

enum class TermuxArch(
    val zipArch: String,
    val label: String,
    val abiMatch: String,
    val approxSizeMb: String,
) {
    AARCH64("aarch64", "ARM64 (aarch64)", "arm64-v8a", "~26 MB"),
    ARM("arm", "ARMv7 (arm)", "armeabi-v7a", "~24 MB"),
    X86_64("x86_64", "x86_64 (64-bit)", "x86_64", "~27 MB"),
    I686("i686", "i686 (32-bit x86)", "x86", "~25 MB"),
}

enum class LineKind {
    NORMAL,
    COMMAND,
    ERROR,
    SYSTEM,
    BANNER,
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: LineKind = LineKind.NORMAL,
)

data class TerminalSession(
    val id: String,
    val title: String,
    val workingDir: String,
    val lines: List<TerminalLine> = emptyList(),
    val commandHistory: List<String> = emptyList(),
    val isRunning: Boolean = false,
    val activeCommand: String? = null,
    val startedAtEpochMs: Long = 0L,
    val envOverrides: Map<String, String> = emptyMap(),
)

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val isSymlink: Boolean,
    val symlinkTarget: String? = null,
    val isExecutable: Boolean = false,
    val sizeBytes: Long = 0L,
    val lastModifiedMs: Long = 0L,
)

sealed interface BootstrapPhase {
    data object NotInstalled : BootstrapPhase
    data class Downloading(
        val arch: TermuxArch,
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long?,
        val sourceUrl: String,
    ) : BootstrapPhase

    data class Extracting(
        val arch: TermuxArch,
        val filesExtracted: Int,
        val bytesProcessed: Long,
        val totalZipBytes: Long,
        val currentEntry: String,
    ) : BootstrapPhase

    data class Linking(
        val arch: TermuxArch,
        val symlinksCreated: Int,
        val totalSymlinks: Int,
        val currentLink: String = "",
    ) : BootstrapPhase

    data class Configuring(
        val arch: TermuxArch,
        val message: String,
    ) : BootstrapPhase

    data class Installed(
        val info: BootstrapInstallInfo,
    ) : BootstrapPhase

    data class Failed(
        val reason: String,
        val recoverable: Boolean = true,
    ) : BootstrapPhase
}

data class BootstrapInstallInfo(
    val arch: String,
    val fileCount: Int,
    val symlinkCount: Int,
    val sha256: String,
    val sizeBytes: Long,
    val installedAtEpochMs: Long,
    val source: String,
    val nativeExecSupported: Boolean,
    val prefixPath: String,
)

data class SnippetItem(
    val id: String,
    val title: String,
    val command: String,
    val description: String,
    val category: String,
    val isCustom: Boolean = false,
)

data class TerminalPreferencesState(
    val themeId: String = "phosphor",
    val fontSizeSp: Float = 13f,
    val cursorStyle: CursorStyle = CursorStyle.BLOCK,
    val lineWrap: Boolean = true,
    val showExtraKeys: Boolean = true,
    val showStatusStrip: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val shellMode: ShellMode = ShellMode.AUTO,
    val bootstrapMirrorBaseUrl: String = DEFAULT_TERMUX_MIRROR,
) {
    companion object {
        const val DEFAULT_TERMUX_MIRROR =
            "https://github.com/termux/termux-packages/releases/latest/download/"
    }
}

data class DeviceDiagnostics(
    val model: String,
    val manufacturer: String,
    val androidVersion: String,
    val apiLevel: Int,
    val kernelVersion: String,
    val supportedAbis: List<String>,
    val detectedArch: TermuxArch,
    val cpuCores: Int,
    val totalRamMb: Long,
    val availRamMb: Long,
    val freeStorageMb: Long,
    val totalStorageMb: Long,
    val batteryPercent: Int?,
    val packageName: String,
    val prefixPath: String,
    val homePath: String,
    val selinuxExecNote: String,
)
