package com.example.core

import android.content.Context
import android.net.Uri
import android.system.Os
import com.example.model.BootstrapInstallInfo
import com.example.model.BootstrapPhase
import com.example.model.TermuxArch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

class TermuxBootstrapManager(private val context: Context) {

    val prefixDir: File get() = File(context.filesDir, "usr")
    val stagingDir: File get() = File(context.filesDir, "usr-staging")
    val homeDir: File get() = File(context.filesDir, "home")
    val tmpDir: File get() = File(prefixDir, "tmp")
    val symlinksFile: File get() = File(prefixDir, "SYMLINKS.txt")
    private val cacheZipFile: File get() = File(context.cacheDir, "termux-bootstrap-download.zip")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun buildDownloadUrl(baseUrl: String, arch: TermuxArch): String {
        val normalized = baseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }
        return "${normalized}bootstrap-${arch.zipArch}.zip"
    }

    fun ensureBaseDirectories() {
        if (!homeDir.exists()) homeDir.mkdirs()
        val termuxConfigDir = File(homeDir, ".termux")
        if (!termuxConfigDir.exists()) termuxConfigDir.mkdirs()
    }

    fun inspectCurrentInstall(savedInfo: BootstrapInstallInfo?): BootstrapInstallInfo? {
        if (!prefixDir.exists() || !File(prefixDir, "bin").exists()) return null
        val bashOrSh = listOf(File(prefixDir, "bin/bash"), File(prefixDir, "bin/sh")).firstOrNull { it.exists() }
        val nativeExec = bashOrSh?.let { probeExec(it) } ?: false
        return savedInfo?.copy(nativeExecSupported = nativeExec, prefixPath = prefixDir.absolutePath)
            ?: BootstrapInstallInfo(
                arch = DeviceSpecs.detectTermuxArch().zipArch,
                fileCount = countFiles(prefixDir),
                symlinkCount = readSymlinksPreview(Int.MAX_VALUE).size,
                sha256 = "local-prefix",
                sizeBytes = directorySize(prefixDir),
                installedAtEpochMs = prefixDir.lastModified(),
                source = "Installed PREFIX",
                nativeExecSupported = nativeExec,
                prefixPath = prefixDir.absolutePath,
            )
    }

    suspend fun downloadAndInstall(
        arch: TermuxArch,
        mirrorBaseUrl: String,
        onPhase: (BootstrapPhase) -> Unit,
        onLog: (String) -> Unit,
    ): Result<BootstrapInstallInfo> = withContext(Dispatchers.IO) {
        try {
            ensureBaseDirectories()
            val url = buildDownloadUrl(mirrorBaseUrl, arch)
            onLog("[INFO] Target architecture: ${arch.label} (${arch.abiMatch})")
            onLog("[INFO] Source: $url")
            onLog("[HTTP] Connecting to Termux official release mirror…")

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "TerminalPro/1.0 (ttkno.terminalrop.bdcreator.talha)")
                .build()

            val response = httpClient.newCall(request).execute()
            response.use { resp ->
                if (!resp.isSuccessful) {
                    val msg = "HTTP ${resp.code} ${resp.message} while fetching bootstrap-${arch.zipArch}.zip"
                    onLog("[ERR] $msg")
                    onPhase(BootstrapPhase.Failed(msg))
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val body = resp.body ?: error("Empty response body from Termux mirror")
                val totalBytes = body.contentLength()
                onLog("[HTTP] 200 OK · Archive size: ${if (totalBytes > 0) DeviceSpecs.formatBytes(totalBytes) else "streaming"}")

                if (cacheZipFile.exists()) cacheZipFile.delete()
                val digest = MessageDigest.getInstance("SHA-256")
                var bytesRead = 0L
                val startTime = System.currentTimeMillis()
                var lastEmit = 0L

                body.byteStream().use { input ->
                    FileOutputStream(cacheZipFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            bytesRead += count
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L) {
                                val elapsedSec = ((now - startTime).coerceAtLeast(1L)) / 1000.0
                                val speed = (bytesRead / elapsedSec).toLong()
                                onPhase(
                                    BootstrapPhase.Downloading(
                                        arch = arch,
                                        bytesRead = bytesRead,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = speed,
                                        sourceUrl = url,
                                    ),
                                )
                                lastEmit = now
                            }
                        }
                    }
                }

                val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
                onLog("[OK] Downloaded ${DeviceSpecs.formatBytes(bytesRead)}")
                onLog("[SHA256] $sha256")

                val info = installFromZipFile(
                    zipFile = cacheZipFile,
                    arch = arch,
                    sourceLabel = url,
                    precomputedSha256 = sha256,
                    onPhase = onPhase,
                    onLog = onLog,
                )
                cacheZipFile.delete()
                Result.success(info)
            }
        } catch (e: CancellationException) {
            cacheZipFile.delete()
            onLog("[WARN] Bootstrap installation cancelled.")
            onPhase(BootstrapPhase.NotInstalled)
            throw e
        } catch (e: Exception) {
            cacheZipFile.delete()
            val message = e.localizedMessage ?: "Failed to install Termux bootstrap"
            onLog("[ERR] $message")
            onPhase(BootstrapPhase.Failed(message))
            Result.failure(e)
        }
    }

    suspend fun installFromLocalUri(
        uri: Uri,
        arch: TermuxArch,
        onPhase: (BootstrapPhase) -> Unit,
        onLog: (String) -> Unit,
    ): Result<BootstrapInstallInfo> = withContext(Dispatchers.IO) {
        try {
            ensureBaseDirectories()
            onLog("[INFO] Importing local bootstrap archive via Android SAF…")
            if (cacheZipFile.exists()) cacheZipFile.delete()
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesRead = 0L

            val inputStream: InputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open selected ZIP archive."))

            inputStream.use { input ->
                FileOutputStream(cacheZipFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        bytesRead += count
                    }
                }
            }

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            onLog("[OK] Imported ${DeviceSpecs.formatBytes(bytesRead)} · SHA-256: ${sha256.take(16)}…")
            val info = installFromZipFile(
                zipFile = cacheZipFile,
                arch = arch,
                sourceLabel = "Local SAF Import",
                precomputedSha256 = sha256,
                onPhase = onPhase,
                onLog = onLog,
            )
            cacheZipFile.delete()
            Result.success(info)
        } catch (e: CancellationException) {
            cacheZipFile.delete()
            onPhase(BootstrapPhase.NotInstalled)
            throw e
        } catch (e: Exception) {
            cacheZipFile.delete()
            val message = e.localizedMessage ?: "Local ZIP extraction failed"
            onLog("[ERR] $message")
            onPhase(BootstrapPhase.Failed(message))
            Result.failure(e)
        }
    }

    private suspend fun installFromZipFile(
        zipFile: File,
        arch: TermuxArch,
        sourceLabel: String,
        precomputedSha256: String,
        onPhase: (BootstrapPhase) -> Unit,
        onLog: (String) -> Unit,
    ): BootstrapInstallInfo {
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()
        val canonicalStaging = stagingDir.canonicalPath + File.separator

        var extractedCount = 0
        val symlinks = mutableListOf<Pair<String, String>>()
        val buffer = ByteArray(16 * 1024)

        onLog("[EXTRACT] Unpacking official Termux bootstrap into staging PREFIX…")
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            while (true) {
                coroutineContext.ensureActive()
                val entry = zis.nextEntry ?: break
                val entryName = entry.name
                if (entryName.isBlank()) {
                    zis.closeEntry()
                    continue
                }

                if (entryName == "SYMLINKS.txt") {
                    val content = zis.readBytes().toString(Charsets.UTF_8)
                    val outSym = File(stagingDir, "SYMLINKS.txt")
                    outSym.writeText(content)
                    content.lineSequence().forEach { line ->
                        if (line.isBlank()) return@forEach
                        val parts = line.split("←")
                        if (parts.size == 2) {
                            symlinks.add(parts[0] to parts[1])
                        }
                    }
                    onLog("[INFO] Found SYMLINKS.txt (${symlinks.size} symbolic links declared)")
                    zis.closeEntry()
                    continue
                }

                val targetFile = File(stagingDir, entryName)
                // Zip Slip protection
                if (!targetFile.canonicalPath.startsWith(canonicalStaging)) {
                    zis.closeEntry()
                    continue
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                        }
                    }
                    if (shouldBeExecutable(entryName)) {
                        try {
                            Os.chmod(targetFile.absolutePath, 448) // 0700 octal
                        } catch (_: Throwable) {
                            targetFile.setExecutable(true, true)
                        }
                    }
                    extractedCount++
                    if (extractedCount % 80 == 0) {
                        onPhase(
                            BootstrapPhase.Extracting(
                                arch = arch,
                                filesExtracted = extractedCount,
                                currentEntry = entryName,
                            ),
                        )
                    }
                }
                zis.closeEntry()
            }
        }
        onLog("[OK] Extracted $extractedCount files.")

        // Create declared Termux symbolic links
        onLog("[LINK] Recreating ${symlinks.size} POSIX symbolic links…")
        var createdLinks = 0
        symlinks.forEachIndexed { idx, (target, linkPath) ->
            coroutineContext.ensureActive()
            val linkFile = File(stagingDir, linkPath)
            if (linkFile.canonicalPath.startsWith(canonicalStaging) || linkPath.startsWith("./") || !linkPath.contains("..")) {
                try {
                    linkFile.parentFile?.mkdirs()
                    if (linkFile.exists()) linkFile.delete()
                    Os.symlink(target, linkFile.absolutePath)
                    createdLinks++
                } catch (_: Throwable) {
                    // Some filesystems restrict symlinks; continue gracefully
                }
            }
            if (idx % 60 == 0) {
                onPhase(BootstrapPhase.Linking(arch, createdLinks, symlinks.size))
            }
        }
        onLog("[OK] Linked $createdLinks / ${symlinks.size} symlinks.")

        onPhase(BootstrapPhase.Configuring(arch, "Activating PREFIX and shell profiles…"))
        if (prefixDir.exists()) {
            onLog("[INFO] Replacing previous PREFIX directory…")
            prefixDir.deleteRecursively()
        }
        if (!stagingDir.renameTo(prefixDir)) {
            throw IllegalStateException("Could not move staged Termux PREFIX into ${prefixDir.absolutePath}")
        }
        tmpDir.mkdirs()
        writeDefaultProfiles(arch)

        val bashOrSh = listOf(File(prefixDir, "bin/bash"), File(prefixDir, "bin/sh")).firstOrNull { it.exists() }
        val nativeExecSupported = bashOrSh?.let { probeExec(it) } ?: false
        if (nativeExecSupported) {
            onLog("[OK] Native Termux binary execution verified (${bashOrSh?.name})!")
        } else {
            onLog("[NOTE] Android W^X SELinux policy blocks direct execve() from app data dir on this build.")
            onLog("[NOTE] PREFIX, HOME, symlinks & Termux files are fully installed; shell runs via /system/bin/sh with PREFIX env vars injected.")
        }

        val info = BootstrapInstallInfo(
            arch = arch.zipArch,
            fileCount = extractedCount,
            symlinkCount = createdLinks,
            sha256 = precomputedSha256,
            sizeBytes = zipFile.length(),
            installedAtEpochMs = System.currentTimeMillis(),
            source = sourceLabel,
            nativeExecSupported = nativeExecSupported,
            prefixPath = prefixDir.absolutePath,
        )
        onLog("[DONE] Official Termux bootstrapper ready.")
        onPhase(BootstrapPhase.Installed(info))
        return info
    }

    private fun shouldBeExecutable(entryName: String): Boolean {
        return entryName.startsWith("bin/") ||
            entryName.startsWith("libexec/") ||
            entryName.startsWith("lib/apt/apt-helper") ||
            entryName.startsWith("lib/apt/methods/") ||
            entryName.endsWith(".sh")
    }

    private fun writeDefaultProfiles(arch: TermuxArch) {
        val bashrc = File(homeDir, ".bashrc")
        if (!bashrc.exists()) {
            bashrc.writeText(
                """
                # Terminal Pro · Official Termux Environment
                # Package: ${context.packageName}
                # Arch: ${arch.zipArch}
                export PREFIX="${prefixDir.absolutePath}"
                export HOME="${homeDir.absolutePath}"
                export TMPDIR="${tmpDir.absolutePath}"
                export TERM="xterm-256color"
                export LANG="en_US.UTF-8"
                export PATH="${prefixDir.absolutePath}/bin:/system/bin:/system/xbin"
                export LD_LIBRARY_PATH="${prefixDir.absolutePath}/lib"
                alias ll='ls -la'
                alias la='ls -a'
                alias cls='clear'
                """.trimIndent() + "\n",
            )
        }
        val propsFile = File(homeDir, ".termux/termux.properties")
        if (!propsFile.exists()) {
            propsFile.writeText(
                """
                # Terminal Pro · Termux Properties
                allow-external-apps = false
                bell-character = vibrate
                back-key = escape
                enforce-char-based-input = true
                """.trimIndent() + "\n",
            )
        }
    }

    fun probeExec(binary: File): Boolean {
        return try {
            val process = ProcessBuilder(binary.absolutePath, "-c", "echo ok")
                .directory(homeDir)
                .apply {
                    environment()["PREFIX"] = prefixDir.absolutePath
                    environment()["LD_LIBRARY_PATH"] = File(prefixDir, "lib").absolutePath
                    environment()["HOME"] = homeDir.absolutePath
                }
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().readText().trim()
            val code = process.waitFor()
            code == 0 && out == "ok"
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun verifyIntegrity(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (!prefixDir.exists()) return@withContext false to "PREFIX directory does not exist."
        val binDir = File(prefixDir, "bin")
        val libDir = File(prefixDir, "lib")
        val fileCount = countFiles(prefixDir)
        val binCount = binDir.listFiles()?.size ?: 0
        val libCount = libDir.listFiles()?.size ?: 0
        val symCount = if (symlinksFile.exists()) symlinksFile.readLines().count { it.contains("←") } else 0
        val bashExists = File(binDir, "bash").exists() || File(binDir, "sh").exists()
        val ok = binDir.exists() && binCount > 0 && fileCount > 10
        val summary = buildString {
            appendLine("PREFIX: ${prefixDir.absolutePath}")
            appendLine("Total files: $fileCount")
            appendLine("bin/ entries: $binCount")
            appendLine("lib/ entries: $libCount")
            appendLine("SYMLINKS.txt entries: $symCount")
            appendLine("Shell binary present: $bashExists")
            append("Integrity status: ${if (ok) "VERIFIED OK" else "INCOMPLETE"}")
        }
        ok to summary
    }

    fun readSymlinksPreview(limit: Int = 120): List<String> {
        if (!symlinksFile.exists()) return emptyList()
        return try {
            symlinksFile.bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.take(limit).toList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun uninstallBootstrap() = withContext(Dispatchers.IO) {
        if (prefixDir.exists()) prefixDir.deleteRecursively()
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        if (cacheZipFile.exists()) cacheZipFile.delete()
    }

    private fun countFiles(dir: File): Int {
        var count = 0
        dir.walkTopDown().forEach { if (it.isFile) count++ }
        return count
    }

    private fun directorySize(dir: File): Long {
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }
}
