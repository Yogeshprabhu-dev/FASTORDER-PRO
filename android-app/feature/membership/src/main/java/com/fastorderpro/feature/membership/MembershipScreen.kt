package com.fastorderpro.feature.membership

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderErrorBanner
import com.fastorderpro.core.designsystem.component.FastOrderScreenHeader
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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                viewModel.attachScreenshot(mimeType, bytes)
            }
        }
    }

    MembershipScreen(
        state = state,
        onBack = onBack,
        onSelectPlan = viewModel::startManualPurchase,
        onRetryBackend = viewModel::retryBackendAvailability,
        onRetryPaymentRequests = viewModel::retryPaymentRequests,
        onUtrChanged = viewModel::onUtrChanged,
        onPickScreenshot = { screenshotPicker.launch("image/*") },
        onSubmitUpiPayment = viewModel::submitUpiPayment,
        onSelectRequest = viewModel::selectExistingRequest,
        onClearActiveRequest = viewModel::clearActiveRequest,
        onCopyUpiId = { upiId ->
            clipboard.setText(AnnotatedString(upiId))
        },
        onSaveQrCode = { upiId, payeeName ->
            savePlaceholderQrToGallery(context, upiId, payeeName)
        },
        onSendWhatsApp = { req ->
            val msg = WhatsAppPaymentMessageFormatter.formatVerificationMessage(
                captainId = req.captainId.ifBlank { state.profile?.uid.orEmpty() },
                paymentRequestId = req.paymentRequestId,
                planName = req.planName,
                amountInr = req.amountInr,
                utrReference = req.utrReference.orEmpty(),
                submittedAtMillis = req.submittedAtMillis ?: System.currentTimeMillis()
            )
            val url = WhatsAppPaymentMessageFormatter.buildWhatsAppUrl(
                phoneNumber = state.paymentConfig.supportWhatsappNumber,
                message = msg
            )
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    )
}

