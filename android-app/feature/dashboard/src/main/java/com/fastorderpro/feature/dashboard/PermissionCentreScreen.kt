package com.fastorderpro.feature.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.permissions.SettingsIntentFactory
import com.fastorderpro.core.permissions.SupportedPackageRegistry

@Composable
fun PermissionCentreRoute(
    onBack: () -> Unit,
    viewModel: PermissionCentreViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refresh()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PermissionCentreScreen(
        state = state,
        onBack = onBack,
        onOpenAccessibilitySettings = {
            context.startActivity(SettingsIntentFactory.accessibilitySettings())
        },
        onOpenNotificationListenerSettings = {
            context.startActivity(SettingsIntentFactory.notificationListenerSettings())
        },
        onRequestPostNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.startActivity(SettingsIntentFactory.appNotificationSettings(context.packageName))
            }
        },
        onOpenBatterySettings = {
            context.startActivity(SettingsIntentFactory.batteryOptimizationSettings(context.packageName))
        },
        onStartMonitorService = viewModel::startMonitorService,
        onStopMonitorService = viewModel::stopMonitorService,
        onRefresh = viewModel::refresh
    )
}

@Composable
fun PermissionCentreScreen(
    state: PermissionCentreUiState,
    onBack: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartMonitorService: () -> Unit,
    onStopMonitorService: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snapshot = state.snapshot
    val health = state.health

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
                Text("Permission Centre", style = MaterialTheme.typography.headlineSmall)
                Row {
                    TextButton(onClick = onRefresh) {
                        Text("Refresh", color = FastOrderColors.PrimaryTeal)
                    }
                    TextButton(onClick = onBack) {
                        Text("Back", color = FastOrderColors.TextSecondary)
                    }
                }
            }
        }

        if (state.statusMessage != null) {
            item {
                FastOrderCard {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.Warning
                    )
                }
            }
        }

        item {
            PermissionSetupCard(
                title = "Accessibility Service",
                description = "Required to observe supported driver app order screens locally. FASTORDER PRO never enables this silently.",
                badgeText = when {
                    snapshot.accessibilityEnabled && health.accessibilityConnected -> "CONNECTED"
                    snapshot.accessibilityEnabled -> "ENABLED (BINDING)"
                    else -> "DISABLED"
                },
                badgeTone = when {
                    snapshot.accessibilityEnabled && health.accessibilityConnected -> BadgeTone.SUCCESS
                    snapshot.accessibilityEnabled -> BadgeTone.WARNING
                    else -> BadgeTone.ERROR
                },
                buttonLabel = "Open Accessibility Settings",
                onAction = onOpenAccessibilitySettings
            )
        }

        item {
            PermissionSetupCard(
                title = "Notification Listener",
                description = "Required to receive incoming order notifications from the five supported driver apps.",
                badgeText = when {
                    snapshot.notificationListenerEnabled && health.notificationListenerConnected -> "CONNECTED"
                    snapshot.notificationListenerEnabled -> "ENABLED (BINDING)"
                    else -> "DISABLED"
                },
                badgeTone = when {
                    snapshot.notificationListenerEnabled && health.notificationListenerConnected -> BadgeTone.SUCCESS
                    snapshot.notificationListenerEnabled -> BadgeTone.WARNING
                    else -> BadgeTone.ERROR
                },
                buttonLabel = "Open Notification Access",
                onAction = onOpenNotificationListenerSettings
            )
        }

        item {
            PermissionSetupCard(
                title = "Foreground Notifications",
                description = "Required on Android 13+ to display the persistent monitoring notification while active.",
                badgeText = if (snapshot.postNotificationsGranted) "GRANTED" else "MISSING",
                badgeTone = if (snapshot.postNotificationsGranted) BadgeTone.SUCCESS else BadgeTone.ERROR,
                buttonLabel = "Grant Notification Permission",
                onAction = onRequestPostNotifications
            )
        }

        item {
            PermissionSetupCard(
                title = "Battery Optimization",
                description = "Unrestricted battery usage prevents Android from killing background order observation.",
                badgeText = if (snapshot.batteryOptimizationIgnored) "UNRESTRICTED" else "OPTIMIZED",
                badgeTone = if (snapshot.batteryOptimizationIgnored) BadgeTone.SUCCESS else BadgeTone.WARNING,
                buttonLabel = "Battery Settings",
                onAction = onOpenBatterySettings
            )
        }

        item {
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Foreground Monitor Service", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(
                        text = if (health.foregroundServiceRunning) "RUNNING" else "STOPPED",
                        tone = if (health.foregroundServiceRunning) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Last observed platform: ${health.lastObservedPlatform?.displayName ?: "None yet"}",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (health.lastDisconnectionReason != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Last disconnection: ${health.lastDisconnectionReason}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.Warning
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onStartMonitorService,
                        enabled = !health.foregroundServiceRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FastOrderColors.PrimaryTeal,
                            contentColor = FastOrderColors.OnPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start Service")
                    }
                    OutlinedButton(
                        onClick = onStopMonitorService,
                        enabled = health.foregroundServiceRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop Service", color = FastOrderColors.TextMain)
                    }
                }
            }
        }

        item {
            Text(
                text = "Installed Driver Applications",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(SupportedPackageRegistry.profiles, key = { it.platform.id }) { profile ->
            val installed = snapshot.installedPlatforms[profile.platform] == true
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.platform.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Package: ${profile.primaryPackageId}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    StatusBadge(
                        text = if (installed) "INSTALLED" else "NOT INSTALLED",
                        tone = if (installed) BadgeTone.TEAL else BadgeTone.NEUTRAL
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionSetupCard(
    title: String,
    description: String,
    badgeText: String,
    badgeTone: BadgeTone,
    buttonLabel: String,
    onAction: () -> Unit
) {
    FastOrderCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            StatusBadge(text = badgeText, tone = badgeTone)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(description, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onAction, modifier = Modifier.fillMaxWidth()) {
            Text(buttonLabel, color = FastOrderColors.PrimaryTeal)
        }
    }
}
