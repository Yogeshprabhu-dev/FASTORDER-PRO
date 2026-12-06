package com.fastorderpro.feature.filters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.decision.AvoidRoutingConfig
import com.fastorderpro.engine.decision.DistanceFilterConfig
import com.fastorderpro.engine.decision.FareFilterConfig
import com.fastorderpro.engine.decision.FilterCombinationLogic
import com.fastorderpro.engine.decision.FilterEvaluationResult
import com.fastorderpro.engine.decision.GeoPoint
import com.fastorderpro.engine.decision.GoHomeConfig
import com.fastorderpro.engine.decision.OrderCoordinates
import com.fastorderpro.engine.decision.OrderFilterEvaluator
import com.fastorderpro.engine.decision.PlatformFilterConfig
import com.fastorderpro.engine.decision.SavedArea
import com.fastorderpro.engine.decision.StayInAreaConfig
import com.fastorderpro.engine.detection.SyntheticOrderFactory
import com.fastorderpro.engine.extraction.OrderTextExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class SmartFiltersUiState(
    val selectedPlatform: DriverPlatform = DriverPlatform.RAPIDO,
    val allConfigs: Map<DriverPlatform, PlatformFilterConfig> = DriverPlatform.entries.associateWith {
        PlatformFilterConfig(platform = it)
    },
    val lastTestResult: FilterEvaluationResult? = null,
    val statusMessage: String? = null
) {
    val activeConfig: PlatformFilterConfig
        get() = allConfigs[selectedPlatform] ?: PlatformFilterConfig(platform = selectedPlatform)
}

@HiltViewModel
class SmartFiltersViewModel @Inject constructor(
    private val repository: FilterPreferencesRepository,
    private val evaluator: OrderFilterEvaluator,
    private val textExtractor: OrderTextExtractor
) : ViewModel() {

    private val _selectedPlatform = MutableStateFlow(DriverPlatform.RAPIDO)
    private val _lastTestResult = MutableStateFlow<FilterEvaluationResult?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SmartFiltersUiState> = combine(
        _selectedPlatform,
        repository.observeAllConfigs(),
        _lastTestResult,
        _statusMessage
    ) { platform, configs, testResult, message ->
        SmartFiltersUiState(
            selectedPlatform = platform,
            allConfigs = configs,
            lastTestResult = testResult,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SmartFiltersUiState()
    )

    fun selectPlatform(platform: DriverPlatform) {
        _selectedPlatform.value = platform
        _lastTestResult.value = null
        _statusMessage.value = null
    }

    fun updateCombinationLogic(logic: FilterCombinationLogic) {
        updateActiveConfig { it.copy(combinationLogic = logic) }
    }

    fun updateFareFilter(transform: (FareFilterConfig) -> FareFilterConfig) {
        updateActiveConfig { it.copy(fareFilter = transform(it.fareFilter)) }
    }

    fun updateDistanceFilter(transform: (DistanceFilterConfig) -> DistanceFilterConfig) {
        updateActiveConfig { it.copy(distanceFilter = transform(it.distanceFilter)) }
    }

    fun updateGoHome(transform: (GoHomeConfig) -> GoHomeConfig) {
        updateActiveConfig { it.copy(goHome = transform(it.goHome)) }
    }

    fun updateAvoidRouting(transform: (AvoidRoutingConfig) -> AvoidRoutingConfig) {
        updateActiveConfig { it.copy(avoidRouting = transform(it.avoidRouting)) }
    }

    fun updateStayInArea(transform: (StayInAreaConfig) -> StayInAreaConfig) {
        updateActiveConfig { it.copy(stayInArea = transform(it.stayInArea)) }
    }

    fun addSavedArea(name: String, lat: Double, lon: Double, radiusKm: Double) {
        val cleanName = name.trim().ifEmpty { "Zone ${uiState.value.activeConfig.stayInArea.savedAreas.size + 1}" }
        val area = SavedArea(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            centerLatitude = lat,
            centerLongitude = lon,
            radiusKm = radiusKm.coerceIn(0.2, 100.0)
        )
        updateStayInArea { it.copy(savedAreas = it.savedAreas + area) }
        _statusMessage.value = "Saved area '$cleanName' added for ${uiState.value.selectedPlatform.shortName}."
    }

    fun renameSavedArea(areaId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        updateStayInArea { stay ->
            stay.copy(savedAreas = stay.savedAreas.map { if (it.id == areaId) it.copy(name = clean) else it })
        }
    }

    fun deleteSavedArea(areaId: String) {
        updateStayInArea { stay ->
            stay.copy(savedAreas = stay.savedAreas.filterNot { it.id == areaId })
        }
    }

    fun testMatch(
        pickupLat: Double?,
        pickupLon: Double?,
        destLat: Double?,
        destLon: Double?
    ) {
        val config = uiState.value.activeConfig
        val sample = SyntheticOrderFactory.sampleFor(config.platform)
        val event = textExtractor.extract(
            platform = sample.platform,
            lines = sample.lines,
            source = sample.source,
            timestampMillis = sample.timestampMillis
        )
        val coords = OrderCoordinates(
            pickup = if (pickupLat != null && pickupLon != null) {
                GeoPoint(pickupLat, pickupLon, "Test Pickup", accuracyMeters = 15f)
            } else {
                null
            },
            destination = if (destLat != null && destLon != null) {
                GeoPoint(destLat, destLon, "Test Drop", accuracyMeters = 15f)
            } else {
                null
            }
        )
        _lastTestResult.value = evaluator.evaluate(event, config, coords)
    }

    fun resetCurrentPlatform() {
        val platform = uiState.value.selectedPlatform
        viewModelScope.launch {
            repository.resetPlatformToDefault(platform)
            _lastTestResult.value = null
            _statusMessage.value = "${platform.displayName} filters reset to defaults."
        }
    }

    private fun updateActiveConfig(transform: (PlatformFilterConfig) -> PlatformFilterConfig) {
        val updated = transform(uiState.value.activeConfig)
        viewModelScope.launch {
            repository.savePlatformConfig(updated)
        }
    }
}
