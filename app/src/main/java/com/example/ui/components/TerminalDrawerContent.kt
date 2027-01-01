package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppScreen
import com.example.model.BootstrapInstallInfo
import com.example.model.DeviceDiagnostics
import com.example.model.TerminalSession
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors

@Composable
fun TerminalDrawerContent(
    currentScreen: AppScreen,
    sessions: List<TerminalSession>,
    activeSessionId: String,
    diagnostics: DeviceDiagnostics,
    installInfo: BootstrapInstallInfo?,
    onNavigate: (AppScreen) -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onCloseSession: (String) -> Unit,
) {
    val colors = LocalTerminalColors.current
    ModalDrawerSheet(
        drawerContainerColor = colors.surface,
        drawerContentColor = colors.foreground,
        modifier = Modifier.width(300.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            // Classic Terminal Pro Brand Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.background)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.terminal_pro_logo_1798780462236),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = colors.foreground,
                    )
                    Text(
                        text = stringResource(R.string.pkg_display),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        color = colors.mutedForeground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (installInfo != null) colors.accent else colors.ansi[3]),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (installInfo != null) {
                                "Termux ${installInfo.arch}"
                            } else {
                                "${diagnostics.detectedArch.zipArch} · /bin/sh"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (installInfo != null) colors.accent else colors.ansi[3],
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "WORKSPACE",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.mutedForeground,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )

            DrawerNavRow(
                label = stringResource(R.string.nav_terminal),
                icon = Icons.Filled.Terminal,
                selected = currentScreen == AppScreen.TERMINAL,
                tag = "nav_terminal",
                onClick = { onNavigate(AppScreen.TERMINAL) },
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_bootstrap),
                icon = Icons.Filled.Download,
                selected = currentScreen == AppScreen.BOOTSTRAP,
                badge = if (installInfo != null) "OK" else "SETUP",
                tag = "nav_bootstrap",
                onClick = { onNavigate(AppScreen.BOOTSTRAP) },
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_snippets),
                icon = Icons.Filled.Code,
                selected = currentScreen == AppScreen.SNIPPETS,
                tag = "nav_snippets",
                onClick = { onNavigate(AppScreen.SNIPPETS) },
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_settings),
                icon = Icons.Filled.Settings,
                selected = currentScreen == AppScreen.SETTINGS,
                tag = "nav_settings",
                onClick = { onNavigate(AppScreen.SETTINGS) },
            )
            DrawerNavRow(
                label = stringResource(R.string.nav_about),
                icon = Icons.Filled.Info,
                selected = currentScreen == AppScreen.ABOUT,
                tag = "nav_about",
                onClick = { onNavigate(AppScreen.ABOUT) },
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = colors.border)
            Spacer(modifier = Modifier.height(10.dp))

            // Active Sessions List
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "SESSIONS (${sessions.size})",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.mutedForeground,
                )
                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("drawer_new_session_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_new_session),
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                sessions.forEach { session ->
                    val isActive = session.id == activeSessionId && currentScreen == AppScreen.TERMINAL
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) colors.elevated else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (isActive) colors.accent.copy(alpha = 0.4f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectSession(session.id) }
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("drawer_session_${session.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (session.isRunning) colors.ansi[3] else colors.accent),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 13.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = colors.foreground,
                            )
                            Text(
                                text = session.workingDir.substringAfterLast('/').ifEmpty { "/" },
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = colors.mutedForeground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (sessions.size > 1) {
                            IconButton(
                                onClick = { onCloseSession(session.id) },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_session),
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.height(48.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val colors = LocalTerminalColors.current
    NavigationDrawerItem(
        label = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    fontFamily = InterFamily,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 14.sp,
                )
                if (badge != null) {
                    Text(
                        text = badge,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (badge == "OK") colors.accent else colors.ansi[3],
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                (if (badge == "OK") colors.accent else colors.ansi[3]).copy(alpha = 0.14f),
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        },
        icon = {
            Icon(imageVector = icon, contentDescription = null)
        },
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = colors.accent.copy(alpha = 0.14f),
            selectedIconColor = colors.accent,
            selectedTextColor = colors.foreground,
            unselectedIconColor = colors.mutedForeground,
            unselectedTextColor = colors.mutedForeground,
        ),
        modifier = Modifier
            .padding(vertical = 2.dp)
            .testTag(tag),
    )
}
