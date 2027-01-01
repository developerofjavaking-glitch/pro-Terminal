package com.example.core

import android.content.Context
import android.net.Uri
import android.system.Os
import android.system.OsConstants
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
    private val patchMarkerFile: File get() = File(prefixDir, ".terminal_pro_patched_v1")

    companion object {
        const val TERMUX_OLD_PREFIX = "/data/data/com.termux/files/usr"
        const val TERMUX_OLD_HOME = "/data/data/com.termux/files/home"
        const val TERMUX_OLD_PREFIX_ALT = "/data/user/0/com.termux/files/usr"
        const val TERMUX_OLD_HOME_ALT = "/data/user/0/com.termux/files/home"
        private const val MAX_PATCH_FILE_BYTES = 2L * 1024L * 1024L
        private const val MAX_EXTRACTED_TOTAL_BYTES = 1024L * 1024L * 1024L // 1 GiB
        private const val MAX_SINGLE_ENTRY_BYTES = 256L * 1024L * 1024L // 256 MiB
        private const val MAX_SYMLINKS_FILE_BYTES = 8L * 1024L * 1024L // 8 MiB
    }

    private fun hasParentTraversalSegment(path: String): Boolean {
        return path.replace('\\', '/')
            .split('/')
            .any { it == ".." }
    }

    private fun verifySha256OrWarn(
        actualSha256: String,
        expectedSha256: String?,
        sourceLabel: String,
        onPhase: (BootstrapPhase) -> Unit,
        onLog: (String) -> Unit,
    ): Result<Unit> {
        val pinned = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (pinned != null) {
            if (actualSha256 != pinned) {
                val msg = "SHA-256 mismatch! Expected $pinned but got $actualSha256"
                onLog("[ERR] $msg")
                onPhase(BootstrapPhase.Failed(msg))
                return Result.failure(SecurityException(msg))
            }
            onLog("[OK] SHA-256 verified against pinned checksum.")
        } else {
            onLog("[WARN] No pinned SHA-256 configured for $sourceLabel; digest recorded for audit (verification skipped).")
        }
        return Result.success(Unit)
    }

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
        expectedSha256: String? = null,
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
                        var windowBytes = 0L
                        var windowStart = System.currentTimeMillis()
                        var smoothedSpeed = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            bytesRead += count
                            windowBytes += count
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 80L) {
                                val windowMs = (now - windowStart).coerceAtLeast(1L)
                                val instantSpeed = (windowBytes * 1000L) / windowMs
                                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 6L + instantSpeed * 4L) / 10L)
                                if (windowMs >= 500L) {
                                    windowBytes = 0L
                                    windowStart = now
                                }
                                val eta = if (totalBytes > bytesRead && smoothedSpeed > 0L) {
                                    (totalBytes - bytesRead) / smoothedSpeed
                                } else null
                                onPhase(
                                    BootstrapPhase.Downloading(
                                        arch = arch,
                                        bytesRead = bytesRead,
                                        totalBytes = totalBytes,
                                        speedBytesPerSec = smoothedSpeed,
                                        etaSeconds = eta,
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
                val shaCheck = verifySha256OrWarn(
                    actualSha256 = sha256,
                    expectedSha256 = expectedSha256,
                    sourceLabel = "this mirror",
                    onPhase = onPhase,
                    onLog = onLog,
                )
                if (shaCheck.isFailure) {
                    cacheZipFile.delete()
                    return@withContext Result.failure(shaCheck.exceptionOrNull()!!)
                }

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
        expectedSha256: String? = null,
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
            onLog("[OK] Imported ${DeviceSpecs.formatBytes(bytesRead)} · SHA-256: $sha256")
            val shaCheck = verifySha256OrWarn(
                actualSha256 = sha256,
                expectedSha256 = expectedSha256,
                sourceLabel = "local archive",
                onPhase = onPhase,
                onLog = onLog,
            )
            if (shaCheck.isFailure) {
                cacheZipFile.delete()
                return@withContext Result.failure(shaCheck.exceptionOrNull()!!)
            }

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
        var totalExtractedBytes = 0L
        val symlinks = mutableListOf<Pair<String, String>>()
        val buffer = ByteArray(16 * 1024)

        val totalZipBytes = zipFile.length().coerceAtLeast(1L)
        var lastExtractEmit = 0L

        onLog("[EXTRACT] Unpacking official Termux bootstrap into staging PREFIX…")
        zipFile.inputStream().use { rawFis ->
            ZipInputStream(BufferedInputStream(rawFis)).use { zis ->
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zis.nextEntry ?: break
                    val entryName = entry.name
                    if (entryName.isBlank()) {
                        zis.closeEntry()
                        continue
                    }

                    if (entryName == "SYMLINKS.txt") {
                        val outStream = java.io.ByteArrayOutputStream()
                        var symBytes = 0L
                        while (true) {
                            val read = zis.read(buffer)
                            if (read == -1) break
                            symBytes += read
                            totalExtractedBytes += read
                            if (symBytes > MAX_SYMLINKS_FILE_BYTES || totalExtractedBytes > MAX_EXTRACTED_TOTAL_BYTES) {
                                throw SecurityException("SYMLINKS.txt or archive exceeded safe extraction limit.")
                            }
                            outStream.write(buffer, 0, read)
                        }
                        val content = outStream.toString(Charsets.UTF_8.name())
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

                    if (hasParentTraversalSegment(entryName)) {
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
                        var entryBytes = 0L
                        FileOutputStream(targetFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read == -1) break
                                entryBytes += read
                                totalExtractedBytes += read
                                if (entryBytes > MAX_SINGLE_ENTRY_BYTES) {
                                    throw SecurityException("Entry '$entryName' exceeded maximum allowed size (possible zip bomb).")
                                }
                                if (totalExtractedBytes > MAX_EXTRACTED_TOTAL_BYTES) {
                                    throw SecurityException("Bootstrap archive exceeded maximum total extracted size (possible zip bomb).")
                                }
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
                        val now = System.currentTimeMillis()
                        if (now - lastExtractEmit >= 75L || extractedCount % 40 == 0) {
                            val pos = try { rawFis.channel.position() } catch (_: Throwable) { 0L }
                            onPhase(
                                BootstrapPhase.Extracting(
                                    arch = arch,
                                    filesExtracted = extractedCount,
                                    bytesProcessed = pos.coerceIn(0L, totalZipBytes),
                                    totalZipBytes = totalZipBytes,
                                    currentEntry = entryName,
                                ),
                            )
                            lastExtractEmit = now
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        if (extractedCount == 0) {
            throw IllegalStateException("Archive contained no extractable files. Verify the Termux bootstrap ZIP.")
        }
        onLog("[OK] Extracted $extractedCount files.")

        // Create declared Termux symbolic links (rewriting any hardcoded com.termux targets)
        onLog("[LINK] Recreating ${symlinks.size} POSIX symbolic links…")
        var createdLinks = 0
        var rewrittenLinks = 0
        var lastLinkEmit = 0L
        val targetPrefix = prefixDir.absolutePath
        val targetHome = homeDir.absolutePath
        var failedLinks = 0
        symlinks.forEachIndexed { idx, (rawTarget, linkPath) ->
            coroutineContext.ensureActive()
            val target = rewriteTermuxPaths(rawTarget, targetPrefix, targetHome)
            if (target != rawTarget) rewrittenLinks++
            val linkFile = File(stagingDir, linkPath)
            val safeLink = !linkPath.startsWith("/") &&
                !hasParentTraversalSegment(linkPath) &&
                runCatching {
                    val parentCanonical = linkFile.parentFile?.canonicalPath ?: return@runCatching false
                    val stagingCanonical = stagingDir.canonicalPath
                    parentCanonical == stagingCanonical || parentCanonical.startsWith(canonicalStaging)
                }.getOrDefault(false) &&
                runCatching { linkFile.canonicalPath.startsWith(canonicalStaging) }.getOrDefault(false)
            if (safeLink) {
                try {
                    linkFile.parentFile?.mkdirs()
                    if (linkFile.exists() || isSymlink(linkFile)) linkFile.delete()
                    Os.symlink(target, linkFile.absolutePath)
                    createdLinks++
                } catch (e: Throwable) {
                    failedLinks++
                    if (failedLinks <= 5) {
                        onLog("[WARN] Symlink failed for ${linkPath.removePrefix("./")}: ${e.message ?: e::class.simpleName}")
                    }
                }
            } else {
                failedLinks++
                if (failedLinks <= 5) {
                    onLog("[WARN] Skipped unsafe symlink entry: $linkPath")
                }
            }
            val now = System.currentTimeMillis()
            if (now - lastLinkEmit >= 60L || idx % 20 == 0 || idx == symlinks.lastIndex) {
                onPhase(
                    BootstrapPhase.Linking(
                        arch = arch,
                        symlinksCreated = createdLinks,
                        totalSymlinks = symlinks.size,
                        currentLink = linkPath.removePrefix("./"),
                    ),
                )
                lastLinkEmit = now
            }
        }
        val linkSuffix = buildString {
            if (rewrittenLinks > 0) append(" ($rewrittenLinks rewritten")
            if (failedLinks > 0) {
                append(if (rewrittenLinks > 0) ", $failedLinks skipped" else " ($failedLinks skipped")
            }
            if (rewrittenLinks > 0 || failedLinks > 0) append(")")
        }
        onLog("[OK] Linked $createdLinks / ${symlinks.size} symlinks$linkSuffix.")

        onPhase(BootstrapPhase.Configuring(arch, "Activating PREFIX atomically and rewriting Termux paths…"))
        val backupDir = File(context.filesDir, "usr.bak")
        if (backupDir.exists()) {
            backupDir.deleteRecursively()
        }
        val hadExistingPrefix = prefixDir.exists()
        if (hadExistingPrefix) {
            onLog("[INFO] Moving previous PREFIX to temporary backup for atomic swap…")
            if (!prefixDir.renameTo(backupDir)) {
                stagingDir.deleteRecursively()
                throw IllegalStateException("Could not back up existing PREFIX directory at ${prefixDir.absolutePath}")
            }
        }
        if (!stagingDir.renameTo(prefixDir)) {
            stagingDir.deleteRecursively()
            if (hadExistingPrefix && backupDir.exists()) {
                val restored = backupDir.renameTo(prefixDir)
                if (restored) {
                    onLog("[WARN] Rolled back previous PREFIX after staging swap failed.")
                } else {
                    onLog("[ERR] Failed to roll back previous PREFIX from ${backupDir.absolutePath}")
                }
            }
            throw IllegalStateException("Could not move staged Termux PREFIX into ${prefixDir.absolutePath}")
        }

        try {
            tmpDir.mkdirs()

            val patchedFiles = rewritePrefixInTextFiles(prefixDir, targetPrefix, targetHome)
            onLog("[OK] Rewrote Termux prefix/shebang paths in $patchedFiles scripts & config files.")

            writeAptConfig(arch)
            writeDefaultProfiles(arch)
            patchMarkerFile.writeText(targetPrefix)

            if (hadExistingPrefix && backupDir.exists()) {
                backupDir.deleteRecursively()
            }
        } catch (e: Throwable) {
            if (prefixDir.exists()) {
                prefixDir.deleteRecursively()
            }
            if (hadExistingPrefix && backupDir.exists()) {
                val restored = backupDir.renameTo(prefixDir)
                if (restored) {
                    onLog("[WARN] Rolled back previous PREFIX after post-swap configuration failed.")
                } else {
                    onLog("[ERR] Failed to roll back previous PREFIX from ${backupDir.absolutePath}")
                }
            }
            if (stagingDir.exists()) {
                stagingDir.deleteRecursively()
            }
            throw e
        }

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

    suspend fun ensurePatchedIfNeeded(
        arch: TermuxArch = DeviceSpecs.detectTermuxArch(),
        force: Boolean = false,
        onLog: (String) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        if (!prefixDir.exists() || !File(prefixDir, "bin").exists()) return@withContext false
        val targetPrefix = prefixDir.absolutePath
        val targetHome = homeDir.absolutePath

        val markerOk = patchMarkerFile.exists() &&
            runCatching { patchMarkerFile.readText().trim() == targetPrefix }.getOrDefault(false)
        val pkgFile = File(prefixDir, "bin/pkg")
        val pkgNeedsPatch = pkgFile.exists() && !isSymlink(pkgFile) &&
            runCatching { pkgFile.readText().contains("com.termux/files/") }.getOrDefault(false)

        if (!force && markerOk && !pkgNeedsPatch) return@withContext false

        onLog("[PATCH] Rewriting Termux prefix & shebang paths for ${context.packageName}…")
        val fixedLinks = rewriteExistingSymlinks(prefixDir, targetPrefix, targetHome)
        val fixedFiles = rewritePrefixInTextFiles(prefixDir, targetPrefix, targetHome)
        writeAptConfig(arch)
        writeDefaultProfiles(arch, overwrite = true)
        tmpDir.mkdirs()
        patchMarkerFile.writeText(targetPrefix)
        onLog("[OK] Patched $fixedFiles scripts/configs and $fixedLinks symlinks for PREFIX.")
        true
    }

    private fun rewriteTermuxPaths(input: String, targetPrefix: String, targetHome: String): String {
        return input
            .replace(TERMUX_OLD_PREFIX, targetPrefix)
            .replace(TERMUX_OLD_HOME, targetHome)
            .replace(TERMUX_OLD_PREFIX_ALT, targetPrefix)
            .replace(TERMUX_OLD_HOME_ALT, targetHome)
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            val stat = Os.lstat(file.absolutePath)
            OsConstants.S_ISLNK(stat.st_mode)
        } catch (_: Throwable) {
            false
        }
    }

    private fun isLikelyBinary(file: File): Boolean {
        return try {
            file.inputStream().use { fis ->
                val header = ByteArray(512)
                val read = fis.read(header)
                if (read <= 0) return false
                // Skip ELF executables/shared libraries
                if (read >= 4 && header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
                    header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
                ) {
                    return true
                }
                for (i in 0 until read) {
                    if (header[i] == 0.toByte()) return true
                }
                false
            }
        } catch (_: Throwable) {
            true
        }
    }

    private fun rewriteExistingSymlinks(rootDir: File, targetPrefix: String, targetHome: String): Int {
        var fixed = 0
        rootDir.walkTopDown()
            .onEnter { dir -> !isSymlink(dir) }
            .forEach { file ->
                if (!isSymlink(file)) return@forEach
                try {
                    val currentTarget = Os.readlink(file.absolutePath)
                    val newTarget = rewriteTermuxPaths(currentTarget, targetPrefix, targetHome)
                    if (newTarget != currentTarget) {
                        file.delete()
                        Os.symlink(newTarget, file.absolutePath)
                        fixed++
                    }
                } catch (_: Throwable) {
                }
            }
        return fixed
    }

    private fun rewritePrefixInTextFiles(rootDir: File, targetPrefix: String, targetHome: String): Int {
        var patchedCount = 0
        rootDir.walkTopDown()
            .onEnter { dir -> !isSymlink(dir) }
            .forEach { file ->
                if (isSymlink(file) || !file.isFile) return@forEach
                if (file.name == patchMarkerFile.name || file.name == "SYMLINKS.txt") return@forEach
                val len = file.length()
                if (len <= 0L || len > MAX_PATCH_FILE_BYTES) return@forEach
                if (isLikelyBinary(file)) return@forEach

                val text = try {
                    file.readText(Charsets.UTF_8)
                } catch (_: Throwable) {
                    return@forEach
                }
                if (!NativeTerminalBridge.hasLegacyTermuxPrefix(text)) return@forEach

                val updated = rewriteTermuxPaths(text, targetPrefix, targetHome)
                if (updated == text) return@forEach

                val savedMode = try {
                    Os.lstat(file.absolutePath).st_mode and 511 // 0777
                } catch (_: Throwable) {
                    -1
                }
                try {
                    file.writeText(updated, Charsets.UTF_8)
                    if (savedMode >= 0) {
                        Os.chmod(file.absolutePath, savedMode)
                    } else if (shouldBeExecutable(file.relativeTo(rootDir).path)) {
                        Os.chmod(file.absolutePath, 448)
                    }
                    patchedCount++
                } catch (_: Throwable) {
                }
            }
        return patchedCount
    }

    private fun writeAptConfig(arch: TermuxArch) {
        val p = prefixDir.absolutePath
        val aptDir = File(prefixDir, "etc/apt")
        val aptConfD = File(aptDir, "apt.conf.d")
        val stateDir = File(prefixDir, "var/lib/apt")
        val cacheDir = File(prefixDir, "var/cache/apt")
        val logDir = File(prefixDir, "var/log/apt")
        val dpkgDir = File(prefixDir, "var/lib/dpkg")
        listOf(aptConfD, File(stateDir, "lists/partial"), File(cacheDir, "archives/partial"), logDir, dpkgDir).forEach {
            if (!it.exists()) it.mkdirs()
        }
        val caCert = File(prefixDir, "etc/tls/cert.pem").absolutePath
        val configContent = """
            // Generated by Terminal Pro for ${context.packageName}
            APT::Architecture "${arch.zipArch}";
            Dir "$p/";
            Dir::State "var/lib/apt/";
            Dir::State::status "$p/var/lib/dpkg/status";
            Dir::Cache "var/cache/apt/";
            Dir::Etc "etc/apt/";
            Dir::Log "var/log/apt/";
            Dir::Bin::dpkg "$p/bin/dpkg";
            Dir::Bin::methods "$p/lib/apt/methods";
            Dir::Bin::apt-get "$p/bin/apt-get";
            Dir::Bin::apt-cache "$p/bin/apt-cache";
            Dir::Bin::apt-key "$p/bin/apt-key";
            DPkg::Options:: "--admindir=$p/var/lib/dpkg";
            Acquire::https::CaInfo "$caCert";
            Acquire::Retries "3";
        """.trimIndent() + "\n"

        runCatching { File(aptDir, "apt.conf").writeText(configContent, Charsets.UTF_8) }
        runCatching { File(aptConfD, "00-terminal-pro.conf").writeText(configContent, Charsets.UTF_8) }
    }

    private fun shouldBeExecutable(entryName: String): Boolean {
        return entryName.startsWith("bin/") ||
            entryName.startsWith("libexec/") ||
            entryName.startsWith("lib/apt/apt-helper") ||
            entryName.startsWith("lib/apt/methods/") ||
            entryName.endsWith(".sh")
    }

    private fun writeDefaultProfiles(arch: TermuxArch, overwrite: Boolean = false) {
        val p = prefixDir.absolutePath
        val bashrc = File(homeDir, ".bashrc")
        if (overwrite || !bashrc.exists()) {
            bashrc.writeText(
                """
                # Terminal Pro · Official Termux Environment
                # Package: ${context.packageName}
                # Arch: ${arch.zipArch}
                export PREFIX="$p"
                export HOME="${homeDir.absolutePath}"
                export TMPDIR="${tmpDir.absolutePath}"
                export TERM="xterm-256color"
                export COLORTERM="truecolor"
                export CLICOLOR="1"
                export LANG="en_US.UTF-8"
                export PATH="$p/bin:/system/bin:/system/xbin"
                export LD_LIBRARY_PATH="$p/lib"
                export APT_CONFIG="$p/etc/apt/apt.conf"
                export DPKG_ADMINDIR="$p/var/lib/dpkg"
                export SSL_CERT_FILE="$p/etc/tls/cert.pem"
                export CURL_CA_BUNDLE="$p/etc/tls/cert.pem"
                export TERMINFO="$p/share/terminfo"
                export PS1='\[\e[1;32m\]\w \$\[\e[0m\] '
                alias ls='ls --color=auto'
                alias grep='grep --color=auto'
                alias ll='ls -la --color=auto'
                alias la='ls -a --color=auto'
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

    fun probeExec(binary: File, timeoutSeconds: Long = 5L): Boolean {
        var process: Process? = null
        return try {
            process = ProcessBuilder(binary.absolutePath, "-c", "echo ok")
                .directory(homeDir)
                .apply {
                    environment()["PREFIX"] = prefixDir.absolutePath
                    val termuxLib = File(prefixDir, "lib").absolutePath
                    val existingLd = environment()["LD_LIBRARY_PATH"]
                    environment()["LD_LIBRARY_PATH"] = if (existingLd.isNullOrBlank()) termuxLib else "$termuxLib:$existingLd"
                    environment()["HOME"] = homeDir.absolutePath
                }
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return false
            }
            val out = process.inputStream.bufferedReader().readText().trim()
            process.exitValue() == 0 && out == "ok"
        } catch (_: Throwable) {
            process?.destroyForcibly()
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
        dir.walkTopDown()
            .onEnter { !isSymlink(it) }
            .forEach { if (!isSymlink(it) && it.isFile) count++ }
        return count
    }

    private fun directorySize(dir: File): Long {
        var total = 0L
        dir.walkTopDown()
            .onEnter { !isSymlink(it) }
            .forEach { if (!isSymlink(it) && it.isFile) total += it.length() }
        return total
    }
}
