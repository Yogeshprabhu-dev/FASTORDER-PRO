package com.fastorderpro.feature.owner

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors

@Composable
fun OwnerPortalRoute(
    onExit: () -> Unit,
    viewModel: OwnerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (val session = state.session) {
        OwnerSessionState.Locked, is OwnerSessionState.Denied -> {
            OwnerLoginScreen(
                deniedReason = (session as? OwnerSessionState.Denied)?.reason ?: state.message,
                onSignIn = viewModel::signInAsOwner,
                onVerifyCurrent = viewModel::verifyExistingSession,
                onBack = onExit
            )
        }

        OwnerSessionState.Verifying -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = FastOrderColors.PrimaryTeal)
                Spacer(modifier = Modifier.height(10.dp))
                Text("Verifying owner authorization with server...", style = MaterialTheme.typography.bodyMedium)
            }
        }

        is OwnerSessionState.Authorized -> {
            OwnerConsoleScreen(
                ownerEmail = session.email,
                state = state,
                onSelectTab = viewModel::selectTab,
                onSearchCaptains = viewModel::searchCaptains,
                onSetCaptainStatus = viewModel::setCaptainStatus,
                onManageMembership = viewModel::manageMembership,
                onSavePlan = viewModel::savePlan,
                onSearchPayments = viewModel::searchPayments,
                onExportCsv = viewModel::exportPaymentsCsv,
                onSearchTickets = viewModel::searchSupportTickets,
                onReplyTicket = viewModel::replyTicket,
                onSaveFaq = viewModel::saveFaq,
                onDeleteFaq = viewModel::deleteFaq,
                onPublishAnnouncement = viewModel::publishAnnouncement,
                onLockAndExit = {
                    viewModel.lockOwnerPanel()
                    onExit()
                }
            )
        }
    }
}

