package com.assetpulse.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.assetpulse.app.data.local.HoldingDao
import com.assetpulse.app.data.local.HoldingEntity
import com.assetpulse.app.data.model.AssetType
import com.assetpulse.app.data.model.DisplayCurrency
import com.assetpulse.app.data.model.MarketSnapshot
import com.assetpulse.app.data.model.PortfolioSummary
import com.assetpulse.app.data.repository.PriceRepository
import com.assetpulse.app.domain.CalculationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val summary: PortfolioSummary = PortfolioSummary(),
    val displayCurrency: DisplayCurrency = DisplayCurrency.TOMAN,
    val isPrivacyHidden: Boolean = false,
    val isRefreshing: Boolean = false,
    val isOfflineFallback: Boolean = false,
    val lastSyncMs: Long = 0L,
    val showAddEditSheet: Boolean = false,
    val editingHolding: HoldingEntity? = null
)

class AssetPulseViewModel(
    private val holdingDao: HoldingDao,
    private val priceRepository: PriceRepository
) : ViewModel() {

    private val marketSnapshot = MutableStateFlow(MarketSnapshot())
    private val displayCurrency = MutableStateFlow(DisplayCurrency.TOMAN)
    private val isPrivacyHidden = MutableStateFlow(false)
    private val isRefreshing = MutableStateFlow(false)
    private val showAddEditSheet = MutableStateFlow(false)
    private val editingHolding = MutableStateFlow<HoldingEntity?>(null)

    private var lastAutoFetchMs: Long = 0L

    val uiState: StateFlow<DashboardUiState> = combine(
        holdingDao.observeAllHoldings(),
        marketSnapshot,
        displayCurrency,
        isPrivacyHidden,
        isRefreshing,
        showAddEditSheet,
        editingHolding
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val holdings = values[0] as List<HoldingEntity>
        val snapshot = values[1] as MarketSnapshot
        val currency = values[2] as DisplayCurrency
        val hidden = values[3] as Boolean
        val refreshing = values[4] as Boolean
        val sheetVisible = values[5] as Boolean
        val editing = values[6] as HoldingEntity?

        val summary = CalculationEngine.evaluatePortfolio(holdings, snapshot)
        DashboardUiState(
            summary = summary,
            displayCurrency = currency,
            isPrivacyHidden = hidden,
            isRefreshing = refreshing,
            isOfflineFallback = snapshot.isOfflineFallback,
            lastSyncMs = snapshot.lastSyncMs,
            showAddEditSheet = sheetVisible,
            editingHolding = editing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(isRefreshing = true)
    )

    init {
        // Immediately hydrate from local Room cache so UI is never blank while fetching
        viewModelScope.launch {
            val cached = priceRepository.loadCachedSnapshot()
            if (cached.quotes.isNotEmpty() && marketSnapshot.value.quotes.isEmpty()) {
                marketSnapshot.value = cached
            }
        }
    }

    /**
     * Triggered automatically on app launch / ON_RESUME.
     * Debounced lightly (15s) to prevent duplicate network calls on rapid config changes.
     */
    fun onAppResumed() {
        val now = System.currentTimeMillis()
        if (now - lastAutoFetchMs > 15_000L || marketSnapshot.value.quotes.isEmpty()) {
            refreshMarketPrices()
        }
    }

    fun refreshMarketPrices() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            lastAutoFetchMs = System.currentTimeMillis()
            try {
                val fresh = priceRepository.refreshAllPrices()
                if (fresh.quotes.isNotEmpty()) {
                    marketSnapshot.value = fresh
                }
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun cycleDisplayCurrency() {
        displayCurrency.value = displayCurrency.value.next()
    }

    fun togglePrivacy() {
        isPrivacyHidden.value = !isPrivacyHidden.value
    }

    fun openAddSheet() {
        editingHolding.value = null
        showAddEditSheet.value = true
    }

    fun openEditSheet(holding: HoldingEntity) {
        editingHolding.value = holding
        showAddEditSheet.value = true
    }

    fun closeSheet() {
        showAddEditSheet.value = false
        editingHolding.value = null
    }

    fun saveHolding(assetType: AssetType, quantity: Double, note: String) {
        if (quantity <= 0.0) return
        viewModelScope.launch {
            val existing = editingHolding.value
            val entity = HoldingEntity(
                id = existing?.id ?: 0L,
                assetType = assetType.name,
                quantity = quantity,
                note = note.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
            holdingDao.upsertHolding(entity)
            closeSheet()
        }
    }

    fun deleteHolding(holding: HoldingEntity) {
        viewModelScope.launch {
            holdingDao.deleteHolding(holding)
            closeSheet()
        }
    }

    class Factory(
        private val holdingDao: HoldingDao,
        private val priceRepository: PriceRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AssetPulseViewModel(holdingDao, priceRepository) as T
        }
    }
}
