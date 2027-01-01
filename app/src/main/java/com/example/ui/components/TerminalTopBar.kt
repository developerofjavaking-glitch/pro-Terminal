package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.model.TerminalSession
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTerminalColors

@Composable
fun TerminalTopBar(
    sessions: List<TerminalSession>,
    activeSessionId: String,
    bootstrapInstalled: Boolean,
    searchActive: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onOpenBootstrap: () -> Unit,
    onCopyOutput: () -> Unit,
    onShareOutput: () -> Unit,
    onClearOutput: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTerminalColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.cd_open_drawer),
                    tint = colors.foreground,
                )
            }

            // Scrollable session tabs
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                sessions.forEach { session ->
                    val isSelected = session.id == activeSessionId
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) colors.elevated else colors.surface)
                            .border(
                                width = if (isSelected) 1.2.dp else 1.dp,
                                color = if (isSelected) colors.accent.copy(alpha = 0.7f) else colors.border,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable { onSelectSession(session.id) }
                            .padding(start = 10.dp, end = if (sessions.size > 1) 2.dp else 10.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("session_tab_${session.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            session.isRunning -> colors.ansi[3]
                                            isSelected -> colors.accent
                                            else -> colors.mutedForeground.copy(alpha = 0.5f)
                                        },
                                    ),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = session.title,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) colors.foreground else colors.mutedForeground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { onCloseSession(session.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_session),
                                    tint = colors.mutedForeground,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("new_session_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_new_session),
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.testTag("search_output_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search_output),
                    tint = if (searchActive) colors.accent else colors.mutedForeground,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onOpenBootstrap,
                modifier = Modifier.testTag("topbar_bootstrap_button"),
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Outlined.Download,
                        contentDescription = stringResource(R.string.cd_bootstrap_status),
                        tint = if (bootstrapInstalled) colors.accent else colors.ansi[3],
                        modifier = Modifier.size(20.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (bootstrapInstalled) colors.accent else colors.ansi[3]),
                    )
                }
            }

            IconButton(
                onClick = onCopyOutput,
                modifier = Modifier.testTag("copy_output_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_output),
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(18.dp),
                )
            }

            IconButton(
                onClick = onShareOutput,
                modifier = Modifier.testTag("share_output_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.cd_share_output),
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(18.dp),
                )
            }

            IconButton(
                onClick = onClearOutput,
                modifier = Modifier.testTag("clear_terminal_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = stringResource(R.string.cd_clear_terminal),
                    tint = colors.mutedForeground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.border),
    )
}
