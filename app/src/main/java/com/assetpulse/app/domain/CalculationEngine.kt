package com.assetpulse.app.domain

import com.assetpulse.app.data.local.HoldingEntity
import com.assetpulse.app.data.model.AssetType
import com.assetpulse.app.data.model.HoldingValuation
import com.assetpulse.app.data.model.MarketKeys
import com.assetpulse.app.data.model.MarketSnapshot
import com.assetpulse.app.data.model.MarketTickerItem
import com.assetpulse.app.data.model.PortfolioSummary

/**
 * Pure offline calculation engine.
 * Converts global commodity spot rates and Iranian open-market USD/EUR rates
 * into domestic Toman/Rial valuations strictly on-device.
 */
object CalculationEngine {

    const val GOLD_18K_DIVISOR = 41.4713
    const val SILVER_999_DIVISOR = 31.1035
    const val SILVER_925_DIVISOR = 33.6254
    const val TROY_OUNCE_TO_GRAMS = 31.1035
    const val POUNDS_PER_KG = 2.20462262
    const val KG_PER_METRIC_TON = 1000.0

    /**
     * 18k Gold intrinsic benchmark per gram (Tomans):
     * (Gold_Ounce_USD * USD_Rate) / 41.4713
     */
    fun calculate18kGoldIntrinsicToman(goldOunceUsd: Double, usdRateToman: Double): Double {
        if (goldOunceUsd <= 0.0 || usdRateToman <= 0.0) return 0.0
        return (goldOunceUsd * usdRateToman) / GOLD_18K_DIVISOR
    }

    /**
     * 24k Gold per gram (Tomans):
     * Derived from global Gold Ounce if available, else scaled 24/18 from domestic 18k gold.
     */
    fun calculate24kGoldToman(
        goldOunceUsd: Double,
        usdRateToman: Double,
        directGold18kToman: Double
    ): Double {
        if (goldOunceUsd > 0.0 && usdRateToman > 0.0) {
            return (goldOunceUsd * usdRateToman) / TROY_OUNCE_TO_GRAMS
        }
        if (directGold18kToman > 0.0) {
            return directGold18kToman * (24.0 / 18.0)
        }
        return 0.0
    }

    /**
     * 999 Pure Silver per gram (Tomans):
     * (Silver_Ounce_USD * USD_Rate) / 31.1035
     */
    fun calculateSilver999Toman(silverOunceUsd: Double, usdRateToman: Double): Double {
        if (silverOunceUsd <= 0.0 || usdRateToman <= 0.0) return 0.0
        return (silverOunceUsd * usdRateToman) / SILVER_999_DIVISOR
    }

    /**
     * 925 Sterling Silver per gram (Tomans):
     * (Silver_Ounce_USD * USD_Rate) / 33.6254
     */
    fun calculateSilver925Toman(silverOunceUsd: Double, usdRateToman: Double): Double {
        if (silverOunceUsd <= 0.0 || usdRateToman <= 0.0) return 0.0
        return (silverOunceUsd * usdRateToman) / SILVER_925_DIVISOR
    }

    /**
     * Copper per kilogram (Tomans):
     * International futures (HG=F) are quoted in USD/lb -> convert to USD/kg * USD_Rate.
     */
    fun calculateCopperPerKgToman(copperUsdPerLb: Double, usdRateToman: Double): Double {
        if (copperUsdPerLb <= 0.0 || usdRateToman <= 0.0) return 0.0
        return copperUsdPerLb * POUNDS_PER_KG * usdRateToman
    }

    /**
     * Iron Ore per kilogram (Tomans):
     * International futures (TIO=F) are quoted in USD/metric ton -> divide by 1000 * USD_Rate.
     */
    fun calculateIronPerKgToman(ironUsdPerMetricTon: Double, usdRateToman: Double): Double {
        if (ironUsdPerMetricTon <= 0.0 || usdRateToman <= 0.0) return 0.0
        return (ironUsdPerMetricTon / KG_PER_METRIC_TON) * usdRateToman
    }

    fun unitPriceToman(assetType: AssetType, snapshot: MarketSnapshot): Double {
        val usd = snapshot.usdToman
        return when (assetType) {
            AssetType.USD -> usd
            AssetType.EUR -> snapshot.eurToman
            AssetType.GOLD_18K -> {
                if (snapshot.gold18kDirectToman > 0.0) {
                    snapshot.gold18kDirectToman
                } else {
                    calculate18kGoldIntrinsicToman(snapshot.goldOunceUsd, usd)
                }
            }
            AssetType.GOLD_24K -> calculate24kGoldToman(
                snapshot.goldOunceUsd,
                usd,
                snapshot.gold18kDirectToman
            )
            AssetType.SILVER_999 -> calculateSilver999Toman(snapshot.silverOunceUsd, usd)
            AssetType.SILVER_925 -> calculateSilver925Toman(snapshot.silverOunceUsd, usd)
            AssetType.COPPER -> calculateCopperPerKgToman(snapshot.copperUsdPerLb, usd)
            AssetType.IRON -> calculateIronPerKgToman(snapshot.ironUsdPerTon, usd)
        }
    }

