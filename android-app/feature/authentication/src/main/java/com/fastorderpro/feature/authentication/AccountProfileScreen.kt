package com.fastorderpro.feature.authentication

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardMembership
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.ProfileLoadState
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderConfirmDialog
import com.fastorderpro.core.designsystem.component.FastOrderErrorBanner
import com.fastorderpro.core.designsystem.component.FastOrderPrimaryButton
import com.fastorderpro.core.designsystem.component.FastOrderScreenHeader
import com.fastorderpro.core.designsystem.component.FastOrderSecondaryButton
import com.fastorderpro.core.designsystem.component.FastOrderTextField
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing
import com.fastorderpro.core.designsystem.theme.ThemePreference

@Composable
fun AccountProfileRoute(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    onSelectThemePreference: (ThemePreference) -> Unit = {},
    onOpenMembership: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenOwnerPortal: () -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel()
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val profile by viewModel.captainProfile.collectAsStateWithLifecycle()
    val profileLoadState by viewModel.profileLoadState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val profileError = when (val st = profileLoadState) {
        is ProfileLoadState.PermissionDenied -> st.message
        is ProfileLoadState.Error -> st.message
        else -> null
    }

    val signedIn = session as? AuthSessionState.SignedIn
    AccountProfileScreen(
        uid = signedIn?.uid.orEmpty(),
        email = signedIn?.email.orEmpty(),
        profile = profile,
        isLoading = uiState.isLoading,
        errorMessage = uiState.errorMessage ?: profileError,
        infoMessage = uiState.infoMessage,
        themePreference = themePreference,
        onSelectThemePreference = onSelectThemePreference,
        onOpenMembership = onOpenMembership,
        onOpenSupport = onOpenSupport,
        onOpenOwnerPortal = onOpenOwnerPortal,
        onSaveProfile = viewModel::updateProfile,
        onRequestDeletion = viewModel::requestAccountDeletion,
        onSignOut = viewModel::signOut
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountProfileScreen(
    uid: String,
    email: String,
    profile: CaptainProfile?,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    onSelectThemePreference: (ThemePreference) -> Unit = {},
    onOpenMembership: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenOwnerPortal: () -> Unit,
    onSaveProfile: (displayName: String, phone: String, city: String) -> Unit,
    onRequestDeletion: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var city by remember(profile?.city) { mutableStateOf(profile?.city.orEmpty()) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var ownerTapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(ownerTapCount) {
        if (ownerTapCount >= 5) {
            ownerTapCount = 0
            onOpenOwnerPortal()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(FastOrderSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.sm)
    ) {
        FastOrderScreenHeader(
            title = "Profile & Settings",
            subtitle = "Account, appearance, membership, and privacy"
        )

        errorMessage?.let { FastOrderErrorBanner(message = it) }

        infoMessage?.let {
            FastOrderCard {
                Text(it, color = FastOrderColors.Success, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Captain identity summary card
        FastOrderCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.sm)
            ) {
                val initial = (profile?.displayName?.firstOrNull() ?: email.firstOrNull() ?: 'C')
                    .uppercaseChar().toString()
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(FastOrderColors.PrimaryTeal.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleLarge,
                        color = FastOrderColors.PrimaryTeal,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName?.ifBlank { "Captain" } ?: "Captain",
                        style = MaterialTheme.typography.titleMedium,
                        color = FastOrderColors.TextMain
                    )
                    Text(
                        text = email.ifBlank { profile?.email.orEmpty() },
                        style = MaterialTheme.typography.bodyMedium,
                        color = FastOrderColors.TextSecondary
                    )
                    Text(
                        text = "ID: ${uid.ifBlank { profile?.uid.orEmpty() }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FastOrderColors.TextMuted
                    )
                }
            }
            Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)) {
                StatusBadge(
                    text = if (profile?.deletionRequested == true) {
                        "DELETION REQUESTED"
                    } else {
                        "Account: ${profile?.accountStatus?.name ?: AccountStatus.ACTIVE.name}"
                    },
                    tone = when {
                        profile?.accountStatus == AccountStatus.BLOCKED -> BadgeTone.ERROR
                        profile?.deletionRequested == true -> BadgeTone.WARNING
                        else -> BadgeTone.SUCCESS
                    }
                )
                StatusBadge(
                    text = "Plan: ${profile?.membershipStatus?.name ?: MembershipStatus.NONE.name}",
                    tone = when (profile?.membershipStatus) {
                        MembershipStatus.ACTIVE -> BadgeTone.SUCCESS
                        MembershipStatus.EXPIRED -> BadgeTone.ERROR
                        else -> BadgeTone.NEUTRAL
                    }
                )
            }
        }

        // Theme preference selector
        FastOrderCard {
            Text("Appearance", style = MaterialTheme.typography.titleMedium, color = FastOrderColors.TextMain)
            Text(
                text = "Choose how FASTORDER PRO adapts to your device theme.",
                style = MaterialTheme.typography.bodyMedium,
                color = FastOrderColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                ThemePreference.entries.forEach { option ->
                    val selected = themePreference == option
                    val icon = when (option) {
                        ThemePreference.SYSTEM -> Icons.Rounded.SettingsBrightness
                        ThemePreference.LIGHT -> Icons.Rounded.LightMode
                        ThemePreference.DARK -> Icons.Rounded.DarkMode
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectThemePreference(option) },
                        leadingIcon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FastOrderColors.PrimaryTeal.copy(alpha = 0.16f),
                            selectedLabelColor = FastOrderColors.PrimaryTeal,
                            selectedLeadingIconColor = FastOrderColors.PrimaryTeal
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = FastOrderSpacing.minTouchTarget)
                    )
                }
            }
        }

        // Quick navigation: Membership & Support
        FastOrderCard {
            Text("Membership & Support", style = MaterialTheme.typography.titleMedium, color = FastOrderColors.TextMain)
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FastOrderPrimaryButton(
                text = "Membership & UPI Plans",
                onClick = onOpenMembership,
                icon = Icons.Rounded.CardMembership
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FastOrderSecondaryButton(
                text = "Customer Support & FAQs",
                onClick = onOpenSupport,
                icon = Icons.Rounded.SupportAgent
            )
        }

        // Editable profile details
        FastOrderCard {
            Text("Captain Details", style = MaterialTheme.typography.titleMedium, color = FastOrderColors.TextMain)
            Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            FastOrderTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = "Display Name"
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FastOrderTextField(
                value = phone,
                onValueChange = { phone = it },
                label = "Phone Number"
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FastOrderTextField(
                value = city,
                onValueChange = { city = it },
                label = "City"
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            FastOrderPrimaryButton(
                text = "Save Profile",
                onClick = { onSaveProfile(displayName, phone, city) },
                loading = isLoading
            )
        }

        // Notifications & Privacy summary
        FastOrderCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = FastOrderColors.PrimaryTeal)
                Text("Notifications & Monitoring", style = MaterialTheme.typography.titleSmall, color = FastOrderColors.TextMain)
            }
            Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
            Text(
                text = "A persistent foreground notification is shown whenever live order monitoring is active. You can pause or stop monitoring anytime from the Home tab.",
                style = MaterialTheme.typography.bodyMedium,
                color = FastOrderColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FastOrderSpacing.xs)
            ) {
                Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = FastOrderColors.PrimaryTeal)
                Text("Privacy & Data Storage", style = MaterialTheme.typography.titleSmall, color = FastOrderColors.TextMain)
            }
            Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
            Text(
                text = "Order history stays in local Room storage with captain-scoped Firestore sync. Payment screenshots are stored privately and restricted to you and the authorized admin.",
                style = MaterialTheme.typography.bodyMedium,
                color = FastOrderColors.TextSecondary
            )
        }

        // Account actions
        FastOrderCard {
            FastOrderSecondaryButton(
                text = "Log Out",
                onClick = onSignOut,
                icon = Icons.Rounded.Logout
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))
            FastOrderSecondaryButton(
                text = "Request Account Deletion",
                onClick = { showDeleteDialog = true },
                icon = Icons.Rounded.DeleteOutline,
                isDestructive = true
            )
        }

        // Discreet build footer (5 taps opens Owner Portal)
        Text(
            text = "FASTORDER PRO • Build 1.0.0",
            style = MaterialTheme.typography.labelMedium,
            color = FastOrderColors.TextMuted,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable { ownerTapCount += 1 }
                .padding(vertical = FastOrderSpacing.sm)
        )
    }

    if (showDeleteDialog) {
        FastOrderConfirmDialog(
            title = "Request Account Deletion?",
            message = "Your account will be marked PENDING_DELETION and automation will be disabled. This action is logged.",
            confirmLabel = "Confirm",
            isDestructive = true,
            onConfirm = {
                showDeleteDialog = false
                onRequestDeletion()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}
