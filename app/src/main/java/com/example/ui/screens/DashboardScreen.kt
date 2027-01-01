package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AuditLogEntry
import com.example.ui.GuardUiState
import com.example.ui.UiStrings
import com.example.ui.components.SafaShieldEmblem
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.SubtleMetricTile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusAllowed
import com.example.ui.theme.StatusAllowedContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: GuardUiState,
    strings: UiStrings,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onOpenAllowlistTab: () -> Unit,
    onResumeLockNow: () -> Unit,
    onToggleGuardEnabled: (Boolean) -> Unit,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.prefs
    val perms = uiState.permissionStatus
    val now = uiState.nowTickMillis
    val isPaused = prefs.isTemporarilyUnlocked(now)
    val isActive = prefs.guardEnabled && !isPaused

    val allowedCount = uiState.installedApps.count { it.isAllowed }
    val lockedCount = uiState.installedApps.count { !it.isAllowed }
    val newCount = uiState.installedApps.count { it.isRecentlyAdded }

    val heroTint = when {
        isActive -> MaterialTheme.colorScheme.primary
        isPaused -> StatusWarning
        else -> MaterialTheme.colorScheme.error
    }
    val heroContainer = when {
        isActive -> MaterialTheme.colorScheme.primaryContainer
        isPaused -> StatusWarningContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val heroTitle = when {
        isActive -> strings.guardActive
        isPaused -> strings.guardPaused
        else -> strings.guardDisabled
    }
    val heroDesc = when {
        isActive -> strings.guardActiveDesc
        isPaused -> strings.guardPausedDesc(prefs.remainingUnlockMinutes(now))
        else -> strings.guardDisabledDesc
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Protection Status Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(24.dp)
                    ),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            SafaShieldEmblem(
                                size = 58.dp,
                                shieldColor = heroTint,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                innerColor = MaterialTheme.colorScheme.surface
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPillBadge(
                                    text = heroTitle,
                                    containerColor = heroContainer,
                                    contentColor = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        heroTint
                                    }
                                )
                                Text(
                                    text = heroDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Compact 3-Metric Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SubtleMetricTile(
                            label = strings.filterAllowed,
                            value = allowedCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        SubtleMetricTile(
                            label = strings.filterLocked,
                            value = lockedCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        SubtleMetricTile(
                            label = strings.filterNew,
                            value = newCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isPaused || !prefs.guardEnabled) {
                            Button(
                                onClick = {
                                    if (isPaused) onResumeLockNow() else onToggleGuardEnabled(true)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("resume_guard_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.resumeLockNow)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onOpenAllowlistTab,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("hero_manage_allowlist_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Apps,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.navAllowlist)
                            }
                        }

                        IconButton(
                            onClick = onRefreshStatus,
                            modifier = Modifier.testTag("refresh_checklist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = strings.actionRefresh,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Section Header: 5-Item Setup Checklist
        item {
            Text(
                text = strings.setupChecklistTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(22.dp)
                    ),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ChecklistRow(
                        icon = Icons.Filled.Pin,
                        title = strings.checkPinSet,
                        isDone = perms.isPinSet,
                        badgeText = if (perms.isPinSet) strings.statusDone else strings.statusRequired,
                        actionLabel = null,
                        onClick = null,
                        testTag = "checklist_pin"
                    )
                    ChecklistRow(
                        icon = Icons.Filled.AccessibilityNew,
                        title = strings.checkAccessibility,
                        isDone = perms.isAccessibilityEnabled,
                        badgeText = if (perms.isAccessibilityEnabled) strings.statusDone else strings.statusRequired,
                        actionLabel = if (!perms.isAccessibilityEnabled) strings.actionEnable else null,
                        onClick = onOpenAccessibilitySettings,
                        testTag = "checklist_accessibility"
                    )
                    ChecklistRow(
                        icon = Icons.Filled.Layers,
                        title = strings.checkOverlay,
                        isDone = perms.isOverlayGranted,
                        badgeText = if (perms.isOverlayGranted) strings.statusDone else strings.statusRequired,
                        actionLabel = if (!perms.isOverlayGranted) strings.actionEnable else null,
                        onClick = onOpenOverlaySettings,
                        testTag = "checklist_overlay"
                    )
                    ChecklistRow(
                        icon = Icons.Filled.AdminPanelSettings,
                        title = strings.checkDeviceAdmin,
                        isDone = perms.isDeviceAdminActive,
                        badgeText = if (perms.isDeviceAdminActive) strings.statusDone else strings.statusRequired,
                        actionLabel = if (!perms.isDeviceAdminActive) strings.actionEnable else null,
                        onClick = onRequestDeviceAdmin,
                        testTag = "checklist_device_admin"
                    )
                    ChecklistRow(
                        icon = Icons.Filled.Apps,
                        title = strings.checkAllowlistCount,
                        isDone = perms.allowlistCount > 0,
                        badgeText = "${perms.allowlistCount}",
                        actionLabel = strings.actionManage,
                        onClick = onOpenAllowlistTab,
                        testTag = "checklist_allowlist_count"
                    )
                }
            }
        }

        // Section Header: Recent Protection Events
        item {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = strings.recentEventsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (prefs.auditLogs.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = strings.noEventsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(prefs.auditLogs.take(8), key = { "${it.timestampMillis}_${it.packageName}_${it.eventType}" }) { entry ->
                AuditLogRow(entry = entry)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ChecklistRow(
    icon: ImageVector,
    title: String,
    isDone: Boolean,
    badgeText: String,
    actionLabel: String?,
    onClick: (() -> Unit)?,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = if (isDone) StatusAllowedContainer else StatusWarningContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isDone) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isDone) StatusAllowed else StatusWarning,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (actionLabel != null) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        StatusPillBadge(
            text = badgeText,
            containerColor = if (isDone) StatusAllowedContainer else StatusWarningContainer,
            contentColor = if (isDone) StatusAllowed else StatusWarning
        )
    }
}

@Composable
private fun AuditLogRow(entry: AuditLogEntry) {
    val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.timestampMillis))
    val isBlocked = entry.eventType.startsWith("BLOCKED_") || entry.eventType.contains("LOCKED")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isBlocked) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isBlocked) MaterialTheme.colorScheme.error else StatusAllowed,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.eventType.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.packageName,
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = timeText,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
