package com.assetpulse.app.data.model

import com.assetpulse.app.data.local.HoldingEntity

const val APP_VERSION = "v1.0.0"

enum class AssetCategory {
    CURRENCY,
    PRECIOUS_METAL,
    INDUSTRIAL_METAL
}

enum class AssetType(
    val displayName: String,
    val shortCode: String,
    val unitLabel: String,
    val unitDescription: String,
    val category: AssetCategory,
    val decimals: Int
) {
    USD("US Dollar", "USD", "USD", "US Dollars", AssetCategory.CURRENCY, 2),
    EUR("Euro", "EUR", "EUR", "Euros", AssetCategory.CURRENCY, 2),
    GOLD_18K("18k Gold", "Au18", "g", "grams of 18k Gold", AssetCategory.PRECIOUS_METAL, 2),
    GOLD_24K("24k Gold", "Au24", "g", "grams of 24k Gold", AssetCategory.PRECIOUS_METAL, 2),
    SILVER_999("Pure Silver 999", "Ag999", "g", "grams of 999 Silver", AssetCategory.PRECIOUS_METAL, 2),
    SILVER_925("Sterling Silver 925", "Ag925", "g", "grams of 925 Silver", AssetCategory.PRECIOUS_METAL, 2),
    COPPER("Copper", "Cu", "kg", "kg of Copper", AssetCategory.INDUSTRIAL_METAL, 2),
    IRON("Iron Ore", "Fe", "kg", "kg of Iron", AssetCategory.INDUSTRIAL_METAL, 2);

    companion object {
        fun fromName(name: String): AssetType =
            entries.firstOrNull { it.name == name } ?: USD
    }
}

enum class DisplayCurrency(val code: String, val label: String) {
    TOMAN("TMN", "Tomans"),
    USD("USD", "USD"),
    RIAL("IRR", "Rials");

    fun next(): DisplayCurrency = when (this) {
        TOMAN -> USD
        USD -> RIAL
        RIAL -> TOMAN
    }
}

object MarketKeys {
    const val USD_TOMAN = "USD_TOMAN"
    const val EUR_TOMAN = "EUR_TOMAN"
    const val GOLD_18K_TOMAN = "GOLD_18K_TOMAN"
    const val GOLD_OUNCE_USD = "GOLD_OUNCE_USD"
    const val SILVER_OUNCE_USD = "SILVER_OUNCE_USD"
    const val COPPER_USD_LB = "COPPER_USD_LB"
    const val IRON_USD_TON = "IRON_USD_TON"
}

data class MarketQuote(
    val key: String,
    val price: Double,
    val sourceIndex: Int, // 1..5
    val sourceName: String,
    val updatedAtMs: Long,
    val isFromCache: Boolean = false
)

data class MarketSnapshot(
    val quotes: Map<String, MarketQuote> = emptyMap(),
    val lastSyncMs: Long = 0L,
    val isOfflineFallback: Boolean = false
) {
    fun quote(key: String): MarketQuote? = quotes[key]
    val usdToman: Double get() = quotes[MarketKeys.USD_TOMAN]?.price ?: 0.0
    val eurToman: Double get() = quotes[MarketKeys.EUR_TOMAN]?.price ?: 0.0
    val gold18kDirectToman: Double get() = quotes[MarketKeys.GOLD_18K_TOMAN]?.price ?: 0.0
    val goldOunceUsd: Double get() = quotes[MarketKeys.GOLD_OUNCE_USD]?.price ?: 0.0
    val silverOunceUsd: Double get() = quotes[MarketKeys.SILVER_OUNCE_USD]?.price ?: 0.0
    val copperUsdPerLb: Double get() = quotes[MarketKeys.COPPER_USD_LB]?.price ?: 0.0
    val ironUsdPerTon: Double get() = quotes[MarketKeys.IRON_USD_TON]?.price ?: 0.0
}

data class HoldingValuation(
    val holding: HoldingEntity,
    val assetType: AssetType,
    val unitPriceToman: Double,
    val unitPriceUsd: Double,
    val totalValueToman: Double,
    val totalValueUsd: Double,
    val sourceIndex: Int,
    val sourceName: String
)

data class MarketTickerItem(
    val assetType: AssetType,
    val title: String,
    val unitSuffix: String,
    val priceToman: Double,
    val priceUsd: Double,
    val intrinsicBenchmarkToman: Double? = null,
    val sourceIndex: Int,
    val sourceName: String,
    val updatedAtMs: Long,
    val isFromCache: Boolean
)

data class PortfolioSummary(
    val totalNetWorthToman: Double = 0.0,
    val totalNetWorthUsd: Double = 0.0,
    val totalNetWorthRial: Double = 0.0,
    val holdingValuations: List<HoldingValuation> = emptyList(),
    val tickers: List<MarketTickerItem> = emptyList()
)
