package com.example.core

import android.system.Os
import android.system.OsConstants
import com.example.model.FileEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object FileBrowserHelper {

    private const val MAX_PREVIEW_BYTES = 256 * 1024L

    suspend fun listDirectory(dirPath: String): Result<List<FileEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(dirPath)
            if (!dir.exists() || !dir.isDirectory) {
                throw IllegalStateException("Directory not accessible: $dirPath")
            }
            val raw = dir.listFiles() ?: emptyArray()
            raw.map { file ->
                val lstat = runCatching { Os.lstat(file.absolutePath) }.getOrNull()
                val isLink = lstat != null && OsConstants.S_ISLNK(lstat.st_mode)
                val isDir = if (isLink) {
                    runCatching { file.isDirectory }.getOrDefault(false)
                } else {
                    file.isDirectory
                }
                val target = if (isLink) runCatching { Os.readlink(file.absolutePath) }.getOrNull() else null
                val mode = lstat?.st_mode ?: 0
                val isExec = !isDir && ((mode and 73) != 0 || file.canExecute()) // 0111 octal
                FileEntry(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = isDir,
                    isSymlink = isLink,
                    symlinkTarget = target,
                    isExecutable = isExec,
                    sizeBytes = if (isDir) 0L else runCatching { file.length() }.getOrDefault(0L),
                    lastModifiedMs = runCatching { file.lastModified() }.getOrDefault(0L),
                )
            }.sortedWith(
                compareBy<FileEntry>({ !it.isDirectory }, { it.name.startsWith(".") }, { it.name.lowercase() }),
            )
        }
    }

    suspend fun readTextPreview(filePath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(filePath)
            if (!file.exists() || !file.isFile) {
                throw IllegalStateException("File does not exist.")
            }
            val size = file.length()
            if (size > MAX_PREVIEW_BYTES) {
                throw IllegalStateException("File is too large to edit inline (${DeviceSpecs.formatBytes(size)}). Use 'cat' or 'head' in Terminal.")
            }
            val header = ByteArray(minOf(512, size.toInt().coerceAtLeast(0)))
            if (header.isNotEmpty()) {
                file.inputStream().use { it.read(header) }
                if (header.any { it == 0.toByte() }) {
                    throw IllegalStateException("Binary file cannot be edited as text.")
                }
            }
            file.readText(Charsets.UTF_8)
        }
    }

    suspend fun writeTextFile(filePath: String, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(filePath)
            val savedMode = runCatching { Os.lstat(file.absolutePath).st_mode and 511 }.getOrNull()
            file.writeText(content, Charsets.UTF_8)
            if (savedMode != null && savedMode >= 0) {
                runCatching { Os.chmod(file.absolutePath, savedMode) }
            }
        }
    }

    suspend fun createItem(parentPath: String, name: String, isDirectory: Boolean): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = name.trim()
            require(trimmed.isNotEmpty() && !trimmed.contains("/") && trimmed != "." && trimmed != "..") {
                "Enter a valid file or folder name."
            }
            val target = File(parentPath, trimmed)
            if (target.exists()) {
                throw IllegalStateException("'$trimmed' already exists.")
            }
            val ok = if (isDirectory) target.mkdirs() else {
                target.parentFile?.mkdirs()
                target.createNewFile()
            }
            if (!ok) throw IllegalStateException("Could not create '$trimmed'.")
            target
        }
    }

    suspend fun deleteItem(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = File(path)
            if (!target.exists() && runCatching { Os.lstat(path) }.isFailure) {
                return@runCatching
            }
            val isLink = runCatching { OsConstants.S_ISLNK(Os.lstat(path).st_mode) }.getOrDefault(false)
            val ok = if (isLink || target.isFile) target.delete() else target.deleteRecursively()
            if (!ok) throw IllegalStateException("Could not delete '${target.name}'.")
        }
    }
}