    fun evaluatePortfolio(
        holdings: List<HoldingEntity>,
        snapshot: MarketSnapshot
    ): PortfolioSummary {
        val usdRate = snapshot.usdToman

        val valuations = holdings.map { entity ->
            val type = AssetType.fromName(entity.assetType)
            val unitToman = unitPriceToman(type, snapshot)
            val unitUsd = if (usdRate > 0.0) unitToman / usdRate else 0.0
            val totalToman = entity.quantity * unitToman
            val totalUsd = if (usdRate > 0.0) totalToman / usdRate else 0.0
            val sourceQuote = primaryQuoteFor(type, snapshot)

            HoldingValuation(
                holding = entity,
                assetType = type,
                unitPriceToman = unitToman,
                unitPriceUsd = unitUsd,
                totalValueToman = totalToman,
                totalValueUsd = totalUsd,
                sourceIndex = sourceQuote?.sourceIndex ?: 5,
                sourceName = sourceQuote?.sourceName ?: "Calculated"
            )
        }

        val totalToman = valuations.sumOf { it.totalValueToman }
        val totalUsd = if (usdRate > 0.0) totalToman / usdRate else 0.0
        val totalRial = totalToman * 10.0

        val tickers = buildMarketTickers(snapshot)

        return PortfolioSummary(
            totalNetWorthToman = totalToman,
            totalNetWorthUsd = totalUsd,
            totalNetWorthRial = totalRial,
            holdingValuations = valuations,
            tickers = tickers
        )
    }

    private fun buildMarketTickers(snapshot: MarketSnapshot): List<MarketTickerItem> {
        val usd = snapshot.usdToman
        val intrinsicGold18k = calculate18kGoldIntrinsicToman(snapshot.goldOunceUsd, usd)
        val gold18kQuote = snapshot.quote(MarketKeys.GOLD_18K_TOMAN)
        val gold18kEffective = if (snapshot.gold18kDirectToman > 0.0) {
            snapshot.gold18kDirectToman
        } else {
            intrinsicGold18k
        }

        fun ticker(
            type: AssetType,
            title: String,
            unitSuffix: String,
            priceToman: Double,
            quoteKey: String,
            benchmark: Double? = null
        ): MarketTickerItem {
            val q = snapshot.quote(quoteKey)
            return MarketTickerItem(
                assetType = type,
                title = title,
                unitSuffix = unitSuffix,
                priceToman = priceToman,
                priceUsd = if (usd > 0.0) priceToman / usd else 0.0,
                intrinsicBenchmarkToman = benchmark,
                sourceIndex = q?.sourceIndex ?: 5,
                sourceName = q?.sourceName ?: "Calc Engine",
                updatedAtMs = q?.updatedAtMs ?: snapshot.lastSyncMs,
                isFromCache = q?.isFromCache ?: snapshot.isOfflineFallback
            )
        }

        return listOf(
            ticker(
                type = AssetType.USD,
                title = "USD",
                unitSuffix = "1 USD",
                priceToman = usd,
                quoteKey = MarketKeys.USD_TOMAN
            ),
            ticker(
                type = AssetType.EUR,
                title = "EUR",
                unitSuffix = "1 EUR",
                priceToman = snapshot.eurToman,
                quoteKey = MarketKeys.EUR_TOMAN
            ),
            MarketTickerItem(
                assetType = AssetType.GOLD_18K,
                title = "18k Gold",
                unitSuffix = "1g",
                priceToman = gold18kEffective,
                priceUsd = if (usd > 0.0) gold18kEffective / usd else 0.0,
                intrinsicBenchmarkToman = intrinsicGold18k.takeIf { it > 0.0 },
                sourceIndex = gold18kQuote?.sourceIndex ?: 5,
                sourceName = gold18kQuote?.sourceName ?: "Calc Engine",
                updatedAtMs = gold18kQuote?.updatedAtMs ?: snapshot.lastSyncMs,
                isFromCache = gold18kQuote?.isFromCache ?: snapshot.isOfflineFallback
            ),
            ticker(
                type = AssetType.SILVER_999,
                title = "Silver 999",
                unitSuffix = "1g",
                priceToman = calculateSilver999Toman(snapshot.silverOunceUsd, usd),
                quoteKey = MarketKeys.SILVER_OUNCE_USD
            ),
            ticker(
                type = AssetType.COPPER,
                title = "Copper",
                unitSuffix = "1kg",
                priceToman = calculateCopperPerKgToman(snapshot.copperUsdPerLb, usd),
                quoteKey = MarketKeys.COPPER_USD_LB
            ),
            ticker(
                type = AssetType.IRON,
                title = "Iron Ore",
                unitSuffix = "1kg",
                priceToman = calculateIronPerKgToman(snapshot.ironUsdPerTon, usd),
                quoteKey = MarketKeys.IRON_USD_TON
            )
        )
    }

    private fun primaryQuoteFor(type: AssetType, snapshot: MarketSnapshot) = when (type) {
        AssetType.USD -> snapshot.quote(MarketKeys.USD_TOMAN)
        AssetType.EUR -> snapshot.quote(MarketKeys.EUR_TOMAN)
        AssetType.GOLD_18K -> snapshot.quote(MarketKeys.GOLD_18K_TOMAN) ?: snapshot.quote(MarketKeys.GOLD_OUNCE_USD)
        AssetType.GOLD_24K -> snapshot.quote(MarketKeys.GOLD_OUNCE_USD) ?: snapshot.quote(MarketKeys.GOLD_18K_TOMAN)
        AssetType.SILVER_999, AssetType.SILVER_925 -> snapshot.quote(MarketKeys.SILVER_OUNCE_USD)
        AssetType.COPPER -> snapshot.quote(MarketKeys.COPPER_USD_LB)
        AssetType.IRON -> snapshot.quote(MarketKeys.IRON_USD_TON)
    }
}
