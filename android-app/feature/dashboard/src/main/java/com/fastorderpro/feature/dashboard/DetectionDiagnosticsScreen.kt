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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.engine.detection.DetectionDiagnosticsState
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import com.fastorderpro.engine.extraction.ValidationStatus

@Composable
fun DetectionDiagnosticsRoute(
    onBack: () -> Unit,
    viewModel: DetectionDiagnosticsViewModel = hiltViewModel()
) {
    val state by viewModel.diagnosticsState.collectAsStateWithLifecycle()
    DetectionDiagnosticsScreen(
        state = state,
        onBack = onBack,
        onInjectSynthetic = viewModel::injectSyntheticOrder,
        onInjectMissingFields = viewModel::injectMissingFieldsSample,
        onClear = viewModel::clearDiagnostics
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetectionDiagnosticsScreen(
    state: DetectionDiagnosticsState,
    onBack: () -> Unit,
    onInjectSynthetic: (DriverPlatform) -> Unit,
    onInjectMissingFields: () -> Unit,
    onClear: () -> Unit,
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
                Text("Detection Diagnostics", style = MaterialTheme.typography.headlineSmall)
                Row {
                    TextButton(onClick = onClear) {
                        Text("Clear", color = FastOrderColors.Warning)
                    }
                    TextButton(onClick = onBack) {
                        Text("Back", color = FastOrderColors.TextSecondary)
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
                    Text("Pipeline Status", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(
                        text = if (state.isObserving) "OBSERVING" else "IDLE",
                        tone = if (state.isObserving) BadgeTone.SUCCESS else BadgeTone.NEUTRAL
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DiagMetric("Received", state.totalReceived)
                    DiagMetric("Valid", state.validCount)
                    DiagMetric("Deduped", state.deduplicatedCount)
                    DiagMetric("Rejected", state.invalidOrLowConfidenceCount)
                }
            }
        }

        item {
            FastOrderCard {
                Text("Synthetic Test Events", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Inject synthetic payloads to verify local extraction, validation, and duplicate prevention.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DriverPlatform.entries.forEach { platform ->
                        OutlinedButton(onClick = { onInjectSynthetic(platform) }) {
                            Text(platform.shortName, color = FastOrderColors.PrimaryTeal)
                        }
                    }
                    OutlinedButton(onClick = onInjectMissingFields) {
                        Text("Missing Fields", color = FastOrderColors.Warning)
                    }
                }
            }
        }

        if (state.recentEvents.isEmpty()) {
            item {
                FastOrderCard {
                    Text(
                        text = "No order events observed yet.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(state.recentEvents, key = { it.eventId }) { event ->
                DetectedOrderCard(event = event)
            }
        }
    }
}

@Composable
private fun DetectedOrderCard(event: IncomingOrderEvent) {
    val badgeTone = when (event.validationStatus) {
        ValidationStatus.VALID -> BadgeTone.SUCCESS
        ValidationStatus.LOW_CONFIDENCE -> BadgeTone.WARNING
        ValidationStatus.INVALID, ValidationStatus.EXPIRED -> BadgeTone.ERROR
    }
    FastOrderCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${event.platform.displayName} • ${event.detectionSource.name}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            StatusBadge(text = event.validationStatus.name, tone = badgeTone)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Fare: ${event.fareInr?.let { "₹$it" } ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyLarge)
        Text("Pickup: ${event.pickupLocation ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyMedium)
        Text("Drop: ${event.destination ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyMedium)
        Text(
            text = "Pickup Dist: ${event.pickupDistanceKm?.let { "$it km" } ?: "UNKNOWN"} | Trip Dist: ${event.tripDistanceKm?.let { "$it km" } ?: "UNKNOWN"}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Duration: ${event.estimatedDurationMinutes?.let { "$it min" } ?: "UNKNOWN"} | Order ID: ${event.orderIdentifier ?: "UNKNOWN"}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Confidence: ${"%.0f".format(event.confidenceScore * 100)}%",
            style = MaterialTheme.typography.labelMedium,
            color = FastOrderColors.PrimaryTeal
        )
        if (event.validationReasons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = event.validationReasons.joinToString("; "),
                style = MaterialTheme.typography.labelMedium,
                color = FastOrderColors.Warning
            )
        }
    }
}

@Composable
private fun DiagMetric(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = FastOrderColors.PrimaryTeal
        )
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}
