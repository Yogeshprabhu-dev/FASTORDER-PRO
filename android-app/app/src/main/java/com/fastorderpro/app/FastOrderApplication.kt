package com.fastorderpro.app

import android.app.Application
import com.fastorderpro.engine.detection.OrderDetectionPipeline
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject

@HiltAndroidApp
class FastOrderApplication : Application() {

    @Inject
    lateinit var orderDetectionPipeline: OrderDetectionPipeline

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        orderDetectionPipeline.startObservingServices(applicationScope)
    }
}
