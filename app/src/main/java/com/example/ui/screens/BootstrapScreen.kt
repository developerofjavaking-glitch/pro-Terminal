package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DeviceSpecs
import com.example.model.BootstrapInstallInfo
import com.example.model.BootstrapPhase
import com.example.model.DeviceDiagnostics
import com.example.model.TermuxArch
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BootstrapScreen(
    diagnostics: DeviceDiagnostics,
    selectedArch: TermuxArch,
    phase: BootstrapPhase,
    installInfo: BootstrapInstallInfo?,
    mirrorBaseUrl: String,
    logs: List<String>,
    integrityReport: String?,
    symlinksPreview: List<String>,
    onBack: () -> Unit,
    onSelectArch: (TermuxArch) -> Unit,
    onInstallOfficial: () -> Unit,
    onImportLocalZip: () -> Unit,
    onCancel: () -> Unit,
    onVerify: () -> Unit,
    onRepatch: () -> Unit,
    onToggleSymlinks: () -> Unit,
    onUninstall: () -> Unit,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    val isBusy = phase is BootstrapPhase.Downloading ||
        phase is BootstrapPhase.Extracting ||
        phase is BootstrapPhase.Linking ||
        phase is BootstrapPhase.Configuring

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Sub-screen top bar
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
                    modifier = Modifier.testTag("bootstrap_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.foreground,
                    )
                }
                Text(
                    text = "Termux Bootstrapper",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = colors.foreground,
                )
            }
        }
        HorizontalDivider(color = colors.border)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Status Hero Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        (if (installInfo != null) colors.accent else colors.ansi[3]).copy(alpha = 0.16f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (installInfo != null) Icons.Filled.CheckCircle else Icons.Filled.Memory,
                                    contentDescription = null,
                                    tint = if (installInfo != null) colors.accent else colors.ansi[3],
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (installInfo != null) "Official Termux PREFIX Installed" else "Ready to Install Bootstrapper",
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = colors.foreground,
                                )
                                Text(
                                    text = if (installInfo != null) {
                                        "${installInfo.arch} · ${installInfo.fileCount} files · ${installInfo.symlinkCount} symlinks"
                                    } else {
                                        "Downloads directly from termux/termux-packages releases"
                                    },
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                        }

                        if (installInfo != null) {
                            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                .format(Date(installInfo.installedAtEpochMs))
                            HorizontalDivider(color = colors.border)
                            InfoRow("Archive Size", DeviceSpecs.formatBytes(installInfo.sizeBytes))
                            InfoRow("Installed At", dateStr)
                            InfoRow("SHA-256", "${installInfo.sha256.take(24)}…")
                            InfoRow(
                                "Execution Mode",
                                if (installInfo.nativeExecSupported) "Native Termux bash" else "System /bin/sh + PREFIX",
                            )
                        }

                        // Honest W^X note for Android 10+ devices
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.elevated)
                                .padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = colors.ansi[3],
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = diagnostics.selinuxExecNote,
                                fontFamily = InterFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = colors.mutedForeground,
                            )
                        }
                    }
                }

                // 5-Stage Visual Install Stepper
                BootstrapPipelineStepper(phase = phase, installed = installInfo != null)

                // Target Architecture Picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "TARGET ARCHITECTURE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.mutedForeground,
                    )
                    Text(
                        text = "Detected device ABI: ${diagnostics.supportedAbis.joinToString(", ")} → recommended ${diagnostics.detectedArch.zipArch}",
                        fontFamily = InterFamily,
                        fontSize = 12.sp,
                        color = colors.mutedForeground,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TermuxArch.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEach { arch ->
                                    val isSelected = arch == selectedArch
                                    val isRecommended = arch == diagnostics.detectedArch
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) colors.accent.copy(alpha = 0.14f) else colors.surface)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) colors.accent else colors.border,
                                                shape = RoundedCornerShape(12.dp),
                                            )
                                            .clickable(enabled = !isBusy) { onSelectArch(arch) }
                                            .padding(12.dp)
                                            .testTag("arch_chip_${arch.zipArch}"),
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = arch.zipArch,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isSelected) colors.accent else colors.foreground,
                                                )
                                                if (isRecommended) {
                                                    Text(
                                                        text = "AUTO",
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.onAccent,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(colors.accent)
                                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${arch.abiMatch} · ${arch.approxSizeMb}",
                                                fontFamily = InterFamily,
                                                fontSize = 11.sp,
                                                color = colors.mutedForeground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "Mirror: ${mirrorBaseUrl}bootstrap-${selectedArch.zipArch}.zip",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = colors.mutedForeground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Live Progress Card
                if (isBusy || phase is BootstrapPhase.Failed) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (phase is BootstrapPhase.Failed) colors.ansi[1] else colors.accent.copy(alpha = 0.6f),
                                RoundedCornerShape(14.dp),
                            ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when (phase) {
                                is BootstrapPhase.Downloading -> {
                                    val fraction = if (phase.totalBytes > 0) {
                                        (phase.bytesRead.toFloat() / phase.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else null
                                    Text(
                                        text = "Downloading bootstrap-${phase.arch.zipArch}.zip…",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = colors.accent,
                                    )
                                    if (fraction != null) {
                                        LinearProgressIndicator(
                                            progress = { fraction },
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                            color = colors.accent,
                                            trackColor = colors.elevated,
                                        )
                                        val etaSuffix = phase.etaSeconds?.let { " · ETA ${it}s" } ?: ""
                                        Text(
                                            text = "${DeviceSpecs.formatBytes(phase.bytesRead)} / ${DeviceSpecs.formatBytes(phase.totalBytes)} (${(fraction * 100).toInt()}%) · ${DeviceSpecs.formatBytes(phase.speedBytesPerSec)}/s$etaSuffix",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 11.sp,
                                            color = colors.mutedForeground,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                            color = colors.accent,
                                            trackColor = colors.elevated,
                                        )
                                        Text(
                                            text = "${DeviceSpecs.formatBytes(phase.bytesRead)} downloaded · ${DeviceSpecs.formatBytes(phase.speedBytesPerSec)}/s",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 11.sp,
                                            color = colors.mutedForeground,
                                        )
                                    }
                                }
                                is BootstrapPhase.Extracting -> {
                                    val frac = (phase.bytesProcessed.toFloat() / phase.totalZipBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                    Text(
                                        text = "Extracting archive… ${(frac * 100).toInt()}% (${phase.filesExtracted} files)",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = colors.accent,
                                    )
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                        color = colors.accent,
                                        trackColor = colors.elevated,
                                    )
                                    Text(
                                        text = phase.currentEntry,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.5.sp,
                                        color = colors.mutedForeground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                is BootstrapPhase.Linking -> {
                                    val frac = if (phase.totalSymlinks > 0) {
                                        (phase.symlinksCreated.toFloat() / phase.totalSymlinks).coerceIn(0f, 1f)
                                    } else 1f
                                    Text(
                                        text = "Creating POSIX symlinks (${phase.symlinksCreated}/${phase.totalSymlinks}) · ${(frac * 100).toInt()}%",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = colors.accent,
                                    )
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                        color = colors.accent,
                                        trackColor = colors.elevated,
                                    )
                                    if (phase.currentLink.isNotEmpty()) {
                                        Text(
                                            text = "ln -s ${phase.currentLink}",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 10.sp,
                                            color = colors.mutedForeground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                is BootstrapPhase.Configuring -> {
                                    Text(
                                        text = phase.message,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = colors.accent,
                                    )
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                        color = colors.accent,
                                        trackColor = colors.elevated,
                                    )
                                }
                                is BootstrapPhase.Failed -> {
                                    Text(
                                        text = "Installation Failed",
                                        fontFamily = InterFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = colors.ansi[1],
                                    )
                                    Text(
                                        text = phase.reason,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.5.sp,
                                        color = colors.foreground,
                                    )
                                }
                                else -> Unit
                            }
                        }
                    }
                }

                // Primary Actions
                if (isBusy) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_bootstrap_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.action_cancel), fontFamily = InterFamily, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = onInstallOfficial,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("install_bootstrap_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (installInfo != null) {
                                stringResource(R.string.action_reinstall_bootstrap)
                            } else {
                                stringResource(R.string.action_install_bootstrap)
                            },
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    OutlinedButton(
                        onClick = onImportLocalZip,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_bootstrap_zip_button"),
                    ) {
                        Icon(imageVector = Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_import_zip),
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Maintenance actions when installed
                if (installInfo != null && !isBusy) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onVerify,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("verify_bootstrap_button"),
                            ) {
                                Icon(imageVector = Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Verify", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onRepatch,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("repatch_bootstrap_button"),
                            ) {
                                Icon(imageVector = Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Re-Patch", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onToggleSymlinks,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("symlinks_bootstrap_button"),
                            ) {
                                Icon(imageVector = Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Symlinks", fontSize = 12.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onUninstall,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ansi[1]),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("uninstall_bootstrap_button"),
                            ) {
                                Icon(imageVector = Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }

                // Integrity Report
                if (integrityReport != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevated)
                            .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "INTEGRITY REPORT",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = integrityReport,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = colors.foreground,
                        )
                    }
                }

                // Symlinks preview
                if (symlinksPreview.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.elevated)
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "SYMLINKS.txt (first ${symlinksPreview.size} entries)",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        symlinksPreview.forEach { entry ->
                            Text(
                                text = entry,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = colors.mutedForeground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Live Installer Log Console
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "BOOTSTRAP LOG",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.mutedForeground,
                        )
                        if (logs.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onCopyLogs,
                                    modifier = Modifier.testTag("copy_bootstrap_logs_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.cd_copy_output),
                                        tint = colors.mutedForeground,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                IconButton(
                                    onClick = onClearLogs,
                                    modifier = Modifier.testTag("clear_bootstrap_logs_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_clear_terminal),
                                        tint = colors.mutedForeground,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    if (logs.isEmpty()) {
                        Text(
                            text = "Tap '${stringResource(R.string.action_install_bootstrap)}' or import a local bootstrap-${selectedArch.zipArch}.zip archive to begin.",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = colors.mutedForeground,
                        )
                    } else {
                        logs.forEach { line ->
                            val lineColor = when {
                                line.startsWith("[ERR]") -> colors.ansi[1]
                                line.startsWith("[OK]") || line.startsWith("[DONE]") -> colors.accent
                                line.startsWith("[WARN]") || line.startsWith("[NOTE]") -> colors.ansi[3]
                                line.startsWith("[HTTP]") || line.startsWith("[SHA256]") -> colors.ansi[6]
                                else -> colors.foreground
                            }
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                lineHeight = 15.sp,
                                color = lineColor,
                            )
                        }
                    }
                }

                // Environment Paths Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "ENVIRONMENT PATHS",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.mutedForeground,
                        )
                        InfoRow("PREFIX", diagnostics.prefixPath)
                        InfoRow("HOME", diagnostics.homePath)
                        InfoRow("Free Disk", DeviceSpecs.formatBytes(diagnostics.freeStorageMb * 1024L * 1024L))
                        InfoRow("Package", diagnostics.packageName)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalTerminalColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            fontFamily = InterFamily,
            fontSize = 11.5.sp,
            color = colors.mutedForeground,
            modifier = Modifier.width(104.dp),
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            color = colors.foreground,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BootstrapPipelineStepper(
    phase: BootstrapPhase,
    installed: Boolean,
) {
    val colors = LocalTerminalColors.current
    val steps = listOf("ABI", "Stream", "Extract", "Link", "Patch")
    val activeIdx = when (phase) {
        is BootstrapPhase.Downloading -> 1
        is BootstrapPhase.Extracting -> 2
        is BootstrapPhase.Linking -> 3
        is BootstrapPhase.Configuring -> 4
        is BootstrapPhase.Installed -> 5
        is BootstrapPhase.Failed -> -1
        is BootstrapPhase.NotInstalled -> if (installed) 5 else 0
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { idx, label ->
            val isDone = activeIdx > idx
            val isCurrent = activeIdx == idx
            val dotColor = when {
                isDone -> colors.accent
                isCurrent -> colors.ansi[6]
                activeIdx == -1 -> colors.ansi[1].copy(alpha = 0.7f)
                else -> colors.border
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isDone) colors.accent else dotColor.copy(alpha = 0.2f))
                        .border(1.2.dp, dotColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isDone) "✓" else "${idx + 1}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDone) colors.onAccent else dotColor,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    fontWeight = if (isCurrent || isDone) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent || isDone) colors.foreground else colors.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}
