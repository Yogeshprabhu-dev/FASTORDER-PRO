package com.fastorderpro.feature.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.designsystem.component.FastOrderBrandMark
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderErrorBanner
import com.fastorderpro.core.designsystem.component.FastOrderPrimaryButton
import com.fastorderpro.core.designsystem.component.FastOrderTextField
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.core.designsystem.theme.FastOrderSpacing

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
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(FastOrderSpacing.lg),
        verticalArrangement = Arrangement.Center
    ) {
        FastOrderBrandMark(subtitle = "Professional Driver Productivity")
        Spacer(modifier = Modifier.height(FastOrderSpacing.lg))

        FastOrderCard {
            Text(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Captain Sign In"
                    AuthMode.REGISTER -> "Create Captain Account"
                    AuthMode.FORGOT_PASSWORD -> "Reset Password"
                },
                style = MaterialTheme.typography.headlineSmall,
                color = FastOrderColors.TextMain
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.xxs))
            Text(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Sign in with your registered email and password."
                    AuthMode.REGISTER -> "Register with email and password to manage your captain profile."
                    AuthMode.FORGOT_PASSWORD -> "Enter your registered email to receive a password reset link."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = FastOrderColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.md))

            if (state.mode == AuthMode.REGISTER) {
                FastOrderTextField(
                    value = state.displayName,
                    onValueChange = onDisplayNameChange,
                    label = "Full Name",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            }

            FastOrderTextField(
                value = state.email,
                onValueChange = onEmailChange,
                label = "Email Address",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (state.mode == AuthMode.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (state.mode == AuthMode.FORGOT_PASSWORD) onSubmit() }
                )
            )
            Spacer(modifier = Modifier.height(FastOrderSpacing.sm))

            if (state.mode != AuthMode.FORGOT_PASSWORD) {
                FastOrderTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = "Password",
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (state.mode == AuthMode.REGISTER) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (state.mode == AuthMode.LOGIN) onSubmit() }
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = FastOrderColors.TextSecondary
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            }

            if (state.mode == AuthMode.REGISTER) {
                FastOrderTextField(
                    value = state.phone,
                    onValueChange = onPhoneChange,
                    label = "Phone Number (Optional)",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Next
                    )
                )
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
                FastOrderTextField(
                    value = state.city,
                    onValueChange = onCityChange,
                    label = "City (Optional)",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSubmit() })
                )
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            }

            state.errorMessage?.let { error ->
                FastOrderErrorBanner(message = error)
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            }

            state.infoMessage?.let { info ->
                Text(
                    text = info,
                    color = FastOrderColors.Success,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(FastOrderSpacing.sm))
            }

            FastOrderPrimaryButton(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Sign In"
                    AuthMode.REGISTER -> "Create Account"
                    AuthMode.FORGOT_PASSWORD -> "Send Reset Link"
                },
                onClick = onSubmit,
                loading = state.isLoading
            )

            Spacer(modifier = Modifier.height(FastOrderSpacing.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.mode != AuthMode.LOGIN) {
                    TextButton(onClick = { onModeChange(AuthMode.LOGIN) }) {
                        Text("Back to Sign In", color = FastOrderColors.PrimaryTeal)
                    }
                } else {
                    TextButton(onClick = { onModeChange(AuthMode.REGISTER) }) {
                        Text("Create Account", color = FastOrderColors.PrimaryTeal)
                    }
                }

                if (state.mode == AuthMode.LOGIN) {
                    TextButton(onClick = { onModeChange(AuthMode.FORGOT_PASSWORD) }) {
                        Text("Forgot Password?", color = FastOrderColors.TextSecondary)
                    }
                }
            }
        }
    }
}
