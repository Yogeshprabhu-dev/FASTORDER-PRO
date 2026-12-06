package com.fastorderpro.feature.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.FastOrderBrandMark
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.theme.FastOrderColors

@Composable
fun AuthRoute(
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AuthScreen(
        state = state,
        onModeChange = viewModel::setMode,
        onDisplayNameChange = viewModel::onDisplayNameChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onPhoneChange = viewModel::onPhoneChange,
        onCityChange = viewModel::onCityChange,
        onSubmit = viewModel::submit
    )
}

@Composable
fun AuthScreen(
    state: AuthUiState,
    onModeChange: (AuthMode) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onCityChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        FastOrderBrandMark()
        Spacer(modifier = Modifier.height(20.dp))

        FastOrderCard {
            Text(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Captain Sign In"
                    AuthMode.REGISTER -> "Create Captain Account"
                    AuthMode.FORGOT_PASSWORD -> "Reset Password"
                },
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Sign in with your registered email and password."
                    AuthMode.REGISTER -> "Register with email and password to manage your captain profile."
                    AuthMode.FORGOT_PASSWORD -> "Enter your registered email to receive a password reset link."
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (state.mode == AuthMode.REGISTER) {
                OutlinedTextField(
                    value = state.displayName,
                    onValueChange = onDisplayNameChange,
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = state.email,
                onValueChange = onEmailChange,
                label = { Text("Email Address") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (state.mode != AuthMode.FORGOT_PASSWORD) {
                OutlinedTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (state.mode == AuthMode.REGISTER) {
                OutlinedTextField(
                    value = state.phone,
                    onValueChange = onPhoneChange,
                    label = { Text("Phone Number (Optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.city,
                    onValueChange = onCityChange,
                    label = { Text("City (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (state.errorMessage != null) {
                Text(
                    text = state.errorMessage,
                    color = FastOrderColors.Error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (state.infoMessage != null) {
                Text(
                    text = state.infoMessage,
                    color = FastOrderColors.Success,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Button(
                onClick = onSubmit,
                enabled = !state.isLoading,
                colors = ButtonDefaults.buttonColors(
                    containerColor = FastOrderColors.PrimaryTeal,
                    contentColor = FastOrderColors.OnPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        color = FastOrderColors.OnPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = when (state.mode) {
                            AuthMode.LOGIN -> "Sign In"
                            AuthMode.REGISTER -> "Create Account"
                            AuthMode.FORGOT_PASSWORD -> "Send Reset Email"
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (state.mode) {
                    AuthMode.LOGIN -> {
                        TextButton(onClick = { onModeChange(AuthMode.REGISTER) }) {
                            Text("Create Account", color = FastOrderColors.PrimaryTeal)
                        }
                        TextButton(onClick = { onModeChange(AuthMode.FORGOT_PASSWORD) }) {
                            Text("Forgot Password?", color = FastOrderColors.TextSecondary)
                        }
                    }
                    AuthMode.REGISTER, AuthMode.FORGOT_PASSWORD -> {
                        TextButton(onClick = { onModeChange(AuthMode.LOGIN) }) {
                            Text("Back to Sign In", color = FastOrderColors.PrimaryTeal)
                        }
                    }
                }
            }
        }
    }
}