@Composable
private fun OwnerLoginScreen(
    deniedReason: String?,
    onSignIn: (String, String) -> Unit,
    onVerifyCurrent: () -> Unit,
    onBack: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        FastOrderCard {
            Text("Owner Authorization", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Restricted to the single provisioned FASTORDER PRO owner account. Verified server-side.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Owner Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Owner Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            if (deniedReason != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(deniedReason, color = FastOrderColors.Error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { onSignIn(email, password) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Verify & Enter Owner Panel")
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onVerifyCurrent, modifier = Modifier.fillMaxWidth()) {
                Text("Verify Active Session", color = FastOrderColors.PrimaryTeal)
            }
            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Return to App", color = FastOrderColors.TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerConsoleScreen(
    ownerEmail: String,
    state: OwnerConsoleUiState,
    onSelectTab: (OwnerTab) -> Unit,
    onSearchCaptains: (String) -> Unit,
    onSetCaptainStatus: (String, String, String, String?) -> Unit,
    onManageMembership: (String, String, Int, String, String, String?) -> Unit,
    onSavePlan: (String, String, Int, Int, Boolean, Boolean, String, String?) -> Unit,
    onSearchPayments: (String, String) -> Unit,
    onExportCsv: () -> Unit,
    onSearchTickets: (String, String, String) -> Unit,
    onReplyTicket: (String, String, String, String) -> Unit,
    onSaveFaq: (String?, String, String, String, Boolean, Int) -> Unit,
    onDeleteFaq: (String) -> Unit,
    onPublishAnnouncement: (String, String) -> Unit,
    onLockAndExit: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Owner Admin Panel", style = MaterialTheme.typography.headlineSmall)
                    Text(ownerEmail, style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = onLockAndExit) {
                    Text("Lock & Exit", color = FastOrderColors.Error)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OwnerTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.activeTab == tab,
                        onClick = { onSelectTab(tab) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }

        if (state.message != null) {
            item {
                FastOrderCard {
                    Text(state.message, color = FastOrderColors.PrimaryTeal, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        when (state.activeTab) {
            OwnerTab.OVERVIEW -> {
                item {
                    val s = state.stats
                    FastOrderCard {
                        Text("Platform Overview", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Captains: ${s.totalCaptains} total (${s.activeCaptains} active, ${s.blockedCaptains} blocked)", style = MaterialTheme.typography.bodyMedium)
                        Text("Memberships: ${s.activeMemberships} active, ${s.expiredMemberships} expired", style = MaterialTheme.typography.bodyMedium)
                        Text("New registrations (7d): ${s.newRegistrations}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Revenue: Daily ₹${s.dailyRevenueInr} | Weekly ₹${s.weeklyRevenueInr} | Monthly ₹${s.monthlyRevenueInr}", style = MaterialTheme.typography.bodyLarge, color = FastOrderColors.Success)
                        Text("Payments: ${s.successfulPayments} ok, ${s.failedPayments} failed, ${s.refunds} refunds", style = MaterialTheme.typography.bodyMedium)
                        Text("Open support tickets: ${s.openSupportTickets}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            OwnerTab.CAPTAINS -> {
                item {
                    var q by remember { mutableStateOf("") }
                    var reason by remember { mutableStateOf("Owner admin action") }
                    var hoursText by remember { mutableStateOf("24") }
                    FastOrderCard {
                        OutlinedTextField(
                            value = q,
                            onValueChange = { q = it },
                            label = { Text("Search Captain (ID, email, name, phone)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Audit Reason (Required)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = hoursText,
                            onValueChange = { hoursText = it },
                            label = { Text("Grant/Extend Hours") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onSearchCaptains(q) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Search Captains", color = FastOrderColors.PrimaryTeal)
                        }
                    }

                    state.captains.forEach { cap ->
                        Spacer(modifier = Modifier.height(10.dp))
                        FastOrderCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${cap.displayName} (${cap.email})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusBadge(
                                    text = cap.accountStatus,
                                    tone = if (cap.accountStatus == "ACTIVE") BadgeTone.SUCCESS else BadgeTone.ERROR
                                )
                            }
                            Text("ID: ${cap.uid}", style = MaterialTheme.typography.labelMedium)
                            Text("Membership: ${cap.membershipStatus} (${cap.activePlanId ?: "none"})", style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val next = if (cap.accountStatus == "BLOCKED") "ACTIVE" else "BLOCKED"
                                    onSetCaptainStatus(cap.uid, next, reason, null)
                                }) {
                                    Text(if (cap.accountStatus == "BLOCKED") "Unblock" else "Block", color = FastOrderColors.Error)
                                }
                                OutlinedButton(onClick = {
                                    onManageMembership(cap.uid, "GRANT_COMPLIMENTARY", hoursText.toIntOrNull() ?: 24, reason, "Complimentary grant", null)
                                }) {
                                    Text("Grant Comp", color = FastOrderColors.PrimaryTeal)
                                }
                                OutlinedButton(onClick = {
                                    onManageMembership(cap.uid, "EXTEND", hoursText.toIntOrNull() ?: 24, reason, "Owner extend", null)
                                }) {
                                    Text("Extend", color = FastOrderColors.Success)
                                }
                                OutlinedButton(onClick = {
                                    onManageMembership(cap.uid, "DEACTIVATE", 0, reason, "Owner deactivated", null)
                                }) {
                                    Text("Deactivate", color = FastOrderColors.Warning)
                                }
                            }
                        }
                    }
                }
            }

            OwnerTab.PAYMENTS -> {
                item {
                    var q by remember { mutableStateOf("") }
                    var status by remember { mutableStateOf("") }
                    FastOrderCard {
                        OutlinedTextField(
                            value = q,
                            onValueChange = { q = it },
                            label = { Text("Search Order / Payment / Captain ID") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("", "CAPTURED_VERIFIED", "FAILED", "REFUNDED", "DISPUTED").forEach { st ->
                                FilterChip(
                                    selected = status == st,
                                    onClick = {
                                        status = st
                                        onSearchPayments(q, st)
                                    },
                                    label = { Text(st.ifEmpty { "ALL" }) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSearchPayments(q, status) }, modifier = Modifier.weight(1f)) {
                                Text("Search", color = FastOrderColors.PrimaryTeal)
                            }
                            OutlinedButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                                Text("Export CSV", color = FastOrderColors.PrimaryTeal)
                            }
                        }
                        if (state.exportedCsv != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(state.exportedCsv, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                items(state.payments, key = { it.orderId }) { pay ->
                    FastOrderCard {
                        Text("${pay.orderId} • ₹${pay.amountInr} (${pay.status})", style = MaterialTheme.typography.titleMedium)
                        Text("Captain: ${pay.captainId} | Plan: ${pay.planId}", style = MaterialTheme.typography.bodyMedium)
                        pay.paymentId?.let { Text("Payment ID: $it", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }

            OwnerTab.PLANS -> {
                item {
                    var planId by remember { mutableStateOf("monthly") }
                    var planName by remember { mutableStateOf("Monthly") }
                    var priceText by remember { mutableStateOf("299") }
                    var hoursText by remember { mutableStateOf("720") }
                    var reason by remember { mutableStateOf("Future plan update") }
                    FastOrderCard {
                        Text("Manage Future Plans", style = MaterialTheme.typography.titleMedium)
                        Text("Price updates apply only to future purchases.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = planId, onValueChange = { planId = it }, label = { Text("Plan ID") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = planName, onValueChange = { planName = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("Price (₹)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = hoursText, onValueChange = { hoursText = it }, label = { Text("Duration (Hours)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                onSavePlan(
                                    planId,
                                    planName,
                                    priceText.toIntOrNull() ?: 299,
                                    hoursText.toIntOrNull() ?: 720,
                                    true,
                                    false,
                                    reason,
                                    null
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FastOrderColors.PrimaryTeal, contentColor = FastOrderColors.OnPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Plan")
                        }
                    }
                }
            }

            OwnerTab.SUPPORT -> {
                item {
                    var q by remember { mutableStateOf("") }
                    var st by remember { mutableStateOf("") }
                    FastOrderCard {
                        Text("Ticket Search & Filter", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text("Search Ticket / Captain / Subject") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("", "OPEN", "IN_PROGRESS", "WAITING_FOR_CAPTAIN", "RESOLVED", "CLOSED").forEach { statusOpt ->
                                FilterChip(
                                    selected = st == statusOpt,
                                    onClick = {
                                        st = statusOpt
                                        onSearchTickets(q, statusOpt, "")
                                    },
                                    label = { Text(statusOpt.ifEmpty { "ALL" }) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = { onSearchTickets(q, st, "") }, modifier = Modifier.fillMaxWidth()) {
                            Text("Search Tickets", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
                items(state.supportTickets, key = { it.id }) { ticket ->
                    var reply by remember { mutableStateOf("") }
                    var privateNote by remember(ticket.id, ticket.internalNote) { mutableStateOf(ticket.internalNote) }
                    var nextStatus by remember(ticket.id, ticket.status) { mutableStateOf(ticket.status) }
                    FastOrderCard {
                        Text("${ticket.subject} (${ticket.status})", style = MaterialTheme.typography.titleMedium)
                        Text("Captain: ${ticket.captainId} • ${ticket.category}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = reply, onValueChange = { reply = it }, label = { Text("Reply to Captain") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = privateNote, onValueChange = { privateNote = it }, label = { Text("Private Owner Note (Hidden from Captain)") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("IN_PROGRESS", "WAITING_FOR_CAPTAIN", "RESOLVED", "CLOSED").forEach { statusOpt ->
                                FilterChip(
                                    selected = nextStatus == statusOpt,
                                    onClick = { nextStatus = statusOpt },
                                    label = { Text(statusOpt) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(onClick = { onReplyTicket(ticket.id, reply, nextStatus, privateNote) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Send Reply & Update", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
                item {
                    var faqCat by remember { mutableStateOf("Permissions") }
                    var faqQ by remember { mutableStateOf("") }
                    var faqA by remember { mutableStateOf("") }
                    var faqOrder by remember { mutableStateOf("1") }
                    FastOrderCard {
                        Text("Manage FAQs", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = faqCat, onValueChange = { faqCat = it }, label = { Text("Category") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = faqQ, onValueChange = { faqQ = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = faqA, onValueChange = { faqA = it }, label = { Text("Answer") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = faqOrder, onValueChange = { faqOrder = it }, label = { Text("Order Index") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = {
                                onSaveFaq(null, faqCat, faqQ, faqA, true, faqOrder.toIntOrNull() ?: 1)
                                faqQ = ""
                                faqA = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FastOrderColors.PrimaryTeal, contentColor = FastOrderColors.OnPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Publish FAQ")
                        }
                    }
                }
                items(state.faqs, key = { it.id }) { faq ->
                    FastOrderCard {
                        Text("${faq.orderIndex}. ${faq.question} (${if (faq.published) "PUBLISHED" else "DRAFT"})", style = MaterialTheme.typography.titleMedium)
                        Text(faq.answer, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                onSaveFaq(faq.id, faq.category, faq.question, faq.answer, !faq.published, faq.orderIndex)
                            }) {
                                Text(if (faq.published) "Unpublish" else "Publish", color = FastOrderColors.Warning)
                            }
                            TextButton(onClick = { onDeleteFaq(faq.id) }) {
                                Text("Delete", color = FastOrderColors.Error)
                            }
                        }
                    }
                }
            }

            OwnerTab.AUDIT -> {
                item {
                    var annTitle by remember { mutableStateOf("") }
                    var annBody by remember { mutableStateOf("") }
                    FastOrderCard {
                        Text("Publish Announcement", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = annTitle, onValueChange = { annTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = annBody, onValueChange = { annBody = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { onPublishAnnouncement(annTitle, annBody) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Publish", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
                items(state.auditLogs, key = { it.id }) { log ->
                    FastOrderCard {
                        Text("${log.action} -> ${log.targetId}", style = MaterialTheme.typography.titleMedium)
                        Text("Actor: ${log.actorUid}", style = MaterialTheme.typography.labelMedium)
                        Text("Reason: ${log.reason}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
