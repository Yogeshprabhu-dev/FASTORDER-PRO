package com.fastorderpro.feature.filters

import android.location.Geocoder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.designsystem.component.BadgeTone
import com.fastorderpro.core.designsystem.component.FastOrderCard
import com.fastorderpro.core.designsystem.component.FastOrderScreenHeader
import com.fastorderpro.core.designsystem.component.StatusBadge
import com.fastorderpro.core.designsystem.theme.FastOrderColors
import com.fastorderpro.engine.decision.DistanceUnit
import com.fastorderpro.engine.decision.FilterCombinationLogic
import com.fastorderpro.engine.decision.GeoPoint
import com.fastorderpro.engine.decision.MissingDataPolicy
import com.fastorderpro.engine.decision.SavedArea
import com.fastorderpro.engine.decision.StayInAreaMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SmartFiltersRoute(
    viewModel: SmartFiltersViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SmartFiltersScreen(
        state = state,
        onSelectPlatform = viewModel::selectPlatform,
        onUpdateLogic = viewModel::updateCombinationLogic,
        onToggleFare = { enabled -> viewModel.updateFareFilter { it.copy(enabled = enabled) } },
        onSaveFare = { minF, maxF, minPerKm, missing ->
            viewModel.updateFareFilter {
                it.copy(
                    minFareInr = minF,
                    maxFareInr = maxF,
                    minFarePerKm = minPerKm,
                    missingFarePolicy = missing
                )
            }
        },
        onToggleDistance = { enabled -> viewModel.updateDistanceFilter { it.copy(enabled = enabled) } },
        onSaveDistance = { maxP, maxT, unit, missing ->
            viewModel.updateDistanceFilter {
                it.copy(
                    maxPickupDistance = maxP,
                    maxTripDistance = maxT,
                    unit = unit,
                    missingDistancePolicy = missing
                )
            }
        },
        onToggleGoHome = { enabled -> viewModel.updateGoHome { it.copy(enabled = enabled) } },
        onSaveGoHome = { lat, lon, label, radius, missing ->
            viewModel.updateGoHome {
                it.copy(
                    homeLocation = if (lat != null && lon != null) GeoPoint(lat, lon, label) else null,
                    corridorRadiusKm = radius,
                    missingLocationPolicy = missing
                )
            }
        },
        onToggleAvoidRouting = { enabled -> viewModel.updateAvoidRouting { it.copy(enabled = enabled) } },
        onAddAvoidedLocation = { loc ->
            val clean = loc.trim()
            if (clean.isNotEmpty()) {
                viewModel.updateAvoidRouting {
                    it.copy(avoidedLocations = (it.avoidedLocations + clean).distinct())
                }
            }
        },
        onRemoveAvoidedLocation = { loc ->
            viewModel.updateAvoidRouting {
                it.copy(avoidedLocations = it.avoidedLocations.filterNot { item -> item == loc })
            }
        },
        onToggleStayInArea = { enabled -> viewModel.updateStayInArea { it.copy(enabled = enabled) } },
        onUpdateStayInAreaMode = { mode -> viewModel.updateStayInArea { it.copy(mode = mode) } },
        onUpdateStayTolerance = { tol, acc, missing ->
            viewModel.updateStayInArea {
                it.copy(
                    boundaryToleranceKm = tol,
                    maxLocationAccuracyMeters = acc,
                    missingCoordinatePolicy = missing
                )
            }
        },
        onAddArea = viewModel::addSavedArea,
        onRenameArea = viewModel::renameSavedArea,
        onDeleteArea = viewModel::deleteSavedArea,
        onTestMatch = viewModel::testMatch,
        onResetPlatform = viewModel::resetCurrentPlatform
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartFiltersScreen(
    state: SmartFiltersUiState,
    onSelectPlatform: (DriverPlatform) -> Unit,
    onUpdateLogic: (FilterCombinationLogic) -> Unit,
    onToggleFare: (Boolean) -> Unit,
    onSaveFare: (Double, Double?, Double?, MissingDataPolicy) -> Unit,
    onToggleDistance: (Boolean) -> Unit,
    onSaveDistance: (Double, Double?, DistanceUnit, MissingDataPolicy) -> Unit,
    onToggleGoHome: (Boolean) -> Unit,
    onSaveGoHome: (Double?, Double?, String, Double, MissingDataPolicy) -> Unit,
    onToggleAvoidRouting: (Boolean) -> Unit,
    onAddAvoidedLocation: (String) -> Unit,
    onRemoveAvoidedLocation: (String) -> Unit,
    onToggleStayInArea: (Boolean) -> Unit,
    onUpdateStayInAreaMode: (StayInAreaMode) -> Unit,
    onUpdateStayTolerance: (Double, Float, MissingDataPolicy) -> Unit,
    onAddArea: (String, Double, Double, Double) -> Unit,
    onRenameArea: (String, String) -> Unit,
    onDeleteArea: (String) -> Unit,
    onTestMatch: (Double?, Double?, Double?, Double?) -> Unit,
    onResetPlatform: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = state.activeConfig
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FastOrderScreenHeader(
                title = "Smart Filters",
                subtitle = "Per-platform thresholds & corridor matching",
                trailingAction = {
                    TextButton(onClick = onResetPlatform) {
                        Text("Reset ${state.selectedPlatform.shortName}", color = FastOrderColors.Warning)
                    }
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DriverPlatform.entries.forEach { platform ->
                    val selected = platform == state.selectedPlatform
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPlatform(platform) },
                        label = { Text(platform.shortName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FastOrderColors.PrimaryTeal.copy(alpha = 0.20f),
                            selectedLabelColor = FastOrderColors.PrimaryTeal
                        )
                    )
                }
            }
        }

        if (state.statusMessage != null) {
            item {
                FastOrderCard {
                    Text(state.statusMessage, color = FastOrderColors.PrimaryTeal, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Extended Filters (AND / OR)
        item {
            FastOrderCard {
                Text("Extended Filter Logic", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterCombinationLogic.entries.forEach { logic ->
                        FilterChip(
                            selected = config.combinationLogic == logic,
                            onClick = { onUpdateLogic(logic) },
                            label = { Text("${logic.name} (Combine Enabled Filters)") }
                        )
                    }
                }
            }
        }

        // 1. Fare Speed
        item {
            var minFareText by remember(config.platform, config.fareFilter.minFareInr) {
                mutableStateOf(config.fareFilter.minFareInr.toString())
            }
            var maxFareText by remember(config.platform, config.fareFilter.maxFareInr) {
                mutableStateOf(config.fareFilter.maxFareInr?.toString().orEmpty())
            }
            var minPerKmText by remember(config.platform, config.fareFilter.minFarePerKm) {
                mutableStateOf(config.fareFilter.minFarePerKm?.toString().orEmpty())
            }
            var missingFare by remember(config.platform, config.fareFilter.missingFarePolicy) {
                mutableStateOf(config.fareFilter.missingFarePolicy)
            }

            FastOrderCard {
                FilterHeader("Fare Speed", config.fareFilter.enabled, onToggleFare)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minFareText,
                        onValueChange = { minFareText = it },
                        label = { Text("Min ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxFareText,
                        onValueChange = { maxFareText = it },
                        label = { Text("Max ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minPerKmText,
                        onValueChange = { minPerKmText = it },
                        label = { Text("Min ₹/km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                MissingPolicyRow("Missing Fare:", missingFare) { missingFare = it }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onSaveFare(
                            minFareText.toDoubleOrNull() ?: 50.0,
                            maxFareText.toDoubleOrNull(),
                            minPerKmText.toDoubleOrNull(),
                            missingFare
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Fare Filter", color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        // 2. Distance Filter
        item {
            var maxPickupText by remember(config.platform, config.distanceFilter.maxPickupDistance) {
                mutableStateOf(config.distanceFilter.maxPickupDistance.toString())
            }
            var maxTripText by remember(config.platform, config.distanceFilter.maxTripDistance) {
                mutableStateOf(config.distanceFilter.maxTripDistance?.toString().orEmpty())
            }
            var unit by remember(config.platform, config.distanceFilter.unit) {
                mutableStateOf(config.distanceFilter.unit)
            }
            var missingDist by remember(config.platform, config.distanceFilter.missingDistancePolicy) {
                mutableStateOf(config.distanceFilter.missingDistancePolicy)
            }

            FastOrderCard {
                FilterHeader("Distance Filter", config.distanceFilter.enabled, onToggleDistance)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxPickupText,
                        onValueChange = { maxPickupText = it },
                        label = { Text("Max Pickup (${unit.name})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxTripText,
                        onValueChange = { maxTripText = it },
                        label = { Text("Max Trip (${unit.name})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DistanceUnit.entries.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.name) }
                        )
                    }
                }
                MissingPolicyRow("Missing Distance:", missingDist) { missingDist = it }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onSaveDistance(
                            maxPickupText.toDoubleOrNull() ?: 3.0,
                            maxTripText.toDoubleOrNull(),
                            unit,
                            missingDist
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Distance Filter", color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        // 3. Go Home
        item {
            var homeLabel by remember(config.platform, config.goHome.homeLocation) {
                mutableStateOf(config.goHome.homeLocation?.label ?: "Home")
            }
            var homeLat by remember(config.platform, config.goHome.homeLocation) {
                mutableStateOf(config.goHome.homeLocation?.latitude?.toString() ?: "12.9716")
            }
            var homeLon by remember(config.platform, config.goHome.homeLocation) {
                mutableStateOf(config.goHome.homeLocation?.longitude?.toString() ?: "77.5946")
            }
            var corridorText by remember(config.platform, config.goHome.corridorRadiusKm) {
                mutableStateOf(config.goHome.corridorRadiusKm.toString())
            }
            var missingHome by remember(config.platform, config.goHome.missingLocationPolicy) {
                mutableStateOf(config.goHome.missingLocationPolicy)
            }

            FastOrderCard {
                FilterHeader("Go Home", config.goHome.enabled, onToggleGoHome)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = homeLabel,
                    onValueChange = { homeLabel = it },
                    label = { Text("Home Label") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = homeLat,
                        onValueChange = { homeLat = it },
                        label = { Text("Lat") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = homeLon,
                        onValueChange = { homeLon = it },
                        label = { Text("Lng") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = corridorText,
                        onValueChange = { corridorText = it },
                        label = { Text("Radius km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                MissingPolicyRow("Missing Dest Coords:", missingHome) { missingHome = it }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onSaveGoHome(
                            homeLat.toDoubleOrNull(),
                            homeLon.toDoubleOrNull(),
                            homeLabel,
                            corridorText.toDoubleOrNull() ?: 5.0,
                            missingHome
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Home Location", color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        // 4. Avoid Routing
        item {
            var newAvoidLoc by remember { mutableStateOf("") }
            FastOrderCard {
                FilterHeader("Avoid Routing", config.avoidRouting.enabled, onToggleAvoidRouting)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newAvoidLoc,
                        onValueChange = { newAvoidLoc = it },
                        label = { Text("Blacklist Location") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        onAddAvoidedLocation(newAvoidLoc)
                        newAvoidLoc = ""
                    }) {
                        Text("Add", color = FastOrderColors.PrimaryTeal)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    config.avoidRouting.avoidedLocations.forEach { loc ->
                        FilterChip(
                            selected = true,
                            onClick = { onRemoveAvoidedLocation(loc) },
                            label = { Text("$loc ×") }
                        )
                    }
                }
            }
        }

        // 5. Stay in Area
        item {
            var searchQuery by remember { mutableStateOf("") }
            var areaName by remember { mutableStateOf("Central Zone") }
            var centerLat by remember { mutableStateOf("12.9716") }
            var centerLon by remember { mutableStateOf("77.5946") }
            var radiusKm by remember { mutableStateOf("4.0") }
            var geocodeNote by remember { mutableStateOf<String?>(null) }

            var testPickupLat by remember { mutableStateOf("12.9720") }
            var testPickupLon by remember { mutableStateOf("77.5950") }
            var testDestLat by remember { mutableStateOf("12.9800") }
            var testDestLon by remember { mutableStateOf("77.6000") }

            FastOrderCard {
                FilterHeader("Stay in Area (Geofence)", config.stayInArea.enabled, onToggleStayInArea)
                Spacer(modifier = Modifier.height(8.dp))

                // Interactive Geofence Preview Canvas
                StayInAreaCanvas(
                    areas = config.stayInArea.savedAreas,
                    previewLat = centerLat.toDoubleOrNull(),
                    previewLon = centerLon.toDoubleOrNull(),
                    previewRadiusKm = radiusKm.toDoubleOrNull() ?: 4.0
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search Area / City") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    @Suppress("DEPRECATION")
                                    Geocoder(context, Locale.getDefault())
                                        .getFromLocationName(searchQuery, 1)
                                        ?.firstOrNull()
                                }.getOrNull()
                            }
                            if (result != null) {
                                centerLat = "%.4f".format(Locale.US, result.latitude)
                                centerLon = "%.4f".format(Locale.US, result.longitude)
                                areaName = searchQuery.ifBlank { "Selected Zone" }
                                geocodeNote = "Found: ${result.featureName ?: searchQuery}"
                            } else {
                                geocodeNote = "Geocoder unavailable or no match; enter coordinates directly."
                            }
                        }
                    }) {
                        Text("Find", color = FastOrderColors.PrimaryTeal)
                    }
                }
                if (geocodeNote != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(geocodeNote!!, style = MaterialTheme.typography.labelMedium, color = FastOrderColors.Warning)
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = areaName,
                    onValueChange = { areaName = it },
                    label = { Text("Area Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = centerLat,
                        onValueChange = { centerLat = it },
                        label = { Text("Centre Lat") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = centerLon,
                        onValueChange = { centerLon = it },
                        label = { Text("Centre Lng") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = radiusKm,
                        onValueChange = { radiusKm = it },
                        label = { Text("Radius km") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        val lat = centerLat.toDoubleOrNull() ?: 12.9716
                        val lon = centerLon.toDoubleOrNull() ?: 77.5946
                        val rad = radiusKm.toDoubleOrNull() ?: 4.0
                        onAddArea(areaName, lat, lon, rad)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FastOrderColors.PrimaryTeal,
                        contentColor = FastOrderColors.OnPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Area")
                }

                if (config.stayInArea.savedAreas.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Saved Areas (${config.stayInArea.savedAreas.size})", style = MaterialTheme.typography.labelMedium)
                    config.stayInArea.savedAreas.forEach { area ->
                        var renameValue by remember(area.id, area.name) { mutableStateOf(area.name) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${area.name} (${area.radiusKm} km)", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${"%.4f".format(area.centerLatitude)}, ${"%.4f".format(area.centerLongitude)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Row {
                                TextButton(onClick = { onRenameArea(area.id, "${renameValue} *") }) {
                                    Text("Rename", color = FastOrderColors.PrimaryTeal)
                                }
                                TextButton(onClick = { onDeleteArea(area.id) }) {
                                    Text("Delete", color = FastOrderColors.Error)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Matching Mode", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StayInAreaMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.stayInArea.mode == mode,
                            onClick = { onUpdateStayInAreaMode(mode) },
                            label = { Text(mode.name.replace('_', ' ')) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                MissingPolicyRow("Missing Coords:", config.stayInArea.missingCoordinatePolicy) { policy ->
                    onUpdateStayTolerance(
                        config.stayInArea.boundaryToleranceKm,
                        config.stayInArea.maxLocationAccuracyMeters,
                        policy
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Test-Match Coordinates", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = testPickupLat,
                        onValueChange = { testPickupLat = it },
                        label = { Text("Pickup Lat") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = testPickupLon,
                        onValueChange = { testPickupLon = it },
                        label = { Text("Pickup Lng") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = testDestLat,
                        onValueChange = { testDestLat = it },
                        label = { Text("Drop Lat") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = testDestLon,
                        onValueChange = { testDestLon = it },
                        label = { Text("Drop Lng") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        onTestMatch(
                            testPickupLat.toDoubleOrNull(),
                            testPickupLon.toDoubleOrNull(),
                            testDestLat.toDoubleOrNull(),
                            testDestLon.toDoubleOrNull()
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Run Test Match", color = FastOrderColors.PrimaryTeal)
                }
            }
        }

        // Evaluation result card
        state.lastTestResult?.let { result ->
            item {
                FastOrderCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Test Evaluation Result", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            text = if (result.eligible) "ELIGIBLE" else "REJECTED",
                            tone = if (result.eligible) BadgeTone.SUCCESS else BadgeTone.ERROR
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(result.summaryReason, style = MaterialTheme.typography.bodyMedium)
                    result.checks.forEach { check ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• ${check.filterName}: ${if (check.passed) "PASS" else "FAIL"} — ${check.reason}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (check.passed) FastOrderColors.Success else FastOrderColors.Error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StayInAreaCanvas(
    areas: List<SavedArea>,
    previewLat: Double?,
    previewLon: Double?,
    previewRadiusKm: Double
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(FastOrderColors.Background)
    ) {
        val primaryTeal = FastOrderColors.PrimaryTeal
        val successColor = FastOrderColors.Success
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = (size.minDimension / 2f) * 0.85f
            val scaleBaseKm = (areas.maxOfOrNull { it.radiusKm } ?: previewRadiusKm).coerceAtLeast(1.0)

            // Preview circle
            if (previewLat != null && previewLon != null) {
                val r = ((previewRadiusKm / scaleBaseKm) * maxR).toFloat().coerceIn(12f, maxR)
                drawCircle(
                    color = primaryTeal.copy(alpha = 0.14f),
                    radius = r,
                    center = center
                )
                drawCircle(
                    color = primaryTeal,
                    radius = r,
                    center = center,
                    style = Stroke(width = 2f)
                )
            }

            areas.forEachIndexed { idx, area ->
                val r = ((area.radiusKm / scaleBaseKm) * maxR).toFloat().coerceIn(10f, maxR)
                val offset = Offset(
                    x = center.x + ((idx - (areas.size - 1) / 2f) * 18f),
                    y = center.y
                )
                drawCircle(
                    color = successColor.copy(alpha = 0.20f),
                    radius = r,
                    center = offset
                )
            }
        }
    }
}

@Composable
private fun FilterHeader(
    title: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = FastOrderColors.OnPrimary,
                checkedTrackColor = FastOrderColors.PrimaryTeal
            )
        )
    }
}

@Composable
private fun MissingPolicyRow(
    label: String,
    selected: MissingDataPolicy,
    onSelect: (MissingDataPolicy) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MissingDataPolicy.entries.forEach { policy ->
                FilterChip(
                    selected = selected == policy,
                    onClick = { onSelect(policy) },
                    label = { Text(policy.name) }
                )
            }
        }
    }
}
