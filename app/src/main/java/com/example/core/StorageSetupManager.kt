package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.system.Os
import android.system.OsConstants
import androidx.core.content.ContextCompat
import java.io.File

data class StorageLinkEntry(
    val name: String,
    val targetPath: String,
    val exists: Boolean,
)

data class StorageSetupStatus(
    val permissionGranted: Boolean,
    val storageDirPath: String,
    val links: List<StorageLinkEntry> = emptyList(),
)

data class StorageSetupResult(
    val ok: Boolean,
    val storageDirPath: String,
    val createdLinks: List<StorageLinkEntry>,
    val skippedLinks: List<String>,
    val error: String? = null,
)

/**
 * Implements Termux-style `termux-setup-storage` permission checks and `~/storage`
 * symlink creation so users can access shared Android storage (`shared`, `downloads`,
 * `dcim`, `pictures`, `movies`, `music`, `documents`, `external-1`) directly from shell.
 */
object StorageSetupManager {

    fun requiresAllFilesAccess(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            val read = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            val write = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            read && write
        }
    }

    fun createAllFilesAccessIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            } catch (_: Throwable) {
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }

    fun setupStorageSymlinks(context: Context, homeDir: File): StorageSetupResult {
        val storageDir = File(homeDir, "storage")
        val created = mutableListOf<StorageLinkEntry>()
        val skipped = mutableListOf<String>()

        return try {
            if (!storageDir.exists() && !storageDir.mkdirs()) {
                return StorageSetupResult(
                    ok = false,
                    storageDirPath = storageDir.absolutePath,
                    createdLinks = emptyList(),
                    skippedLinks = emptyList(),
                    error = "Failed to create ${storageDir.absolutePath}",
                )
            }

            // Remove existing symlinks safely without touching user storage targets
            storageDir.listFiles()?.forEach { child ->
                try {
                    val stat = Os.lstat(child.absolutePath)
                    if (OsConstants.S_ISLNK(stat.st_mode)) {
                        child.delete()
                    }
                } catch (_: Throwable) {
                    // Ignore missing/unreadable entries
                }
            }

            val targets = buildLinkedTargets(context)
            targets.forEach { (linkName, targetDir) ->
                if (targetDir == null) {
                    skipped.add(linkName)
                    return@forEach
                }
                val linkFile = File(storageDir, linkName)
                if (linkFile.exists() && !isSymlink(linkFile)) {
                    skipped.add("$linkName (regular file/dir already exists)")
                    return@forEach
                }
                try {
                    if (isSymlink(linkFile)) {
                        linkFile.delete()
                    }
                    Os.symlink(targetDir.absolutePath, linkFile.absolutePath)
                    created.add(
                        StorageLinkEntry(
                            name = linkName,
                            targetPath = targetDir.absolutePath,
                            exists = targetDir.exists(),
                        ),
                    )
                } catch (e: Throwable) {
                    skipped.add("$linkName (${e.message ?: "symlink failed"})")
                }
            }

            StorageSetupResult(
                ok = created.isNotEmpty(),
                storageDirPath = storageDir.absolutePath,
                createdLinks = created,
                skippedLinks = skipped,
            )
        } catch (e: Throwable) {
            StorageSetupResult(
                ok = false,
                storageDirPath = storageDir.absolutePath,
                createdLinks = created,
                skippedLinks = skipped,
                error = e.localizedMessage ?: "Storage setup failed",
            )
        }
    }

    fun inspectStatus(context: Context, homeDir: File): StorageSetupStatus {
        val storageDir = File(homeDir, "storage")
        val granted = hasStoragePermission(context)
        val links = if (storageDir.exists() && storageDir.isDirectory) {
            storageDir.listFiles()
                ?.sortedBy { it.name.lowercase() }
                ?.mapNotNull { file ->
                    try {
                        val stat = Os.lstat(file.absolutePath)
                        if (OsConstants.S_ISLNK(stat.st_mode)) {
                            val target = Os.readlink(file.absolutePath)
                            StorageLinkEntry(
                                name = file.name,
                                targetPath = target,
                                exists = File(target).exists(),
                            )
                        } else null
                    } catch (_: Throwable) {
                        null
                    }
                }
                ?: emptyList()
        } else {
            emptyList()
        }
        return StorageSetupStatus(
            permissionGranted = granted,
            storageDirPath = storageDir.absolutePath,
            links = links,
        )
    }

    private fun buildLinkedTargets(context: Context): List<Pair<String, File?>> {
        val list = mutableListOf<Pair<String, File?>>()
        val primary = Environment.getExternalStorageDirectory()
        list.add("shared" to primary)
        list.add("downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        list.add("dcim" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM))
        list.add("pictures" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES))
        list.add("movies" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES))
        list.add("music" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC))
        list.add("documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS))
        list.add("podcasts" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PODCASTS))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            list.add("audiobooks" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_AUDIOBOOKS))
        }
        // Secondary / SD card app-specific external directories (just like Termux external-1, external-2...)
        val externalDirs = context.getExternalFilesDirs(null)
        var extIndex = 1
        externalDirs.forEachIndexed { idx, dir ->
            if (idx > 0 && dir != null) {
                list.add("external-$extIndex" to dir)
                extIndex++
            }
        }
        return list
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            val stat = Os.lstat(file.absolutePath)
            OsConstants.S_ISLNK(stat.st_mode)
        } catch (_: Throwable) {
            false
        }
    }
}
