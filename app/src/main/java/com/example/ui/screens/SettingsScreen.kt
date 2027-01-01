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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.StorageSetupStatus
import com.example.model.CursorStyle
import com.example.model.ShellMode
import com.example.model.TerminalPreferencesState
import com.example.ui.theme.AllTerminalSchemes
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: TerminalPreferencesState,
    storageStatus: StorageSetupStatus,
    activeRedIcon: Boolean,
    onBack: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onCursorStyleChange: (CursorStyle) -> Unit,
    onLineWrapChange: (Boolean) -> Unit,
    onExtraKeysChange: (Boolean) -> Unit,
    onStatusStripChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onShellModeChange: (ShellMode) -> Unit,
    onSetupStorage: () -> Unit,
    onOpenStorageFolder: () -> Unit,
    onSaveMirrorUrl: (String) -> Unit,
    onResetMirrorUrl: () -> Unit,
    onResetAllSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    var mirrorDraft by remember(preferences.bootstrapMirrorBaseUrl) {
        mutableStateOf(preferences.bootstrapMirrorBaseUrl)
    }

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
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.foreground,
                    )
                }
                Text(
                    text = "Settings & Themes",
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = colors.foreground,
                )
            }
        }
        HorizontalDivider(color = colors.border)

        Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live Terminal Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(colors.ansi[1]))
                            Box(Modifier.size(9.dp).clip(CircleShape).background(colors.ansi[3]))
                            Box(Modifier.size(9.dp).clip(CircleShape).background(colors.ansi[2]))
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "~ $ neofetch --short",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = preferences.fontSizeSp.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.promptUser,
                        )
                        Text(
                            text = "OS: Android · Termux Bootstrap Engine",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = preferences.fontSizeSp.sp,
                            color = colors.foreground,
                        )
                        Text(
                            text = "Theme: ${colors.name} (${preferences.fontSizeSp.roundToInt()}sp)",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = preferences.fontSizeSp.sp,
                            color = colors.accent,
                        )
                    }
                }

                // Color Scheme Swatches
                SectionTitle("COLOR SCHEME")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllTerminalSchemes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { scheme ->
                                val selected = scheme.id == preferences.themeId
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(scheme.background)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) scheme.accent else colors.border,
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable { onSelectTheme(scheme.id) }
                                        .padding(12.dp)
                                        .testTag("theme_card_${scheme.id}"),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = scheme.name,
                                                fontFamily = InterFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = scheme.foreground,
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = scheme.accent,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            listOf(scheme.ansi[1], scheme.ansi[2], scheme.ansi[3], scheme.ansi[4], scheme.ansi[5], scheme.ansi[6]).forEach { dot ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(11.dp)
                                                        .clip(CircleShape)
                                                        .background(dot),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Typography & Cursor Card
                SectionTitle("DISPLAY & CURSOR")
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Terminal Font Size", fontFamily = InterFamily, fontWeight = FontWeight.Medium, color = colors.foreground)
                                Text(
                                    text = "${preferences.fontSizeSp.roundToInt()} sp",
                                    fontFamily = JetBrainsMonoFamily,
                                    color = colors.accent,
                                )
                            }
                            Slider(
                                value = preferences.fontSizeSp,
                                onValueChange = onFontSizeChange,
                                valueRange = 10f..22f,
                                steps = 11,
                                colors = SliderDefaults.colors(
                                    thumbColor = colors.accent,
                                    activeTrackColor = colors.accent,
                                    inactiveTrackColor = colors.elevated,
                                ),
                                modifier = Modifier.testTag("font_size_slider"),
                            )
                        }

                        HorizontalDivider(color = colors.border)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Cursor Style", fontFamily = InterFamily, fontWeight = FontWeight.Medium, color = colors.foreground)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                CursorStyle.entries.forEach { style ->
                                    val selected = style == preferences.cursorStyle
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) colors.accent else colors.elevated)
                                            .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(8.dp))
                                            .clickable { onCursorStyleChange(style) }
                                            .padding(vertical = 8.dp)
                                            .testTag("cursor_${style.name.lowercase()}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = style.label,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) colors.onAccent else colors.foreground,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Toggles Card
                SectionTitle("BEHAVIOR")
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        SettingSwitchRow("Line Wrap", "Wrap long command output to viewport width", preferences.lineWrap, "toggle_line_wrap", onLineWrapChange)
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 14.dp))
                        SettingSwitchRow("Show Extra Keys Bar", "Display Termux CTRL, ALT, TAB & symbol keys", preferences.showExtraKeys, "toggle_extra_keys", onExtraKeysChange)
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 14.dp))
                        SettingSwitchRow("Show Status Strip", "Show compact shell, FILES shortcut & timer bar", preferences.showStatusStrip, "toggle_status_strip", onStatusStripChange)
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 14.dp))
                        SettingSwitchRow("Haptic Feedback", "Subtle vibration when tapping extra keys", preferences.hapticsEnabled, "toggle_haptics", onHapticsChange)
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(horizontal = 14.dp))
                        SettingSwitchRow("Keep Screen On", "Prevent display sleep during long commands", preferences.keepScreenOn, "toggle_keep_screen_on", onKeepScreenOnChange)
                    }
                }

                // Shell Engine Mode
                SectionTitle("SHELL ENGINE")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShellMode.entries.forEach { mode ->
                        val selected = mode == preferences.shellMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) colors.accent.copy(alpha = 0.12f) else colors.surface)
                                .border(1.dp, if (selected) colors.accent else colors.border, RoundedCornerShape(12.dp))
                                .clickable { onShellModeChange(mode) }
                                .padding(14.dp)
                                .testTag("shell_mode_${mode.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, color = colors.foreground)
                                Text(mode.description, fontFamily = InterFamily, fontSize = 12.sp, color = colors.mutedForeground)
                            }
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = colors.accent)
                            }
                        }
                    }
                }

                // Termux Shared Storage Setup
                SectionTitle("SHARED STORAGE (termux-setup-storage)")
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.SdStorage,
                                contentDescription = stringResource(R.string.cd_setup_storage),
                                tint = if (storageStatus.permissionGranted) colors.accent else colors.ansi[3],
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (storageStatus.permissionGranted && storageStatus.links.isNotEmpty()) {
                                        "Linked (${storageStatus.links.size} folders in ~/storage)"
                                    } else if (storageStatus.permissionGranted) {
                                        "Permission Granted · Ready to link"
                                    } else {
                                        "Storage Access Needed"
                                    },
                                    fontFamily = InterFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = colors.foreground,
                                )
                                Text(
                                    text = "Links shared, downloads, dcim, pictures, movies, music & SD card",
                                    fontFamily = InterFamily,
                                    fontSize = 11.5.sp,
                                    color = colors.mutedForeground,
                                )
                            }
                        }
                        if (storageStatus.links.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                storageStatus.links.forEach { link ->
                                    Text(
                                        text = link.name,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.5.sp,
                                        color = colors.accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.accent.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSetupStorage,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                modifier = Modifier.weight(1f).testTag("settings_setup_storage_button"),
                            ) {
                                Text(if (storageStatus.links.isNotEmpty()) "Re-Link Storage" else "Setup Storage")
                            }
                            if (storageStatus.links.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onOpenStorageFolder,
                                    modifier = Modifier.weight(1f).testTag("settings_browse_storage_button"),
                                ) {
                                    Text("Browse")
                                }
                            }
                        }
                    }
                }

                // Dynamic Launcher Icon Info
                SectionTitle("DYNAMIC LAUNCHER ICON")
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (activeRedIcon) colors.ansi[1] else colors.accent),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeRedIcon) "Currently RED (Session Active)" else "Currently GREEN (Idle)",
                                fontFamily = InterFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = colors.foreground,
                            )
                            Text(
                                text = "Turns red on launch & stays red while minimized. Turns back to green when all sessions are closed and you exit.",
                                fontFamily = InterFamily,
                                fontSize = 11.5.sp,
                                color = colors.mutedForeground,
                            )
                        }
                    }
                }

                // Bootstrap Mirror
                SectionTitle("BOOTSTRAP MIRROR URL")
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = mirrorDraft,
                            onValueChange = { mirrorDraft = it },
                            label = { Text("Base URL ending with /") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mirror_url_input"),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSaveMirrorUrl(mirrorDraft) },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                modifier = Modifier.weight(1f).testTag("save_mirror_button"),
                            ) {
                                Text(stringResource(R.string.action_save))
                            }
                            OutlinedButton(
                                onClick = {
                                    mirrorDraft = TerminalPreferencesState.DEFAULT_TERMUX_MIRROR
                                    onResetMirrorUrl()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.action_reset))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onResetAllSettings,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.ansi[1]),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reset_all_settings_button"),
                ) {
                    Text("Reset All Settings to Default", fontFamily = InterFamily, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    val colors = LocalTerminalColors.current
    Text(
        text = title,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = colors.mutedForeground,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalTerminalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, color = colors.foreground)
            Text(subtitle, fontFamily = InterFamily, fontSize = 12.sp, color = colors.mutedForeground)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
            ),
            modifier = Modifier.testTag(tag),
        )
    }
}