@Composable
fun MembershipScreen(
    state: MembershipUiState,
    onBack: () -> Unit,
    onSelectPlan: (MembershipPlan) -> Unit,
    onRetryBackend: () -> Unit = {},
    onRetryPaymentRequests: () -> Unit = {},
    onUtrChanged: (String) -> Unit = {},
    onPickScreenshot: () -> Unit = {},
    onSubmitUpiPayment: () -> Unit = {},
    onSelectRequest: (PaymentRequestItem) -> Unit = {},
    onClearActiveRequest: () -> Unit = {},
    onCopyUpiId: (String) -> Unit = {},
    onSaveQrCode: (String, String) -> Boolean = { _, _ -> false },
    onSendWhatsApp: (PaymentRequestItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val formatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FastOrderScreenHeader(
                title = "Membership & Plans",
                subtitle = "Manual UPI activation & verification",
                onBack = onBack
            )
        }

        if (state.backendUnavailableMessage != null) {
            item {
                FastOrderErrorBanner(
                    message = state.backendUnavailableMessage,
                    retryLabel = if (state.isBackendConfigured) "Retry Connection" else null,
                    onRetry = if (state.isBackendConfigured) onRetryBackend else null
                )
            }
        }

        if (state.statusMessage != null) {
            item {
                FastOrderCard {
                    Text(
                        text = state.statusMessage,
                        color = FastOrderColors.PrimaryTeal,
                        style = MaterialTheme.typography.bodyMedium
                    )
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

        val activeReq = state.activeRequest
        if (activeReq != null) {
            item {
                ManualUpiPaymentCard(
                    request = activeReq,
                    config = state.paymentConfig,
                    utrInput = state.utrInput,
                    isProcessing = state.isProcessing,
                    isUploadingScreenshot = state.isUploadingScreenshot,
                    onUtrChanged = onUtrChanged,
                    onPickScreenshot = onPickScreenshot,
                    onSubmitUpiPayment = onSubmitUpiPayment,
                    onCopyUpiId = onCopyUpiId,
                    onSaveQrCode = onSaveQrCode,
                    onSendWhatsApp = onSendWhatsApp,
                    onClose = onClearActiveRequest
                )
            }
        }

        item {
            Text("Manual UPI Plans (Admin Verified)", style = MaterialTheme.typography.titleMedium)
        }

        items(state.paymentConfig.plans, key = { it.id }) { plan ->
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
                    Text(
                        text = "₹${plan.priceInr}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = FastOrderColors.PrimaryTeal
                    )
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
                    Text(
                        if (state.effectiveStatus == MembershipStatus.ACTIVE) {
                            "Renew ${plan.title} via UPI"
                        } else {
                            "Pay ₹${plan.priceInr} via UPI"
                        }
                    )
                }
            }
        }

        item {
            Text("Payment Requests", style = MaterialTheme.typography.titleMedium)
        }

        if (state.requestsErrorMessage != null) {
            item {
                FastOrderErrorBanner(
                    message = state.requestsErrorMessage,
                    retryLabel = "Retry History",
                    onRetry = onRetryPaymentRequests
                )
            }
        }

        if (state.paymentRequests.isEmpty() && state.requestsErrorMessage == null) {
            item {
                FastOrderCard {
                    Text(
                        "No UPI payment requests yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.TextSecondary
                    )
                }
            }
        } else {
            items(state.paymentRequests, key = { it.paymentRequestId }) { req ->
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${req.planName} • ₹${req.amountInr}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Request: ${req.paymentRequestId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FastOrderColors.TextSecondary
                            )
                            if (!req.utrReference.isNullOrBlank()) {
                                Text(
                                    "UTR: ${req.utrReference}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                formatter.format(Date(req.createdAtMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = FastOrderColors.TextSecondary
                            )
                        }
                        StatusBadge(
                            text = if (req.status.isPendingVerification()) {
                                "PAYMENT_PENDING_VERIFICATION"
                            } else {
                                req.status.name
                            },
                            tone = when (req.status) {
                                PaymentRequestStatus.APPROVED -> BadgeTone.SUCCESS
                                PaymentRequestStatus.REJECTED, PaymentRequestStatus.EXPIRED -> BadgeTone.ERROR
                                else -> BadgeTone.WARNING
                            }
                        )
                    }
                    if (!req.rejectionReason.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Rejection reason: ${req.rejectionReason}",
                            color = FastOrderColors.Error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (req.status == PaymentRequestStatus.AWAITING_PAYMENT || req.status.isPendingVerification()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { onSelectRequest(req) }) {
                            Text(
                                if (req.status == PaymentRequestStatus.AWAITING_PAYMENT) {
                                    "Complete Payment Submission"
                                } else {
                                    "View Verification / Send WhatsApp"
                                },
                                color = FastOrderColors.PrimaryTeal
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Verified Payment History", style = MaterialTheme.typography.titleMedium)
        }

        if (state.paymentHistory.isEmpty()) {
            item {
                FastOrderCard {
                    Text(
                        "No verified payments recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.TextSecondary
                    )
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
                        Column {
                            Text("${pay.planName} • ₹${pay.amountInr}", style = MaterialTheme.typography.titleSmall)
                            Text(formatter.format(Date(pay.createdAtMillis)), style = MaterialTheme.typography.labelSmall)
                        }
                        StatusBadge(
                            text = if (pay.complimentary) "COMPLIMENTARY" else pay.status.name,
                            tone = when (pay.status) {
                                PaymentStatus.CAPTURED_VERIFIED -> BadgeTone.SUCCESS
                                PaymentStatus.FAILED, PaymentStatus.REFUNDED, PaymentStatus.DISPUTED -> BadgeTone.ERROR
                                PaymentStatus.CREATED -> BadgeTone.NEUTRAL
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualUpiPaymentCard(
    request: PaymentRequestItem,
    config: UpiPaymentConfig,
    utrInput: String,
    isProcessing: Boolean,
    isUploadingScreenshot: Boolean,
    onUtrChanged: (String) -> Unit,
    onPickScreenshot: () -> Unit,
    onSubmitUpiPayment: () -> Unit,
    onCopyUpiId: (String) -> Unit,
    onSaveQrCode: (String, String) -> Boolean,
    onSendWhatsApp: (PaymentRequestItem) -> Unit,
    onClose: () -> Unit
) {
    FastOrderCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Manual UPI Payment", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClose) {
                Text("Close", color = FastOrderColors.TextSecondary)
            }
        }

        Text(
            text = "Plan: ${request.planName} • Exact Amount: ₹${request.amountInr}",
            style = MaterialTheme.typography.titleSmall,
            color = FastOrderColors.PrimaryTeal
        )
        Text(
            text = "Request ID: ${request.paymentRequestId}",
            style = MaterialTheme.typography.labelSmall,
            color = FastOrderColors.TextSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        // Placeholder / Configurable UPI QR Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(FastOrderColors.SurfaceElevated)
                .border(1.dp, FastOrderColors.PrimaryTeal)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .background(androidx.compose.ui.graphics.Color.White)
                        .border(2.dp, androidx.compose.ui.graphics.Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "FASTORDER PRO",
                            color = androidx.compose.ui.graphics.Color.Black,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            "UPI QR",
                            color = androidx.compose.ui.graphics.Color.Black,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "₹${request.amountInr}",
                            color = androidx.compose.ui.graphics.Color.Black,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (config.upiConfigured) "UPI ID: ${config.upiId}" else "UPI ID not configured on backend yet",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (config.upiConfigured) {
                        OutlinedButton(onClick = { onCopyUpiId(config.upiId) }) {
                            Text("Copy UPI ID")
                        }
                    }
                    OutlinedButton(onClick = { onSaveQrCode(config.upiId, config.upiPayeeName) }) {
                        Text("Save QR")
                    }
                }
            }
        }

        if (config.paymentInstructions.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = config.paymentInstructions,
                style = MaterialTheme.typography.bodySmall,
                color = FastOrderColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (request.status == PaymentRequestStatus.AWAITING_PAYMENT || request.status == PaymentRequestStatus.CREATED) {
            OutlinedTextField(
                value = utrInput,
                onValueChange = onUtrChanged,
                label = { Text("UTR / UPI Transaction Reference") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickScreenshot,
                    enabled = !isUploadingScreenshot && !isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            isUploadingScreenshot -> "Uploading..."
                            request.screenshotStoragePath != null -> "Screenshot Attached ✓"
                            else -> "Attach Screenshot (Optional)"
                        }
                    )
                }
            }
            if (!config.storageConfigured) {
                Text(
                    "Note: Private screenshot storage is not configured yet; you can still submit UTR and send screenshot manually via WhatsApp.",
                    style = MaterialTheme.typography.labelSmall,
                    color = FastOrderColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onSubmitUpiPayment,
                enabled = !isProcessing && !isUploadingScreenshot && utrInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isProcessing) "Submitting..." else "Submit Payment Details")
            }
        } else if (request.status.isPendingVerification()) {
            StatusBadge(text = "PAYMENT_PENDING_VERIFICATION", tone = BadgeTone.WARNING)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Your UTR (${request.utrReference.orEmpty()}) is submitted. Membership activates only after admin verifies the credit in the FASTORDER PRO bank/UPI account.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { onSendWhatsApp(request) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Send Details via WhatsApp")
            }
            Text(
                text = "WhatsApp opens with a prefilled verification message. Manually attach your screenshot and tap Send.",
                style = MaterialTheme.typography.labelSmall,
                color = FastOrderColors.TextSecondary
            )
        }
    }
}

private fun savePlaceholderQrToGallery(context: Context, upiId: String, payeeName: String): Boolean {
    return runCatching {
        val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        paint.textSize = 36f
        canvas.drawText(payeeName, 300f, 180f, paint)
        paint.textSize = 28f
        canvas.drawText("UPI PAYMENT QR", 300f, 250f, paint)
        paint.textSize = 24f
        canvas.drawText(upiId.ifBlank { "Configure UPI ID on Backend" }, 300f, 340f, paint)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "fastorderpro_upi_qr_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FASTORDER-PRO")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        true
    }.getOrDefault(false)
}
