package com.example.core

import android.os.ParcelFileDescriptor

data class PtyProcessHandle(
    val masterFd: Int,
    val childPid: Int,
)

/**
 * Safe JNI bridge into `libterminalpro.so` (C11 POSIX PTY + C++17 ANSI/Prefix Core).
 *
 * When the APK is compiled with Android NDK + CMake (automatically enabled in GitHub Actions
 * or locally with `-PenableNativeBuild=true`), [isLoaded] is `true` and native C/C++ calls
 * drive true Linux POSIX PTY sessions, window resizing (TIOCSWINSZ), signal delivery,
 * fast ANSI stripping, and legacy Termux prefix scanning.
 * On JVM-only preview builds without NDK, callers fall back cleanly to the Kotlin engine.
 */
object NativeTerminalBridge {

    /** Returned by [waitForExit] when `noHang = true` and the child process is still running. */
    const val PTY_STILL_RUNNING: Int = -10000

    /** Returned by [waitForExit] when the native library is unloaded or parameters are invalid. */
    const val PTY_WAIT_ERROR: Int = -10001

    val isLoaded: Boolean = try {
        System.loadLibrary("terminalpro")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    fun engineLabel(): String = if (isLoaded) {
        runCatching { nativeEngineVersion() }.getOrElse { "libterminalpro.so (C11/C++17)" }
    } else {
        "JVM Interactive Shell (compile with NDK for C/C++ PTY)"
    }

    fun stripAnsi(input: String): String {
        if (!isLoaded || input.isEmpty()) return AnsiParser.stripAnsi(input)
        return runCatching { nativeStripAnsi(input) }.getOrElse { AnsiParser.stripAnsi(input) }
    }

    fun hasLegacyTermuxPrefix(input: String): Boolean {
        if (!isLoaded || input.isEmpty()) {
            return input.contains("/data/data/com.termux/files/") ||
                input.contains("/data/user/0/com.termux/files/")
        }
        return runCatching { nativeHasLegacyTermuxPrefix(input) }.getOrElse {
            input.contains("/data/data/com.termux/files/") ||
                input.contains("/data/user/0/com.termux/files/")
        }
    }

    fun spawnPty(
        cmd: String,
        cwd: String?,
        argv: Array<String>,
        envp: Array<String>?,
        rows: Int = 24,
        cols: Int = 80,
    ): PtyProcessHandle? {
        if (!isLoaded) return null
        val pair = runCatching { nativeSpawnPty(cmd, cwd, argv, envp, rows, cols) }.getOrNull()
            ?: return null
        if (pair.size < 2) return null
        val fd = pair[0]
        val pid = pair[1]
        if (fd < 0 || pid <= 0) {
            if (fd >= 0) {
                closePty(fd)
            }
            return null
        }
        return PtyProcessHandle(masterFd = fd, childPid = pid)
    }

    fun readPty(masterFd: Int, buffer: ByteArray, maxLen: Int = buffer.size): Int {
        if (!isLoaded || masterFd < 0 || maxLen <= 0) return -1
        return runCatching { nativeReadPty(masterFd, buffer, maxLen) }.getOrDefault(-1)
    }

    fun writePty(masterFd: Int, data: ByteArray, len: Int = data.size): Int {
        if (!isLoaded || masterFd < 0 || len < 0) return -1
        return runCatching { nativeWritePty(masterFd, data, len) }.getOrDefault(-1)
    }

    fun resizePty(masterFd: Int, rows: Int, cols: Int): Int {
        if (!isLoaded || masterFd < 0) return -1
        return runCatching { nativeResizePty(masterFd, rows, cols) }.getOrDefault(-1)
    }

    fun setPtyEcho(masterFd: Int, enabled: Boolean): Int {
        if (!isLoaded || masterFd < 0) return -1
        return runCatching { nativeSetPtyEcho(masterFd, enabled) }.getOrDefault(-1)
    }

    fun sendSignal(childPid: Int, sig: Int): Int {
        if (!isLoaded || childPid <= 0) return -1
        return runCatching { nativeSendSignal(childPid, sig) }.getOrDefault(-1)
    }

    /**
     * Waits for child process exit. Returns exit status (`>= 0`), [PTY_STILL_RUNNING]
     * when `noHang = true` and the process is alive, a negative `-errno` on OS error,
     * or [PTY_WAIT_ERROR] when the native library is unavailable or `childPid <= 0`.
     */
    fun waitForExit(childPid: Int, noHang: Boolean = false): Int {
        if (!isLoaded || childPid <= 0) return PTY_WAIT_ERROR
        return runCatching { nativeWaitForExit(childPid, noHang) }.getOrDefault(PTY_WAIT_ERROR)
    }

    /**
     * Duplicates [masterFd] into a caller-owned [ParcelFileDescriptor] without taking
     * ownership of the original descriptor, preventing GC double-close / use-after-close bugs.
     */
    fun dupMasterFd(masterFd: Int): ParcelFileDescriptor? {
        if (masterFd < 0) return null
        return runCatching { ParcelFileDescriptor.fromFd(masterFd) }.getOrNull()
    }

    fun closePty(masterFd: Int): Int {
        if (!isLoaded || masterFd < 0) return 0
        return runCatching { nativeClosePty(masterFd) }.getOrDefault(0)
    }

    private external fun nativeEngineVersion(): String
    private external fun nativeStripAnsi(input: String): String
    private external fun nativeHasLegacyTermuxPrefix(input: String): Boolean
    private external fun nativeSpawnPty(
        cmd: String,
        cwd: String?,
        argv: Array<String>,
        envp: Array<String>?,
        rows: Int,
        cols: Int,
    ): IntArray
    private external fun nativeReadPty(masterFd: Int, buffer: ByteArray, maxLen: Int): Int
    private external fun nativeWritePty(masterFd: Int, data: ByteArray, len: Int): Int
    private external fun nativeResizePty(masterFd: Int, rows: Int, cols: Int): Int
    private external fun nativeSetPtyEcho(masterFd: Int, enabled: Boolean): Int
    private external fun nativeSendSignal(childPid: Int, sig: Int): Int
    private external fun nativeWaitForExit(childPid: Int, noHang: Boolean): Int
    private external fun nativeClosePty(masterFd: Int): Int
}
