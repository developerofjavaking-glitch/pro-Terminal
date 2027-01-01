package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BootstrapInstallInfo
import com.example.model.DeviceDiagnostics
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors

@Composable
fun AboutScreen(
    diagnostics: DeviceDiagnostics,
    installInfo: BootstrapInstallInfo?,
    onBack: () -> Unit,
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
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("about_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = colors.foreground,
                    )
                }
                Text(
                    text = "About Terminal Pro",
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
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.terminal_pro_logo_1798780462236),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.5.dp, colors.accent.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = colors.foreground,
                    )
                    Text(
                        text = "Version 1.0 · Classic Edition",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        color = colors.accent,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.app_tagline),
                        fontFamily = InterFamily,
                        fontSize = 13.5.sp,
                        color = colors.mutedForeground,
                        textAlign = TextAlign.Center,
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AboutLine("Package ID", diagnostics.packageName)
                        AboutLine("Creator", stringResource(R.string.creator_handle))
                        AboutLine("Bootstrap Source", "termux/termux-packages")
                        AboutLine("Device", "${diagnostics.manufacturer} ${diagnostics.model}")
                        AboutLine("Android / API", "${diagnostics.androidVersion} (API ${diagnostics.apiLevel})")
                        AboutLine("Kernel", diagnostics.kernelVersion)
                        AboutLine("Termux Arch", diagnostics.detectedArch.zipArch)
                        AboutLine(
                            "Bootstrap State",
                            if (installInfo != null) "Installed (${installInfo.fileCount} files)" else "Not installed",
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, colors.border, RoundedCornerShape(14.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "OPEN SOURCE & ARCHITECTURE",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent,
                        )
                        Text(
                            text = "Built natively with Kotlin, Jetpack Compose, Material 3, OkHttp, and DataStore Preferences. Supports official Termux bootstrap archives for aarch64, arm, x86_64, and i686 with SYMLINKS.txt reconstruction, SHA-256 verification, and offline SAF import.",
                            fontFamily = InterFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = colors.mutedForeground,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun AboutLine(label: String, value: String) {
    val colors = LocalTerminalColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontFamily = InterFamily, fontSize = 12.5.sp, color = colors.mutedForeground)
        Text(value, fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp, color = colors.foreground)
    }
}
