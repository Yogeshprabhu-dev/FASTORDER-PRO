package com.fastorderpro.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.local.OrderHistoryEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistorySectionTab {
    HISTORY,
    EARNINGS
}

enum class DateRangeFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days")
}

data class HistoryAndEarningsUiState(
    val activeTab: HistorySectionTab = HistorySectionTab.HISTORY,
    val searchQuery: String = "",
    val selectedPlatform: DriverPlatform? = null,
    val selectedState: AcceptanceState? = null,
    val dateRange: DateRangeFilter = DateRangeFilter.ALL,
    val pagedOrders: List<OrderHistoryEntity> = emptyList(),
    val hasMorePages: Boolean = false,
    val earningsPeriod: EarningsPeriod = EarningsPeriod.DAILY,
    val earningsSummary: EarningsSummary? = null,
    val syncMessage: String? = null
)

@HiltViewModel
class HistoryAndEarningsViewModel @Inject constructor(
    private val repository: OrderHistoryRepository,
    private val earningsCalculator: EarningsCalculator
) : ViewModel() {

    private val _activeTab = MutableStateFlow(HistorySectionTab.HISTORY)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedPlatform = MutableStateFlow<DriverPlatform?>(null)
    private val _selectedState = MutableStateFlow<AcceptanceState?>(null)
    private val _dateRange = MutableStateFlow(DateRangeFilter.ALL)
    private val _pagedOrders = MutableStateFlow<List<OrderHistoryEntity>>(emptyList())
    private val _hasMore = MutableStateFlow(false)
    private val _earningsPeriod = MutableStateFlow(EarningsPeriod.DAILY)
    private val _syncMessage = MutableStateFlow<String?>(null)

    private var currentOffset = 0
    private val pageSize = 20

    val uiState: StateFlow<HistoryAndEarningsUiState> = combine(
        _activeTab,
        _searchQuery,
        _selectedPlatform,
        _selectedState,
        _dateRange,
        _pagedOrders,
        _hasMore,
        _earningsPeriod,
        repository.observeAllOrdersForCurrentCaptain(),
        repository.observeManualEarningsForCurrentCaptain(),
        _syncMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val orders = values[8] as List<OrderHistoryEntity>
        @Suppress("UNCHECKED_CAST")
        val manuals = values[9] as List<com.fastorderpro.core.database.local.ManualEarningsEntity>
        val period = values[7] as EarningsPeriod

        HistoryAndEarningsUiState(
            activeTab = values[0] as HistorySectionTab,
            searchQuery = values[1] as String,
            selectedPlatform = values[2] as DriverPlatform?,
            selectedState = values[3] as AcceptanceState?,
            dateRange = values[4] as DateRangeFilter,
            pagedOrders = values[5] as List<OrderHistoryEntity>,
            hasMorePages = values[6] as Boolean,
            earningsPeriod = period,
            earningsSummary = earningsCalculator.calculate(orders, manuals, period),
            syncMessage = values[10] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryAndEarningsUiState()
    )

    init {
        reloadFirstPage()
    }

    fun selectTab(tab: HistorySectionTab) {
        _activeTab.value = tab
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        reloadFirstPage()
    }

    fun selectPlatform(platform: DriverPlatform?) {
        _selectedPlatform.value = platform
        reloadFirstPage()
    }

    fun selectAcceptanceState(state: AcceptanceState?) {
        _selectedState.value = state
        reloadFirstPage()
    }

    fun selectDateRange(range: DateRangeFilter) {
        _dateRange.value = range
        reloadFirstPage()
    }

    fun selectEarningsPeriod(period: EarningsPeriod) {
        _earningsPeriod.value = period
    }

    fun addManualEarning(platform: DriverPlatform, amountInr: Double, note: String) {
        viewModelScope.launch {
            repository.addManualEarning(platform, amountInr, note)
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            val result = repository.syncPendingToFirestore()
            _syncMessage.value = result.fold(
                onSuccess = { count -> "Synced $count order record(s) to Firestore." },
                onFailure = { "Offline or sync error: local Room history preserved safely." }
            )
        }
    }

    fun loadMore() {
        viewModelScope.launch {
            val next = repository.queryPaged(buildQuery(offset = currentOffset))
            _pagedOrders.value = _pagedOrders.value + next
            currentOffset += next.size
            _hasMore.value = next.size >= pageSize
        }
    }

    fun reloadFirstPage() {
        currentOffset = 0
        viewModelScope.launch {
            val firstPage = repository.queryPaged(buildQuery(offset = 0))
            _pagedOrders.value = firstPage
            currentOffset = firstPage.size
            _hasMore.value = firstPage.size >= pageSize
        }
    }

    private fun buildQuery(offset: Int): OrderHistoryQuery {
        val now = System.currentTimeMillis()
        val fromMillis = when (_dateRange.value) {
            DateRangeFilter.ALL -> null
            DateRangeFilter.TODAY -> earningsCalculator.periodStartMillis(EarningsPeriod.DAILY, now)
            DateRangeFilter.LAST_7_DAYS -> earningsCalculator.periodStartMillis(EarningsPeriod.WEEKLY, now)
            DateRangeFilter.LAST_30_DAYS -> earningsCalculator.periodStartMillis(EarningsPeriod.MONTHLY, now)
        }
        return OrderHistoryQuery(
            platform = _selectedPlatform.value,
            acceptanceState = _selectedState.value,
            fromMillis = fromMillis,
            toMillis = if (fromMillis != null) now else null,
            searchQuery = _searchQuery.value,
            pageSize = pageSize,
            offset = offset
        )
    }
}
