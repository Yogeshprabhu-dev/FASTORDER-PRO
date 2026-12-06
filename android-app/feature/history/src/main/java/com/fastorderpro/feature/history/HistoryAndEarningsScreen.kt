package com.fastorderpro.feature.history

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.local.OrderHistoryEntity
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderScreenHeader
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryAndEarningsRoute(
    viewModel: HistoryAndEarningsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HistoryAndEarningsScreen(
        state = state,
        onSelectTab = viewModel::selectTab,
        onSearchChange = viewModel::onSearchQueryChange,
        onSelectPlatform = viewModel::selectPlatform,
        onSelectState = viewModel::selectAcceptanceState,
        onSelectDateRange = viewModel::selectDateRange,
        onLoadMore = viewModel::loadMore,
        onSyncNow = viewModel::syncNow,
        onSelectPeriod = viewModel::selectEarningsPeriod,
        onAddManualEarning = viewModel::addManualEarning
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryAndEarningsScreen(
    state: HistoryAndEarningsUiState,
    onSelectTab: (HistorySectionTab) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectPlatform: (DriverPlatform?) -> Unit,
    onSelectState: (AcceptanceState?) -> Unit,
    onSelectDateRange: (DateRangeFilter) -> Unit,
    onLoadMore: () -> Unit,
    onSyncNow: () -> Unit,
    onSelectPeriod: (EarningsPeriod) -> Unit,
    onAddManualEarning: (DriverPlatform, Double, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddManualDialog by remember { mutableStateOf(false) }

    if (showAddManualDialog) {
        AddManualEarningDialog(
            onDismiss = { showAddManualDialog = false },
            onConfirm = { platform, amount, note ->
                showAddManualDialog = false
                onAddManualEarning(platform, amount, note)
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FastOrderScreenHeader(
                title = "Earnings & History",
                subtitle = "Verified earnings & order verification log",
                trailingAction = {
                    TextButton(onClick = onSyncNow) {
                        Text("Sync", color = FastOrderColors.PrimaryTeal)
                    }
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistorySectionTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        label = { Text(if (tab == HistorySectionTab.HISTORY) "Order History" else "Earnings") }
                    )
                }
            }
        }

        if (state.syncMessage != null) {
            item {
                FastOrderCard {
                    Text(state.syncMessage, style = MaterialTheme.typography.bodyMedium, color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        if (state.activeTab == HistorySectionTab.HISTORY) {
            item {
                FastOrderCard {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        label = { Text("Search pickup, drop, or order ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Date Range", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DateRangeFilter.entries.forEach { range ->
                            FilterChip(
                                selected = state.dateRange == range,
                                onClick = { onSelectDateRange(range) },
                                label = { Text(range.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Platform", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.selectedPlatform == null,
                            onClick = { onSelectPlatform(null) },
                            label = { Text("All") }
                        )
                        DriverPlatform.entries.forEach { p ->
                            FilterChip(
                                selected = state.selectedPlatform == p,
                                onClick = { onSelectPlatform(p) },
                                label = { Text(p.shortName) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Acceptance State", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.selectedState == null,
                            onClick = { onSelectState(null) },
                            label = { Text("ALL") }
                        )
                        listOf(
                            AcceptanceState.DETECTED,
                            AcceptanceState.ELIGIBLE,
                            AcceptanceState.ACTION_REQUESTED,
                            AcceptanceState.ACCEPTED_CONFIRMED,
                            AcceptanceState.REJECTED_CONFIRMED,
                            AcceptanceState.IGNORED,
                            AcceptanceState.ACTION_FAILED,
                            AcceptanceState.UNKNOWN
                        ).forEach { st ->
                            FilterChip(
                                selected = state.selectedState == st,
                                onClick = { onSelectState(st) },
                                label = { Text(st.name) }
                            )
                        }
                    }
                }
            }

            if (state.pagedOrders.isEmpty()) {
                item {
                    FastOrderCard {
                        Text("No order history records match your filters.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                items(state.pagedOrders, key = { it.id }) { item ->
                    OrderHistoryRowCard(item)
                }
                if (state.hasMorePages) {
                    item {
                        OutlinedButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                            Text("Load More", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EarningsPeriod.entries.forEach { period ->
                            FilterChip(
                                selected = state.earningsPeriod == period,
                                onClick = { onSelectPeriod(period) },
                                label = { Text(period.label) }
                            )
                        }
                    }
                    TextButton(onClick = { showAddManualDialog = true }) {
                        Text("+ Manual", color = FastOrderColors.PrimaryTeal)
                    }
                }
            }

            state.earningsSummary?.let { summary ->
                item {
                    FastOrderCard {
                        Text("${summary.period.label} Earnings Summary", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        EarningsLine("VERIFIED (Confirmed Accepted)", "₹${"%.2f".format(summary.verifiedTotalInr)}", FastOrderColors.Success)
                        EarningsLine("MANUALLY ENTERED", "₹${"%.2f".format(summary.manualTotalInr)}", FastOrderColors.PrimaryTeal)
                        EarningsLine("ESTIMATED (Unconfirmed)", "₹${"%.2f".format(summary.estimatedTotalInr)}", FastOrderColors.Warning)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Confirmed orders: ${summary.confirmedOrdersCount} | Unconfirmed with fare: ${summary.unconfirmedWithFareCount}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                items(summary.platformBreakdowns, key = { it.platform.id }) { breakdown ->
                    FastOrderCard {
                        Text(breakdown.platform.displayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Verified: ₹${"%.2f".format(breakdown.verifiedInr)} (${breakdown.confirmedOrdersCount} orders)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FastOrderColors.Success
                        )
                        Text(
                            text = "Manual: ₹${"%.2f".format(breakdown.manualInr)} | Estimated: ₹${"%.2f".format(breakdown.estimatedInr)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderHistoryRowCard(item: OrderHistoryEntity) {
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }
    val stateEnum = AcceptanceState.entries.firstOrNull { it.name == item.acceptanceState } ?: AcceptanceState.UNKNOWN
    FastOrderCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${item.platformId.uppercase()} • ${formatter.format(Date(item.timestampMillis))}",
                style = MaterialTheme.typography.labelMedium
            )
            StatusBadge(
                text = stateEnum.name,
                tone = when (stateEnum) {
                    AcceptanceState.ACCEPTED_CONFIRMED -> BadgeTone.SUCCESS
                    AcceptanceState.ELIGIBLE, AcceptanceState.ACTION_REQUESTED -> BadgeTone.TEAL
                    AcceptanceState.ACTION_FAILED, AcceptanceState.REJECTED_CONFIRMED -> BadgeTone.ERROR
                    else -> BadgeTone.WARNING
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("Fare: ${item.fareInr?.let { "₹$it" } ?: "UNKNOWN"}", style = MaterialTheme.typography.titleMedium)
        Text("Pickup: ${item.pickupLocation ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyMedium)
        Text("Drop: ${item.destination ?: "UNKNOWN"}", style = MaterialTheme.typography.bodyMedium)
        Text(
            text = "Filter: ${item.filterDecision} — ${item.decisionReason}",
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun EarningsLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddManualEarningDialog(
    onDismiss: () -> Unit,
    onConfirm: (DriverPlatform, Double, String) -> Unit
) {
    var selectedPlatform by remember { mutableStateOf(DriverPlatform.RAPIDO) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Manual Earning") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DriverPlatform.entries.forEach { p ->
                        FilterChip(
                            selected = selectedPlatform == p,
                            onClick = { selectedPlatform = p },
                            label = { Text(p.shortName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (e.g., Cash trip)") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: return@Button
                    if (amt > 0.0) onConfirm(selectedPlatform, amt, noteText)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                )
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
