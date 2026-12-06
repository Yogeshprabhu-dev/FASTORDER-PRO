package com.fastorderpro.feature.membership

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MembershipRoute(
    onBack: () -> Unit,
    viewModel: MembershipViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MembershipScreen(
        state = state,
        onBack = onBack,
        onSelectPlan = viewModel::startManualPurchase,
        onRetryBackend = viewModel::retryBackendAvailability
    )
}

@Composable
fun MembershipScreen(
    state: MembershipUiState,
    onBack: () -> Unit,
    onSelectPlan: (MembershipPlan) -> Unit,
    onRetryBackend: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val formatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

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
                Text("Membership & Plans", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onBack) {
                    Text("Back", color = FastOrderColors.TextSecondary)
                }
            }
        }

        if (state.backendUnavailableMessage != null) {
            item {
                FastOrderCard {
                    Text(
                        text = state.backendUnavailableMessage,
                        color = FastOrderColors.Error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (state.isBackendConfigured) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = onRetryBackend) {
                            Text("Retry Connection", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
            }
        }

        if (state.statusMessage != null) {
            item {
                FastOrderCard {
                    Text(state.statusMessage, color = FastOrderColors.PrimaryTeal, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            val profile = state.profile
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Current Membership", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(
                        text = state.effectiveStatus.name,
                        tone = when (state.effectiveStatus) {
                            MembershipStatus.ACTIVE -> BadgeTone.SUCCESS
                            MembershipStatus.EXPIRED -> BadgeTone.ERROR
                            MembershipStatus.NONE -> BadgeTone.NEUTRAL
                        }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Plan: ${profile?.activePlanId?.uppercase() ?: "None"}" +
                        if (profile?.complimentary == true) " (COMPLIMENTARY)" else "",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Activated: ${profile?.membershipActivatedEpochMillis?.let { formatter.format(Date(it)) } ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Expires: ${profile?.membershipExpiryEpochMillis?.let { formatter.format(Date(it)) } ?: "—"}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Duration: ${state.remainingDuration}",
                    style = MaterialTheme.typography.labelMedium,
                    color = FastOrderColors.PrimaryTeal
                )
            }
        }

        item {
            Text("Manual Renewal Plans (No Auto-Billing)", style = MaterialTheme.typography.titleMedium)
        }

        items(MembershipPlan.entries, key = { it.id }) { plan ->
            FastOrderCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${plan.title} Plan", style = MaterialTheme.typography.titleMedium)
                        Text("Validity: ${plan.validityLabel}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("₹${plan.priceInr}", style = MaterialTheme.typography.headlineSmall, color = FastOrderColors.PrimaryTeal)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onSelectPlan(plan) },
                    enabled = !state.isProcessing && state.isBackendConfigured && state.isBackendAvailable,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FastOrderColors.PrimaryTeal,
                        contentColor = FastOrderColors.OnPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.effectiveStatus == MembershipStatus.ACTIVE) "Renew ${plan.title}" else "Activate ${plan.title}")
                }
            }
        }

        item {
            Text("Payment History", style = MaterialTheme.typography.titleMedium)
        }

        if (state.paymentHistory.isEmpty()) {
            item {
                FastOrderCard {
                    Text("No payment records yet.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(state.paymentHistory, key = { it.orderId }) { pay ->
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${pay.planName} • ₹${pay.amountInr}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatusBadge(
                            text = if (pay.complimentary) "COMPLIMENTARY" else pay.status.name,
                            tone = when {
                                pay.complimentary -> BadgeTone.TEAL
                                pay.status == PaymentStatus.CAPTURED_VERIFIED -> BadgeTone.SUCCESS
                                pay.status == PaymentStatus.FAILED || pay.status == PaymentStatus.DISPUTED -> BadgeTone.ERROR
                                else -> BadgeTone.WARNING
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Order: ${pay.orderId}", style = MaterialTheme.typography.labelMedium)
                    pay.paymentId?.let {
                        Text("Payment ID: $it", style = MaterialTheme.typography.labelMedium)
                    }
                    pay.failureReason?.let {
                        Text("Note: $it", style = MaterialTheme.typography.labelMedium, color = FastOrderColors.Warning)
                    }
                }
            }
        }
    }
}
