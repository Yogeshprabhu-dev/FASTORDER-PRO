package com.fastorderpro.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderBrandMark
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderElevatedCard
import com.fastorderpro.core.designsystem.component.FastOrderErrorBanner
import com.fastorderpro.core.designsystem.component.FastOrderSecondaryButton
import com.fastorderpro.core.designsystem.component.FastOrderSectionHeader
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing

@Composable
fun DashboardRoute(
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenFilters: () -> Unit = {},
    onOpenEarnings: () -> Unit = {},
    onOpenMembership: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DashboardScreen(
        state = state,
        onToggleMasterSwitch = viewModel::onMasterSwitchToggleRequested,
        onOpenPermissions = onOpenPermissions,
        onOpenDiagnostics = onOpenDiagnostics,
        onOpenConnections = onOpenConnections,
        onOpenFilters = onOpenFilters,
        onOpenEarnings = onOpenEarnings,
        onOpenMembership = onOpenMembership,
        onOpenSupport = onOpenSupport,
        onRetryProfile = viewModel::retryProfileLoad,
        onDismissNotice = viewModel::dismissNotice
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onToggleMasterSwitch: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenFilters: () -> Unit = {},
    onOpenEarnings: () -> Unit = {},
    onOpenMembership: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onRetryProfile: () -> Unit = {},
    onDismissNotice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activePlatformsCount = state.platforms.count { it.isMonitoringEnabled }
    val installedPlatformsCount = state.platforms.count { it.isInstalled }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(FastOrderSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.sm)
    ) {
        // Header with brand & membership status
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FastOrderBrandMark(subtitle = "Driver Command Center")
                StatusBadge(
                    text = state.membershipStatus.name,
                    tone = when (state.membershipStatus) {
                        MembershipStatus.ACTIVE -> BadgeTone.SUCCESS
                        MembershipStatus.EXPIRED -> BadgeTone.ERROR
                        MembershipStatus.NONE -> BadgeTone.NEUTRAL
                    }
                )
            }
        }

        if (state.profileLoadError != null) {
            item {
                FastOrderErrorBanner(
                    message = state.profileLoadError,
                    retryLabel = "Retry Profile Sync",
                    onRetry = onRetryProfile
                )
            }
        }

        if (state.statusNotice != null) {
            item {
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.statusNotice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.TextMain,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissNotice) {
                            Text("Dismiss", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
            }
        }

        // Hero Monitoring & Automation Card
        item {
            FastOrderElevatedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusBadge(
                            text = if (state.masterSwitchEnabled) "MONITORING ACTIVE" else "STANDBY",
                            tone = if (state.masterSwitchEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                        )
                        Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
                        Text(
                            text = "Master Automation",
                            style = MaterialTheme.typography.titleLarge,
                            color = FastOrderColors.TextMain
                        )
                        Text(
                            text = if (state.masterSwitchEnabled) {
                                "Foreground monitoring active for $activePlatformsCount platform(s)"
                            } else {
                                "Paused • $installedPlatformsCount driver app(s) detected"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = state.masterSwitchEnabled,
                        onCheckedChange = onToggleMasterSwitch,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FastOrderColors.OnPrimary,
                            checkedTrackColor = FastOrderColors.PrimaryTeal,
                            uncheckedThumbColor = FastOrderColors.TextSecondary,
                            uncheckedTrackColor = FastOrderColors.Surface
                        )
                    )
                }

                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
                ) {
                    StatusBadge(
                        text = if (state.accessibilityGranted) "Accessibility Ready" else "Accessibility Needed",
                        tone = if (state.accessibilityGranted) BadgeTone.SUCCESS else BadgeTone.WARNING
                    )
                    StatusBadge(
                        text = if (state.notificationListenerGranted) "Notifications Ready" else "Notifications Needed",
                        tone = if (state.notificationListenerGranted) BadgeTone.SUCCESS else BadgeTone.WARNING
                    )
                    StatusBadge(
                        text = if (state.foregroundServiceRunning) "Service Running" else "Service Idle",
                        tone = if (state.foregroundServiceRunning) BadgeTone.TEAL else BadgeTone.NEUTRAL
                    )
                }

                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))

                FastOrderSecondaryButton(
                    text = "Open Permission Centre",
                    onClick = onOpenPermissions,
                    icon = Icons.Rounded.Security
                )
            }
        }

        // Statistics Grid (real counters only)
        item {
            FastOrderSectionHeader(
                title = "Activity Overview",
                actionLabel = "Earnings",
                onAction = onOpenEarnings
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                DashboardStatCard(
                    label = "Detected Orders",
                    value = state.ordersDetectedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
                DashboardStatCard(
                    label = "Filter Matched",
                    value = state.ordersMatchedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                DashboardStatCard(
                    label = "Confirmed Accepted",
                    value = state.ordersAcceptedCount.toString(),
                    accentSuccess = true,
                    modifier = Modifier.weight(1f)
                )
                DashboardStatCard(
                    label = "Verification Failed",
                    value = state.ordersFailedCount.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Membership Summary Card
        item {
            FastOrderCard(onClick = onOpenMembership) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Membership",
                            style = MaterialTheme.typography.titleMedium,
                            color = FastOrderColors.TextMain
                        )
                        Text(
                            text = state.membershipExpiryLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.TextSecondary
                        )
                    }
                    StatusBadge(
                        text = if (state.membershipStatus == MembershipStatus.ACTIVE) "ACTIVE" else "MANAGE",
                        tone = if (state.membershipStatus == MembershipStatus.ACTIVE) BadgeTone.SUCCESS else BadgeTone.TEAL
                    )
                }
            }
        }

        // Quick Actions
        item {
            FastOrderSectionHeader(title = "Quick Actions")
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                QuickActionChip("Smart Filters", Icons.Rounded.Tune, onOpenFilters)
                QuickActionChip("App Connections", Icons.Rounded.Link, onOpenConnections)
                QuickActionChip("Earnings", Icons.Rounded.AccountBalanceWallet, onOpenEarnings)
                QuickActionChip("Membership", Icons.Rounded.CardMembership, onOpenMembership)
                QuickActionChip("Support", Icons.Rounded.SupportAgent, onOpenSupport)
                QuickActionChip("Diagnostics", Icons.Rounded.BugReport, onOpenDiagnostics)
            }
        }

        // Connected Platforms Summary
        item {
            FastOrderSectionHeader(
                title = "Supported Driver Apps",
                actionLabel = "Configure",
                onAction = onOpenConnections
            )
        }

        items(state.platforms, key = { it.platform.name }) { item ->
            FastOrderCard(onClick = onOpenConnections) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.platform.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = FastOrderColors.TextMain
                        )
                        Text(
                            text = item.compatibilityNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = FastOrderColors.TextSecondary
                        )
                    }
                    StatusBadge(
                        text = when {
                            item.isMonitoringEnabled -> "MONITORING"
                            item.isInstalled -> "INSTALLED"
                            else -> "NOT INSTALLED"
                        },
                        tone = when {
                            item.isMonitoringEnabled -> BadgeTone.SUCCESS
                            item.isInstalled -> BadgeTone.TEAL
                            else -> BadgeTone.NEUTRAL
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accentSuccess: Boolean = false
) {
    FastOrderCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = FastOrderColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = if (accentSuccess) FastOrderColors.Success else FastOrderColors.TextMain
        )
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    AssistChip(
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = FastOrderColors.TextMain
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FastOrderColors.PrimaryTeal,
                modifier = Modifier.size(18.dp)
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            containerColor = FastOrderColors.Surface
        ),
        border = AssistChipDefaults.assistChipBorder(
            enabled = true,
            borderColor = FastOrderColors.SurfaceBorder
        )
    )
}
