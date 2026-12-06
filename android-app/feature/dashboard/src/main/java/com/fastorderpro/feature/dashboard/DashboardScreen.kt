package com.fastorderpro.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderBrandMark
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors

@Composable
fun DashboardRoute(
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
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
        onRetryProfile = viewModel::retryProfileLoad,
        onDismissNotice = viewModel::dismissNotice
    )
}

@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onToggleMasterSwitch: (Boolean) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnections: () -> Unit,
    onRetryProfile: () -> Unit,
    onDismissNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FastOrderBrandMark()
                StatusBadge(
                    text = if (state.masterSwitchEnabled) "ACTIVE" else "STANDBY",
                    tone = if (state.masterSwitchEnabled) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                )
            }
        }

        if (state.profileLoadError != null) {
            item {
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.profileLoadError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.Error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetryProfile) {
                            Text("Retry", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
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
                            color = FastOrderColors.Warning,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissNotice) {
                            Text("OK", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
            }
        }

        item {
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Master Automation",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Requires Accessibility, Notification Access, and active membership.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = state.masterSwitchEnabled,
                        onCheckedChange = onToggleMasterSwitch,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FastOrderColors.OnPrimary,
                            checkedTrackColor = FastOrderColors.PrimaryTeal
                        )
                    )
                }
            }
        }

        item {
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "System Permissions",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onOpenPermissions) {
                        Text("Setup", color = FastOrderColors.PrimaryTeal)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                PermissionRow("Accessibility Service", state.accessibilityGranted)
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow("Notification Listener", state.notificationListenerGranted)
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow("Foreground Service", state.foregroundServiceRunning)
            }
        }

        item {
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Order Activity",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onOpenDiagnostics) {
                        Text("Diagnostics", color = FastOrderColors.PrimaryTeal)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricItem("Detected", state.ordersDetectedCount.toString())
                    MetricItem("Matched", state.ordersMatchedCount.toString())
                    MetricItem("Accepted", state.ordersAcceptedCount.toString())
                    MetricItem("Failed", state.ordersFailedCount.toString())
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Supported Driver Platforms",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onOpenConnections) {
                    Text("Connections", color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        items(state.platforms, key = { it.platform.id }) { item ->
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.platform.displayName,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.compatibilityNote,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    StatusBadge(
                        text = if (item.isInstalled) "INSTALLED" else "NOT CHECKED",
                        tone = if (item.isInstalled) BadgeTone.TEAL else BadgeTone.NEUTRAL
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        StatusBadge(
            text = if (granted) "ENABLED" else "MISSING",
            tone = if (granted) BadgeTone.SUCCESS else BadgeTone.ERROR
        )
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = FastOrderColors.PrimaryTeal
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )
    }
}
