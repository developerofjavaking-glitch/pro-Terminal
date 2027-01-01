package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DeviceSpecs
import com.example.core.StorageSetupStatus
import com.example.model.FileEntry
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors
import java.io.File

@Composable
fun FileExplorerScreen(
    currentPath: String,
    homePath: String,
    prefixPath: String,
    storageStatus: StorageSetupStatus,
    entries: List<FileEntry>,
    isLoading: Boolean,
    errorMessage: String?,
    openFileEntry: FileEntry?,
    openFileContent: String,
    openFileError: String?,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onRefresh: () -> Unit,
    onSetupStorage: () -> Unit,
    onOpenFile: (FileEntry) -> Unit,
    onUpdateOpenFileContent: (String) -> Unit,
    onSaveOpenFile: () -> Unit,
    onCloseFile: () -> Unit,
    onCreateItem: (name: String, isDir: Boolean) -> Unit,
    onDeleteItem: (FileEntry) -> Unit,
    onOpenInTerminal: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<FileEntry?>(null) }

    if (openFileEntry != null) {
        InlineFileEditor(
            entry = openFileEntry,
            content = openFileContent,
            errorMessage = openFileError,
            onContentChange = onUpdateOpenFileContent,
            onSave = onSaveOpenFile,
            onClose = onCloseFile,
            modifier = modifier,
        )
        return
    }

    val storagePath = remember(homePath) { "$homePath/storage" }
    val quickLocations = remember(homePath, prefixPath, storagePath) {
        listOf(
            "HOME" to homePath,
            "storage" to storagePath,
            "PREFIX" to prefixPath,
            "bin" to "$prefixPath/bin",
            "etc" to "$prefixPath/etc",
            "tmp" to "$prefixPath/tmp",
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier.testTag("files_create_fab"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.cd_create_item),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("files_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = colors.foreground,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Workspace Files",
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = colors.foreground,
                        )
                        Text(
                            text = currentPath.replace(homePath, "~").replace(prefixPath, "\$PREFIX"),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onNavigateUp,
                        modifier = Modifier.testTag("files_up_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.cd_parent_dir),
                            tint = colors.foreground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { onOpenInTerminal(currentPath) },
                        modifier = Modifier.testTag("files_open_terminal_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Terminal,
                            contentDescription = stringResource(R.string.cd_open_in_terminal),
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("files_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh_files),
                            tint = colors.mutedForeground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.border)

            // Quick Jump Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickLocations.forEach { (label, path) ->
                    val selected = currentPath == path
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) colors.accent else colors.elevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent else colors.border,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable { onNavigate(path) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("files_jump_$label"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) colors.onAccent else colors.foreground,
                        )
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = colors.accent,
                    trackColor = colors.surface,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                when {
                    currentPath == storagePath && (!storageStatus.permissionGranted || storageStatus.links.isEmpty()) && !isLoading -> {
                        EmptyExplorerState(
                            title = "Shared Storage Not Linked",
                            subtitle = "Grant Android storage permission to link ~/storage/shared, downloads, dcim, pictures, music & more.",
                            buttonLabel = "Setup Shared Storage",
                            onAction = onSetupStorage,
                        )
                    }
                    errorMessage != null -> {
                        EmptyExplorerState(
                            title = "Cannot Open Directory",
                            subtitle = errorMessage,
                            buttonLabel = if (currentPath == storagePath) "Setup Storage" else "Jump to HOME",
                            onAction = {
                                if (currentPath == storagePath) onSetupStorage() else onNavigate(homePath)
                            },
                        )
                    }
                    entries.isEmpty() && !isLoading -> {
                        EmptyExplorerState(
                            title = "Empty Folder",
                            subtitle = "Tap + to create a file or subdirectory here.",
                            buttonLabel = "Open in Terminal",
                            onAction = { onOpenInTerminal(currentPath) },
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(entries, key = { it.path }) { entry ->
                                FileEntryRow(
                                    entry = entry,
                                    onClick = {
                                        if (entry.isDirectory) onNavigate(entry.path) else onOpenFile(entry)
                                    },
                                    onDelete = { pendingDelete = entry },
                                )
                            }
                            item { Spacer(modifier = Modifier.height(76.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFileDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, isDir ->
                onCreateItem(name, isDir)
                showCreateDialog = false
            },
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = colors.surface,
            title = {
                Text(
                    text = "Delete ${target.name}?",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    color = colors.foreground,
                )
            },
            text = {
                Text(
                    text = if (target.isDirectory) {
                        "This removes the folder and all items inside it."
                    } else {
                        "This permanently deletes the file from your workspace."
                    },
                    fontFamily = InterFamily,
                    color = colors.mutedForeground,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(target)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.ansi[1],
                        contentColor = colors.background,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.mutedForeground)
                }
            },
        )
    }
}

@Composable
private fun FileEntryRow(
    entry: FileEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    val icon = when {
        entry.isSymlink -> Icons.Filled.Link
        entry.isDirectory -> Icons.Filled.Folder
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
    val tint = when {
        entry.isSymlink -> colors.ansi[6]
        entry.isDirectory -> colors.accent
        entry.isExecutable -> colors.ansi[2]
        else -> colors.mutedForeground
    }
    val meta = buildString {
        if (entry.isSymlink && !entry.symlinkTarget.isNullOrBlank()) {
            append("→ ${entry.symlinkTarget}")
        } else if (entry.isDirectory) {
            append("folder")
        } else {
            append(DeviceSpecs.formatBytes(entry.sizeBytes))
            if (entry.isExecutable) append(" · +x")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
            .testTag("file_row_${entry.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.sp,
                fontWeight = if (entry.isDirectory) FontWeight.Bold else FontWeight.Medium,
                color = if (entry.isDirectory) colors.foreground else colors.foreground.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.5.sp,
                color = if (entry.isSymlink) colors.ansi[6] else colors.mutedForeground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.action_delete),
                tint = colors.mutedForeground,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun InlineFileEditor(
    entry: FileEntry,
    content: String,
    errorMessage: String?,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Surface(color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("editor_close_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.foreground,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colors.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = File(entry.path).parent.orEmpty(),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (errorMessage == null) {
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(end = 8.dp).testTag("editor_save_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_save), fontFamily = InterFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        HorizontalDivider(color = colors.border)

        if (errorMessage != null) {
            EmptyExplorerState(
                title = "Preview Unavailable",
                subtitle = errorMessage,
                buttonLabel = "Back to Files",
                onAction = onClose,
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                BasicTextField(
                    value = content,
                    onValueChange = onContentChange,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp,
                        color = colors.foreground,
                    ),
                    cursorBrush = SolidColor(colors.cursor),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("editor_text_field"),
                )
            }
        }
    }
}

@Composable
private fun EmptyExplorerState(
    title: String,
    subtitle: String,
    buttonLabel: String,
    onAction: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.FolderOpen,
            contentDescription = null,
            tint = colors.mutedForeground,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            fontFamily = InterFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = colors.foreground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            fontFamily = InterFamily,
            fontSize = 12.5.sp,
            color = colors.mutedForeground,
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(onClick = onAction, shape = RoundedCornerShape(10.dp)) {
            Text(buttonLabel, color = colors.accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun CreateFileDialog(
    onDismiss: () -> Unit,
    onCreate: (String, Boolean) -> Unit,
) {
    val colors = LocalTerminalColors.current
    var name by remember { mutableStateOf("") }
    var isDir by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text("Create New Item", fontFamily = InterFamily, fontWeight = FontWeight.Bold, color = colors.foreground) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "File", true to "Folder").forEach { (dirOption, label) ->
                        val selected = isDir == dirOption
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.accent else colors.elevated)
                                .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(8.dp))
                                .clickable { isDir = dirOption }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) colors.onAccent else colors.foreground,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isDir) "Folder name" else "File name (e.g. script.sh)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_file_name_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, isDir) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            ) {
                Text(stringResource(R.string.action_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.mutedForeground)
            }
        },
    )
}
