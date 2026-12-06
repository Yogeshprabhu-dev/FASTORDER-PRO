package com.fastorderpro.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.detection.DetectionDiagnosticsState
import com.fastorderpro.engine.detection.OrderDetectionPipeline
import com.fastorderpro.engine.detection.SyntheticOrderFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DetectionDiagnosticsViewModel @Inject constructor(
    private val pipeline: OrderDetectionPipeline
) : ViewModel() {

    val diagnosticsState: StateFlow<DetectionDiagnosticsState> = pipeline.diagnostics

    fun injectSyntheticOrder(platform: DriverPlatform) {
        viewModelScope.launch {
            pipeline.process(SyntheticOrderFactory.sampleFor(platform))
        }
    }

    fun injectMissingFieldsSample() {
        viewModelScope.launch {
            pipeline.process(SyntheticOrderFactory.missingFieldsSample())
        }
    }

    fun clearDiagnostics() {
        pipeline.clearDiagnostics()
    }
}
