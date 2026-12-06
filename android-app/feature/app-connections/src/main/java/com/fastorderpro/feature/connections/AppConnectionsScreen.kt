package com.fastorderpro.feature.connections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderElevatedCard
import com.fastorderpro.core.designsystem.component.FastOrderErrorBanner
import com.fastorderpro.core.designsystem.component.FastOrderScreenHeader
import com.fastorderpro.core.designsystem.component.FastOrderSecondaryButton
import com.fastorderpro.core.designsystem.component.FastOrderSectionHeader
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing
import com.fastorderpro.engine.acceptance.CompatibilityStatus
import com.fastorderpro.engine.acceptance.PlatformConnectionConfig

@Composable
fun AppConnectionsRoute(
    onBack: (() -> Unit)? = null,
    viewModel: AppConnectionsViewModel = hiltViewModel()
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

    AppConnectionsScreen(
        state = state,
        onBack = onBack,
        onToggleMaster = viewModel::toggleMasterAutoAccept,
        onToggleMonitoring = viewModel::togglePlatformMonitoring,
        onToggleAutoAccept = viewModel::togglePlatformAutoAccept,
        onToggleFastAccept = viewModel::toggleFastAccept,
        onRunSafeTest = viewModel::runSafeSyntheticEvaluation
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppConnectionsScreen(
    state: AppConnectionsUiState,
    onBack: (() -> Unit)?,
    onToggleMaster: (Boolean) -> Unit,
    onToggleMonitoring: (DriverPlatform, Boolean) -> Unit,
    onToggleAutoAccept: (DriverPlatform, Boolean) -> Unit,
    onToggleFastAccept: (DriverPlatform, Boolean) -> Unit,
    onRunSafeTest: (DriverPlatform) -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionsReady = state.permissions.accessibilityEnabled &&
        state.permissions.notificationListenerEnabled

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(FastOrderSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.sm)
    ) {
        item {
            FastOrderScreenHeader(
                title = "App Connections",
                subtitle = "Supported Indian driver platforms & safety gates",
                onBack = onBack
            )
        }

        if (state.notice != null) {
            item {
                FastOrderErrorBanner(message = state.notice)
            }
        }

        item {
            FastOrderElevatedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Master Auto Acceptor",
                            style = MaterialTheme.typography.titleMedium,
                            color = FastOrderColors.TextMain
                        )
                        Text(
                            text = "Requires permissions, healthy services, and device-verified compatibility.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = state.config.masterAutoAcceptEnabled,
                        onCheckedChange = onToggleMaster,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FastOrderColors.OnPrimary,
                            checkedTrackColor = FastOrderColors.PrimaryTeal
                        )
                    )
                }
                Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
                StatusBadge(
                    text = if (permissionsReady) "Permissions Ready" else "Permissions Required",
                    tone = if (permissionsReady) BadgeTone.SUCCESS else BadgeTone.WARNING
                )
            }
        }

        items(state.profiles, key = { it.platform.id }) { profile ->
            val conn = state.config.platformConfigs[profile.platform]
                ?: PlatformConnectionConfig(profile.platform)
            val installed = state.permissions.installedPlatforms[profile.platform] == true

            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.platform.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = FastOrderColors.TextMain
                        )
                        Text(
                            text = profile.packageId,
                            style = MaterialTheme.typography.labelSmall,
                            color = FastOrderColors.TextMuted
                        )
                    }
                    StatusBadge(
                        text = if (installed) "INSTALLED" else "NOT INSTALLED",
                        tone = if (installed) BadgeTone.TEAL else BadgeTone.NEUTRAL
                    )
                }

                Spacer(modifier = Modifier.height(FastOrderSpacing.xs))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
                ) {
                    StatusBadge(
                        text = profile.compatibilityStatus.name,
                        tone = when (profile.compatibilityStatus) {
                            CompatibilityStatus.VERIFIED_SUPPORTED -> BadgeTone.SUCCESS
                            CompatibilityStatus.OBSERVATION_READY_PENDING_DEVICE_TEST,
                            CompatibilityStatus.MANUAL_FALLBACK_ONLY -> BadgeTone.WARNING
                            CompatibilityStatus.UNSUPPORTED -> BadgeTone.ERROR
                        }
                    )
                    StatusBadge(
                        text = if (conn.monitoringEnabled) "Monitoring ON" else "Monitoring OFF",
                        tone = if (conn.monitoringEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                    )
                    StatusBadge(
                        text = "Manual Assist Available",
                        tone = BadgeTone.TEAL
                    )
                }

                Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
                Text(
                    text = "Supported: ${profile.supportedCapabilities.joinToString { it.name }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = FastOrderColors.Success
                )
                if (profile.unsupportedCapabilities.isNotEmpty()) {
                    Text(
                        text = "Unverified/Unsupported: ${profile.unsupportedCapabilities.joinToString { it.name }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = FastOrderColors.Warning
                    )
                }
                Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
                Text(
                    text = profile.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = FastOrderColors.TextSecondary
                )

                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
                SwitchRow("Monitoring Enabled", conn.monitoringEnabled) {
                    onToggleMonitoring(profile.platform, it)
                }
                SwitchRow("Assisted Auto Accept", conn.autoAcceptEnabled) {
                    onToggleAutoAccept(profile.platform, it)
                }
                SwitchRow("Fast Accept (0ms delay)", conn.fastAcceptPreferred) {
                    onToggleFastAccept(profile.platform, it)
                }

                Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
                FastOrderSecondaryButton(
                    text = "Run Safe Evaluation",
                    onClick = { onRunSafeTest(profile.platform) },
                    icon = Icons.Rounded.PlayArrow
                )
            }
        }

        if (state.acceptanceRecords.isNotEmpty()) {
            item {
                FastOrderSectionHeader(title = "Acceptance Verification Log")
            }
            items(state.acceptanceRecords, key = { it.eventId }) { rec ->
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rec.platform.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = FastOrderColors.TextMain
                        )
                        StatusBadge(
                            text = rec.state.name,
                            tone = when (rec.state) {
                                AcceptanceState.ACCEPTED_CONFIRMED -> BadgeTone.SUCCESS
                                AcceptanceState.ELIGIBLE, AcceptanceState.ACTION_REQUESTED -> BadgeTone.TEAL
                                AcceptanceState.UNKNOWN, AcceptanceState.IGNORED -> BadgeTone.WARNING
                                AcceptanceState.ACTION_FAILED, AcceptanceState.REJECTED_CONFIRMED -> BadgeTone.ERROR
                                else -> BadgeTone.NEUTRAL
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
                    Text(
                        text = rec.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = FastOrderColors.TextMain)
        Switch(
            checked = checked,
            onCheckedChange = onChanged,
            colors = SwitchDefaults.colors(
                checkedThumbColor = FastOrderColors.OnPrimary,
                checkedTrackColor = FastOrderColors.PrimaryTeal
            )
        )
    }
}
