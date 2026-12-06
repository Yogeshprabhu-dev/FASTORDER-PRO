package com.fastorderpro.feature.dashboard

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.local.DashboardMetricsTuple
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.ProfileLoadState
import com.fastorderpro.core.permissions.PermissionSnapshot
import com.fastorderpro.core.permissions.ServiceHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakePermissionGateway(
        var snapshot: PermissionSnapshot = PermissionSnapshot(),
        var profileStateFlow: Flow<ProfileLoadState> = flowOf(
            ProfileLoadState.Loaded(
                CaptainProfile(
                    uid = "cap-1",
                    accountStatus = AccountStatus.ACTIVE,
                    membershipStatus = MembershipStatus.ACTIVE,
                    membershipExpiryEpochMillis = System.currentTimeMillis() + 86_400_000L
                )
            )
        )
    ) : PermissionGateway {
        val health = MutableStateFlow(ServiceHealthState())
        override val healthState: StateFlow<ServiceHealthState> = health
        var startedCount = 0
        var stoppedCount = 0

        override fun observeStoredMetrics(): Flow<DashboardMetricsTuple> =
            flowOf(DashboardMetricsTuple(0, 0, 0, 0))

        override fun observeCaptainProfileState(): Flow<ProfileLoadState> = profileStateFlow

        override fun refreshPermissions(): PermissionSnapshot = snapshot
        override fun startMonitorService() {
            startedCount++
        }
        override fun stopMonitorService() {
            stoppedCount++
        }
    }

    @Test
    fun `master switch remains off when permissions are missing`() {
        val gateway = FakePermissionGateway(PermissionSnapshot())
        val viewModel = DashboardViewModel(gateway)

        viewModel.onMasterSwitchToggleRequested(true)

        val state = viewModel.uiState.value
        assertFalse(state.masterSwitchEnabled)
        assertNotNull(state.statusNotice)
        assertEquals(0, gateway.startedCount)
    }

    @Test
    fun `master switch starts monitoring when all permissions are granted and stops on revocation`() {
        val gateway = FakePermissionGateway(
            PermissionSnapshot(
                accessibilityEnabled = true,
                notificationListenerEnabled = true,
                postNotificationsGranted = true
            )
        )
        gateway.health.value = ServiceHealthState(
            accessibilityConnected = true,
            notificationListenerConnected = true
        )
        val viewModel = DashboardViewModel(gateway)

        viewModel.onMasterSwitchToggleRequested(true)
        assertTrue(viewModel.uiState.value.masterSwitchEnabled)
        assertEquals(1, gateway.startedCount)

        // Simulate permission revocation
        gateway.snapshot = PermissionSnapshot(
            accessibilityEnabled = false,
            notificationListenerEnabled = true,
            postNotificationsGranted = true
        )
        viewModel.refreshPermissions()
        assertFalse(viewModel.uiState.value.masterSwitchEnabled)
        assertEquals(1, gateway.stoppedCount)
    }

    @Test
    fun `permission denied during profile retrieval does not crash and blocks automation`() {
        val gateway = FakePermissionGateway(
            profileStateFlow = flowOf(
                ProfileLoadState.PermissionDenied(
                    "Your account could not be loaded. Please try again or contact support."
                )
            )
        )
        val viewModel = DashboardViewModel(gateway)

        val state = viewModel.uiState.value
        assertFalse(state.masterSwitchEnabled)
        assertEquals(MembershipStatus.NONE, state.membershipStatus)
        assertEquals(
            "Your account could not be loaded. Please try again or contact support.",
            state.profileLoadError
        )
    }

    @Test
    fun `unhandled upstream firestore exception is caught safely and retry recovers`() {
        var shouldThrow = true
        val gateway = FakePermissionGateway(
            profileStateFlow = flow {
                if (shouldThrow) {
                    throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
                } else {
                    emit(
                        ProfileLoadState.Loaded(
                            CaptainProfile(
                                uid = "cap-1",
                                accountStatus = AccountStatus.ACTIVE,
                                membershipStatus = MembershipStatus.ACTIVE,
                                membershipExpiryEpochMillis = System.currentTimeMillis() + 86_400_000L
                            )
                        )
                    )
                }
            }
        )
        val viewModel = DashboardViewModel(gateway)

        assertNotNull(viewModel.uiState.value.profileLoadError)
        assertEquals(MembershipStatus.NONE, viewModel.uiState.value.membershipStatus)

        shouldThrow = false
        viewModel.retryProfileLoad()

        assertNull(viewModel.uiState.value.profileLoadError)
        assertEquals(MembershipStatus.ACTIVE, viewModel.uiState.value.membershipStatus)
    }

    @Test
    fun `dashboard initializes with all five supported platforms`() {
        val viewModel = DashboardViewModel(FakePermissionGateway())

        val platformIds = viewModel.uiState.value.platforms.map { it.platform.id }
        assertEquals(
            listOf("rapido", "uber", "ola", "namma_yatri", "porter"),
            platformIds
        )
    }
}
