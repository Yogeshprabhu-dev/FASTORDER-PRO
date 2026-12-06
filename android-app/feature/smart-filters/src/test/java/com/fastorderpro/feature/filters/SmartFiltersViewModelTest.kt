package com.fastorderpro.feature.filters

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.decision.OrderFilterEvaluator
import com.fastorderpro.engine.decision.PlatformFilterConfig
import com.fastorderpro.engine.extraction.OrderTextExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmartFiltersViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class InMemoryFilterRepository : FilterPreferencesRepository {
        private val store = MutableStateFlow(
            DriverPlatform.entries.associateWith { PlatformFilterConfig(platform = it) }
        )

        override fun observeAllConfigs(): Flow<Map<DriverPlatform, PlatformFilterConfig>> = store

        override suspend fun savePlatformConfig(config: PlatformFilterConfig) {
            store.value = store.value.toMutableMap().apply { put(config.platform, config) }
        }

        override suspend fun resetPlatformToDefault(platform: DriverPlatform) {
            savePlatformConfig(PlatformFilterConfig(platform = platform))
        }
    }

    @Test
    fun `changing Rapido filter does not affect Uber or other platforms`() = runTest {
        val repo = InMemoryFilterRepository()
        val vm = SmartFiltersViewModel(repo, OrderFilterEvaluator(), OrderTextExtractor())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }

        vm.selectPlatform(DriverPlatform.RAPIDO)
        vm.updateFareFilter { it.copy(enabled = true, minFareInr = 250.0) }

        val configs = vm.uiState.value.allConfigs
        assertTrue(configs[DriverPlatform.RAPIDO]!!.fareFilter.enabled)
        assertEquals(250.0, configs[DriverPlatform.RAPIDO]!!.fareFilter.minFareInr, 0.01)

        assertFalse(configs[DriverPlatform.UBER]!!.fareFilter.enabled)
        assertFalse(configs[DriverPlatform.OLA]!!.fareFilter.enabled)
        assertFalse(configs[DriverPlatform.NAMMA_YATRI]!!.fareFilter.enabled)
        assertFalse(configs[DriverPlatform.PORTER]!!.fareFilter.enabled)
    }

    @Test
    fun `stay in area add, rename, delete, and test match work end to end`() = runTest {
        val repo = InMemoryFilterRepository()
        val vm = SmartFiltersViewModel(repo, OrderFilterEvaluator(), OrderTextExtractor())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }

        vm.updateStayInArea { it.copy(enabled = true) }
        vm.addSavedArea("Central", 12.9716, 77.5946, 3.0)
        val areaId = vm.uiState.value.activeConfig.stayInArea.savedAreas.first().id

        vm.renameSavedArea(areaId, "Downtown")
        assertEquals("Downtown", vm.uiState.value.activeConfig.stayInArea.savedAreas.first().name)

        vm.testMatch(12.9720, 77.5950, 12.9800, 77.6000)
        assertNotNull(vm.uiState.value.lastTestResult)
        assertTrue(vm.uiState.value.lastTestResult!!.eligible)

        vm.deleteSavedArea(areaId)
        assertTrue(vm.uiState.value.activeConfig.stayInArea.savedAreas.isEmpty())
    }
}
