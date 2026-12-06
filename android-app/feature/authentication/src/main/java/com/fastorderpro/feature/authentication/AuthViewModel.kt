package com.fastorderpro.feature.authentication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.database.repository.ProfileLoadState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthMode {
    LOGIN,
    REGISTER,
    FORGOT_PASSWORD
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val displayName: String = "",
    val email: String = "",
    val password: String = "",
    val phone: String = "",
    val city: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: CaptainProfileRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val sessionState: StateFlow<AuthSessionState> = authRepository.observeSession()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AuthSessionState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val profileLoadState: StateFlow<ProfileLoadState> = sessionState
        .flatMapLatest { session ->
            when (session) {
                is AuthSessionState.SignedIn -> profileRepository.observeProfileState(session.uid)
                    .catch {
                        emit(
                            ProfileLoadState.Error(
                                "Your account could not be loaded. Please try again or contact support."
                            )
                        )
                    }
                else -> flowOf(ProfileLoadState.Loaded(null))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProfileLoadState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val captainProfile: StateFlow<CaptainProfile?> = sessionState
        .flatMapLatest { session ->
            when (session) {
                is AuthSessionState.SignedIn -> profileRepository.observeProfile(session.uid)
                    .catch { emit(null) }
                else -> flowOf(null)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null
        )

    fun setMode(mode: AuthMode) {
        _uiState.update {
            it.copy(mode = mode, errorMessage = null, infoMessage = null)
        }
    }

    fun onDisplayNameChange(value: String) = _uiState.update { it.copy(displayName = value, errorMessage = null) }
    fun onEmailChange(value: String) = _uiState.update { it.copy(email = value, errorMessage = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
    fun onPhoneChange(value: String) = _uiState.update { it.copy(phone = value, errorMessage = null) }
    fun onCityChange(value: String) = _uiState.update { it.copy(city = value, errorMessage = null) }

    fun submit() {
        val state = _uiState.value
        val emailError = AuthInputValidator.validateEmail(state.email)
        if (emailError != null) {
            _uiState.update { it.copy(errorMessage = emailError) }
            return
        }

        when (state.mode) {
            AuthMode.LOGIN -> {
                if (state.password.isEmpty()) {
                    _uiState.update { it.copy(errorMessage = "Password is required.") }
                    return
                }
                performAuthAction {
                    authRepository.signIn(state.email, state.password)
                }
            }

            AuthMode.REGISTER -> {
                val nameError = AuthInputValidator.validateDisplayName(state.displayName)
                val passwordError = AuthInputValidator.validatePassword(state.password)
                val error = nameError ?: passwordError
                if (error != null) {
                    _uiState.update { it.copy(errorMessage = error) }
                    return
                }
                performAuthAction {
                    authRepository.register(
                        displayName = state.displayName,
                        email = state.email,
                        password = state.password,
                        phone = state.phone,
                        city = state.city
                    )
                }
            }

            AuthMode.FORGOT_PASSWORD -> {
                performAuthAction(successMessage = "Password reset link sent to ${state.email.trim()}.") {
                    authRepository.sendPasswordReset(state.email)
                }
            }
        }
    }

    fun updateProfile(displayName: String, phone: String, city: String) {
        val session = sessionState.value as? AuthSessionState.SignedIn ?: return
        val nameError = AuthInputValidator.validateDisplayName(displayName)
        if (nameError != null) {
            _uiState.update { it.copy(errorMessage = nameError) }
            return
        }
        performAuthAction(successMessage = "Profile updated.") {
            profileRepository.updateEditableProfile(session.uid, displayName, phone, city)
        }
    }

    fun requestAccountDeletion() {
        val session = sessionState.value as? AuthSessionState.SignedIn ?: return
        performAuthAction(
            successMessage = "Account deletion request submitted. Automation is disabled."
        ) {
            profileRepository.requestAccountDeletion(session.uid)
        }
    }

    fun signOut() {
        authRepository.signOut()
        _uiState.value = AuthUiState()
    }

    private fun performAuthAction(
        successMessage: String? = null,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            val result = block()
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            password = "",
                            infoMessage = successMessage
                        )
                    }
                },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = mapSafeError(throwable)
                        )
                    }
                }
            )
        }
    }

    private fun mapSafeError(throwable: Throwable): String {
        val message = throwable.message.orEmpty()
        return when {
            message.contains("password is invalid", ignoreCase = true) ||
                message.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ->
                "Invalid email or password."
            message.contains("email address is already in use", ignoreCase = true) ->
                "An account with this email already exists."
            message.contains("network", ignoreCase = true) ->
                "Network unavailable. Check your internet connection and retry."
            else -> message.ifBlank { "Authentication request failed. Please try again." }
        }
    }
}
