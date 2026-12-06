package com.fastorderpro.feature.dashboard

import android.content.Context
import com.fastorderpro.core.accessibility.FastOrderAccessibilityService
import com.fastorderpro.core.database.local.DashboardMetricsTuple
import com.fastorderpro.core.database.local.OrderHistoryDao
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.database.repository.ProfileLoadState
import com.fastorderpro.core.notifications.FastOrderMonitorService
import com.fastorderpro.core.permissions.AndroidPermissionChecker
import com.fastorderpro.core.permissions.PermissionSnapshot
import com.fastorderpro.core.permissions.ServiceHealthRegistry
import com.fastorderpro.core.permissions.ServiceHealthState
import com.fastorderpro.engine.detection.OrderDetectionPipeline
import com.google.firebase.auth.FirebaseAuth
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

interface PermissionGateway {
    val healthState: StateFlow<ServiceHealthState>
    fun observeStoredMetrics(): Flow<DashboardMetricsTuple>
    fun observeCaptainProfileState(): Flow<ProfileLoadState>
    fun refreshPermissions(): PermissionSnapshot
    fun startMonitorService()
    fun stopMonitorService()
}

@Singleton
class AndroidPermissionGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val checker: AndroidPermissionChecker,
    private val serviceHealthRegistry: ServiceHealthRegistry,
    private val orderHistoryDao: OrderHistoryDao,
    private val profileRepository: CaptainProfileRepository,
    private val firebaseAuth: FirebaseAuth,
    private val detectionPipeline: OrderDetectionPipeline
) : PermissionGateway {

    override val healthState: StateFlow<ServiceHealthState> = serviceHealthRegistry.healthState

    override fun observeStoredMetrics(): Flow<DashboardMetricsTuple> {
        val uid = firebaseAuth.currentUser?.uid ?: return flowOf(DashboardMetricsTuple(0, 0, 0, 0))
        return orderHistoryDao.observeDashboardMetrics(uid)
    }

    override fun observeCaptainProfileState(): Flow<ProfileLoadState> {
        val uid = firebaseAuth.currentUser?.uid ?: return flowOf(ProfileLoadState.Loaded(null))
        return profileRepository.observeProfileState(uid)
    }

    override fun refreshPermissions(): PermissionSnapshot =
        checker.checkPermissions(FastOrderAccessibilityService::class.java.name)

    override fun startMonitorService() {
        detectionPipeline.setProcessingEnabled(true)
        FastOrderMonitorService.start(context)
    }

    override fun stopMonitorService() {
        detectionPipeline.setProcessingEnabled(false)
        FastOrderMonitorService.stop(context)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DashboardModule {
    @Binds
    @Singleton
    abstract fun bindPermissionGateway(impl: AndroidPermissionGateway): PermissionGateway
}
