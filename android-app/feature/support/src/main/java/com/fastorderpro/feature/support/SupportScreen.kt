package com.fastorderpro.feature.support

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors

@Composable
fun SupportRoute(
    onBack: () -> Unit,
    viewModel: SupportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var intentError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadInitial()
    }

    SupportScreen(
        state = state,
        intentError = intentError,
        onBack = onBack,
        onSelectTab = viewModel::selectTab,
        onSelectWhatsAppCategory = viewModel::selectWhatsAppCategory,
        onOpenWhatsApp = {
            val url = SupportIntentHelper.buildWhatsAppUrl(
                whatsappNumber = state.supportConfig.whatsappNumber,
                captainId = state.captainId,
                category = state.selectedWhatsAppCategory,
                defaultMessage = state.supportConfig.defaultWhatsappMessage
            )
            if (url == null) {
                intentError = "WhatsApp support number is not configured yet."
            } else {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: ActivityNotFoundException) {
                    intentError = "WhatsApp or browser is unavailable on this device."
                }
            }
        },
        onCallSupport = {
            val dialUri = SupportIntentHelper.buildDialUri(state.supportConfig.supportPhoneNumber)
            if (dialUri == null) {
                intentError = "Support phone number is not configured yet."
            } else {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, dialUri))
                } catch (_: ActivityNotFoundException) {
                    intentError = "Phone dialer is unavailable on this device."
                }
            }
        },
        onDraftChange = viewModel::updateDraft,
        onSubmitTicket = viewModel::submitTicket,
        onRetrySubmit = viewModel::retryFailedSubmission,
        onOpenTicket = viewModel::openTicket,
        onCloseTicketDetail = viewModel::closeDetail,
        onReplyTicket = viewModel::replyToSelectedTicket,
        onCloseTicket = viewModel::closeSelectedTicket,
        onFaqSearchChange = viewModel::onFaqSearchChange
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportScreen(
    state: SupportUiState,
    intentError: String?,
    onBack: () -> Unit,
    onSelectTab: (SupportTab) -> Unit,
    onSelectWhatsAppCategory: (SupportCategory) -> Unit,
    onOpenWhatsApp: () -> Unit,
    onCallSupport: () -> Unit,
    onDraftChange: ((TicketDraft) -> TicketDraft) -> Unit,
    onSubmitTicket: () -> Unit,
    onRetrySubmit: () -> Unit,
    onOpenTicket: (String) -> Unit,
    onCloseTicketDetail: () -> Unit,
    onReplyTicket: (String) -> Unit,
    onCloseTicket: () -> Unit,
    onFaqSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Customer Support", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onBack) {
                    Text("Back", color = FastOrderColors.TextSecondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }

        val err = intentError ?: state.errorMessage
        if (err != null) {
            item {
                FastOrderCard {
                    Text(err, color = FastOrderColors.Error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        when (state.activeTab) {
            SupportTab.CONTACT_AND_NEW -> {
                item {
                    FastOrderCard {
                        Text("Direct Support", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "WhatsApp opens with your Captain ID and category prefilled (you confirm sending).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SupportCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = state.selectedWhatsAppCategory == cat,
                                    onClick = { onSelectWhatsAppCategory(cat) },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenWhatsApp,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FastOrderColors.Success,
                                    contentColor = FastOrderColors.TextMain
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("WhatsApp Support")
                            }
                            OutlinedButton(
                                onClick = onCallSupport,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Call Support", color = FastOrderColors.PrimaryTeal)
                            }
                        }
                    }
                }

                item {
                    FastOrderCard {
                        Text("Create Support Ticket", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SupportCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = state.draft.category == cat,
                                    onClick = { onDraftChange { d -> d.copy(category = cat) } },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.draft.subject,
                            onValueChange = { v -> onDraftChange { d -> d.copy(subject = v) } },
                            label = { Text("Subject") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.draft.description,
                            onValueChange = { v -> onDraftChange { d -> d.copy(description = v) } },
                            label = { Text("Description") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.draft.orderReference,
                            onValueChange = { v -> onDraftChange { d -> d.copy(orderReference = v) } },
                            label = { Text("Order Reference (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        when (val sub = state.submissionState) {
                            is TicketSubmissionState.FailedUnsent -> {
                                Text(
                                    text = "Unsent: ${sub.error}",
                                    color = FastOrderColors.Error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = onRetrySubmit,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = FastOrderColors.Warning,
                                        contentColor = FastOrderColors.OnPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Retry Submission")
                                }
                            }
                            is TicketSubmissionState.Submitted -> {
                                Text(
                                    text = "Ticket submitted: ${sub.ticketId}",
                                    color = FastOrderColors.Success,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            else -> Unit
                        }

                        Button(
                            onClick = onSubmitTicket,
                            enabled = state.submissionState !is TicketSubmissionState.Submitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FastOrderColors.PrimaryTeal,
                                contentColor = FastOrderColors.OnPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (state.submissionState is TicketSubmissionState.Submitting) {
                                    "Submitting..."
                                } else {
                                    "Submit Ticket"
                                }
                            )
                        }
                    }
                }
            }

            SupportTab.MY_TICKETS -> {
                val selected = state.selectedTicket
                if (selected != null) {
                    item {
                        var replyText by remember { mutableStateOf("") }
                        FastOrderCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(selected.subject, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(onClick = onCloseTicketDetail) {
                                    Text("List", color = FastOrderColors.PrimaryTeal)
                                }
                            }
                            StatusBadge(text = selected.status.name, tone = BadgeTone.TEAL)
                            Spacer(modifier = Modifier.height(8.dp))
                            state.selectedTicketMessages.forEach { msg ->
                                Text(
                                    text = "${msg.senderRole.uppercase()}: ${msg.message}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            if (selected.status != SupportTicketStatus.CLOSED) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = replyText,
                                    onValueChange = { replyText = it },
                                    label = { Text("Reply") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            onReplyTicket(replyText)
                                            replyText = ""
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Send Reply")
                                    }
                                    OutlinedButton(onClick = onCloseTicket, modifier = Modifier.weight(1f)) {
                                        Text("Close Ticket", color = FastOrderColors.Warning)
                                    }
                                }
                            }
                        }
                    }
                } else if (state.tickets.isEmpty()) {
                    item {
                        FastOrderCard {
                            Text("You have no support tickets yet.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    items(state.tickets, key = { it.id }) { ticket ->
                        FastOrderCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(ticket.subject, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(text = ticket.status.name, tone = BadgeTone.TEAL)
                            }
                            Text("${ticket.category} • ${ticket.id}", style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(onClick = { onOpenTicket(ticket.id) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Open Conversation", color = FastOrderColors.PrimaryTeal)
                            }
                        }
                    }
                }
            }

            SupportTab.FAQS -> {
                item {
                    OutlinedTextField(
                        value = state.faqSearchQuery,
                        onValueChange = onFaqSearchChange,
                        label = { Text("Search FAQs") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.filteredFaqs.isEmpty()) {
                    item {
                        FastOrderCard {
                            Text("No published FAQs match your search.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    items(state.filteredFaqs, key = { it.id }) { faq ->
                        FastOrderCard {
                            Text(faq.category, style = MaterialTheme.typography.labelMedium, color = FastOrderColors.PrimaryTeal)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(faq.question, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(faq.answer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
