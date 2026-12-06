package com.fastorderpro.feature.authentication

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.ProfileLoadState
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors

@Composable
fun AccountProfileRoute(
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
        onOpenMembership = onOpenMembership,
        onOpenSupport = onOpenSupport,
        onOpenOwnerPortal = onOpenOwnerPortal,
        onSaveProfile = viewModel::updateProfile,
        onRequestDeletion = viewModel::requestAccountDeletion,
        onSignOut = viewModel::signOut
    )
}

@Composable
fun AccountProfileScreen(
    uid: String,
    email: String,
    profile: CaptainProfile?,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onOpenMembership: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenOwnerPortal: () -> Unit,
    onSaveProfile: (String, String, String) -> Unit,
    onRequestDeletion: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var city by remember(profile?.city) { mutableStateOf(profile?.city.orEmpty()) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var buildInfoTapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(profile) {
        if (profile != null) {
            displayName = profile.displayName
            phone = profile.phone
            city = profile.city
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Request Account Deletion?") },
            text = {
                Text("This marks your captain account for deletion and disables order automation. Verified payment and audit records are retained as required.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onRequestDeletion()
                    }
                ) {
                    Text("Confirm Request", color = FastOrderColors.Error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = FastOrderColors.PrimaryTeal)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FastOrderCard {
            Text("Captain Account", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Captain ID: $uid", style = MaterialTheme.typography.bodyMedium)
            Text("Email: $email", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Account Status", style = MaterialTheme.typography.bodyLarge)
                val status = profile?.accountStatus ?: AccountStatus.ACTIVE
                StatusBadge(
                    text = if (profile?.deletionRequested == true) "DELETION REQUESTED" else status.name,
                    tone = when {
                        profile?.deletionRequested == true -> BadgeTone.WARNING
                        status == AccountStatus.ACTIVE -> BadgeTone.SUCCESS
                        else -> BadgeTone.ERROR
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Membership", style = MaterialTheme.typography.bodyLarge)
                val membership = profile?.membershipStatus ?: MembershipStatus.NONE
                StatusBadge(
                    text = membership.name,
                    tone = when (membership) {
                        MembershipStatus.ACTIVE -> BadgeTone.SUCCESS
                        MembershipStatus.EXPIRED -> BadgeTone.WARNING
                        MembershipStatus.NONE -> BadgeTone.NEUTRAL
                    }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenMembership,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Manage Membership & Plans", color = FastOrderColors.PrimaryTeal)
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenSupport,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Customer Support & FAQs", color = FastOrderColors.PrimaryTeal)
            }
        }

        FastOrderCard {
            Text("Profile Details", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone Number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text("City") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (errorMessage != null) {
                Text(errorMessage, color = FastOrderColors.Error, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (infoMessage != null) {
                Text(infoMessage, color = FastOrderColors.Success, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Button(
                onClick = { onSaveProfile(displayName, phone, city) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Profile")
            }
        }

        FastOrderCard {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign Out", color = FastOrderColors.TextMain)
            }
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(
                onClick = { showDeleteDialog = true },
                enabled = profile?.deletionRequested != true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (profile?.deletionRequested == true) {
                        "Account Deletion Requested"
                    } else {
                        "Request Account Deletion"
                    },
                    color = FastOrderColors.Error
                )
            }
        }

        // Discreet build-information entry; server enforces actual owner identity.
        Text(
            text = "FASTORDER PRO • Build 1.0.0",
            style = MaterialTheme.typography.labelMedium,
            color = FastOrderColors.TextMuted,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable {
                    buildInfoTapCount++
                    if (buildInfoTapCount >= 5) {
                        buildInfoTapCount = 0
                        onOpenOwnerPortal()
                    }
                }
                .padding(vertical = 8.dp)
        )
    }
}
