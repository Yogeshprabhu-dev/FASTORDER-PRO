package com.fastorderpro.feature.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.accessibility.FastOrderAccessibilityService
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.permissions.AndroidPermissionChecker
import com.google.firebase.auth.FirebaseAuth
import com.fastorderpro.core.permissions.PermissionSnapshot
import com.fastorderpro.core.permissions.ServiceHealthRegistry
import com.fastorderpro.core.permissions.ServiceHealthState
import com.fastorderpro.engine.acceptance.AcceptanceGuards
import com.fastorderpro.engine.acceptance.AssistedAcceptanceCoordinator
import com.fastorderpro.engine.acceptance.AutoAcceptorConfig
import com.fastorderpro.engine.acceptance.PlatformCompatibilityProfile
import com.fastorderpro.engine.acceptance.PlatformConnectionConfig
import com.fastorderpro.engine.acceptance.SafeAccessibilityActionExecutor
import com.fastorderpro.engine.decision.PlatformFilterConfig
import com.fastorderpro.engine.detection.SyntheticOrderFactory
import com.fastorderpro.engine.extraction.OrderTextExtractor
import com.fastorderpro.engine.verification.AcceptanceStateMachine
import com.fastorderpro.engine.verification.OrderAcceptanceRecord
import com.fastorderpro.feature.filters.FilterPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppConnectionsUiState(
    val config: AutoAcceptorConfig = AutoAcceptorConfig(),
    val profiles: List<PlatformCompatibilityProfile> = emptyList(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val health: ServiceHealthState = ServiceHealthState(),
    val acceptanceRecords: List<OrderAcceptanceRecord> = emptyList(),
    val notice: String? = null
)

@HiltViewModel
class AppConnectionsViewModel @Inject constructor(
    private val preferencesRepository: AutoAcceptorPreferencesRepository,
    private val filterRepository: FilterPreferencesRepository,
    private val profilesSet: Set<@JvmSuppressWildcards PlatformCompatibilityProfile>,
    private val permissionChecker: AndroidPermissionChecker,
    private val serviceHealthRegistry: ServiceHealthRegistry,
    private val stateMachine: AcceptanceStateMachine,
    private val coordinator: AssistedAcceptanceCoordinator,
    private val safeExecutor: SafeAccessibilityActionExecutor,
    private val textExtractor: OrderTextExtractor,
    private val profileRepository: CaptainProfileRepository,
    private val firebaseAuth: FirebaseAuth
) : ViewModel() {

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    private val _notice = MutableStateFlow<String?>(null)

    private val orderedProfiles: List<PlatformCompatibilityProfile> =
        DriverPlatform.entries.mapNotNull { platform ->
            profilesSet.firstOrNull { it.platform == platform }
        }

    val uiState: StateFlow<AppConnectionsUiState> = combine(
        preferencesRepository.observeConfig(),
        _permissions,
        serviceHealthRegistry.healthState,
        stateMachine.records,
        _notice
    ) { config, perms, health, records, notice ->
        AppConnectionsUiState(
            config = config,
            profiles = orderedProfiles,
            permissions = perms,
            health = health,
            acceptanceRecords = records,
            notice = notice
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppConnectionsUiState(profiles = orderedProfiles)
    )

    fun refreshPermissions() {
        _permissions.value = permissionChecker.checkPermissions(
            FastOrderAccessibilityService::class.java.name
        )
    }

    fun toggleMasterAutoAccept(enabled: Boolean) {
        val current = uiState.value
        if (enabled && !current.permissions.allCorePermissionsGranted) {
            _notice.value = "Cannot enable Master Auto Acceptor: required Android permissions are missing."
            return
        }
        viewModelScope.launch {
            preferencesRepository.saveConfig(
                current.config.copy(masterAutoAcceptEnabled = enabled)
            )
            _notice.value = if (enabled) {
                "Master Auto Acceptor enabled (platforms still require device verification)."
            } else {
                "Master Auto Acceptor disabled."
            }
        }
    }

    fun togglePlatformMonitoring(platform: DriverPlatform, enabled: Boolean) {
        updatePlatformConfig(platform) { it.copy(monitoringEnabled = enabled) }
    }

    fun togglePlatformAutoAccept(platform: DriverPlatform, enabled: Boolean) {
        val profile = orderedProfiles.firstOrNull { it.platform == platform }
        if (enabled && (profile == null || !profile.canAttemptAssistedAccept())) {
            _notice.value = "${platform.displayName} assisted acceptance is disabled until verified on a physical device."
            return
        }
        updatePlatformConfig(platform) { it.copy(autoAcceptEnabled = enabled) }
    }

    fun toggleFastAccept(platform: DriverPlatform, fast: Boolean) {
        updatePlatformConfig(platform) { it.copy(fastAcceptPreferred = fast) }
    }

    fun runSafeSyntheticEvaluation(platform: DriverPlatform) {
        val profile = orderedProfiles.firstOrNull { it.platform == platform } ?: return
        viewModelScope.launch {
            val sample = SyntheticOrderFactory.sampleFor(platform)
            val event = textExtractor.extract(
                platform = sample.platform,
                lines = sample.lines,
                source = sample.source,
                timestampMillis = sample.timestampMillis
            )
            val filterConfigs = filterRepository.observeAllConfigs().first()
            val filterConfig = filterConfigs[platform] ?: PlatformFilterConfig(platform)
            val perms = permissionChecker.checkPermissions(FastOrderAccessibilityService::class.java.name)
            val health = serviceHealthRegistry.healthState.value
            val uid = firebaseAuth.currentUser?.uid
            val profile = uid?.let { profileRepository.getProfile(it).getOrNull() }
            val membershipActive = profile?.isAutomationAllowedAt() == true

            val outcome = coordinator.processOrder(
                event = event,
                profile = profileForPlatform(platform),
                autoAcceptorConfig = uiState.value.config,
                filterConfig = filterConfig,
                guards = AcceptanceGuards(
                    permissionsGranted = perms.allCorePermissionsGranted,
                    servicesHealthy = health.accessibilityConnected && health.notificationListenerConnected,
                    membershipActive = membershipActive
                ),
                actionExecutor = safeExecutor
            )
            _notice.value = "${platform.shortName}: ${outcome.finalState.name} — ${outcome.reason}"
        }
    }

    private fun profileForPlatform(platform: DriverPlatform): PlatformCompatibilityProfile =
        orderedProfiles.first { it.platform == platform }

    private fun updatePlatformConfig(
        platform: DriverPlatform,
        transform: (PlatformConnectionConfig) -> PlatformConnectionConfig
    ) {
        val current = uiState.value.config
        val existing = current.platformConfigs[platform] ?: PlatformConnectionConfig(platform)
        val updatedMap = current.platformConfigs.toMutableMap().apply {
            put(platform, transform(existing))
        }
        viewModelScope.launch {
            preferencesRepository.saveConfig(current.copy(platformConfigs = updatedMap))
        }
    }
}
