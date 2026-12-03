package com.assetpulse.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.assetpulse.app.data.local.CachedPriceDao
import com.assetpulse.app.data.local.CachedPriceEntity
import com.assetpulse.app.data.model.MarketKeys
import com.assetpulse.app.data.model.MarketQuote
import com.assetpulse.app.data.model.MarketSnapshot
import com.assetpulse.app.domain.CalculationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/**
 * Resilient Multi-Source Fallback Engine.
 * Tries up to 5 distinct sources sequentially per asset with a strict 3-second timeout per source.
 * Falls back cleanly to locally cached Room prices whenever offline or if all 5 sources fail.
 */
class PriceRepository(
    private val context: Context,
    private val cachedPriceDao: CachedPriceDao
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    suspend fun loadCachedSnapshot(): MarketSnapshot = withContext(Dispatchers.IO) {
        val cached = cachedPriceDao.getCachedPricesOnce()
        if (cached.isEmpty()) return@withContext MarketSnapshot()
        val map = cached.associate { entity ->
            entity.assetKey to MarketQuote(
                key = entity.assetKey,
                price = entity.price,
                sourceIndex = entity.sourceIndex,
                sourceName = entity.sourceName,
                updatedAtMs = entity.updatedAtMs,
                isFromCache = true
            )
        }
        MarketSnapshot(
            quotes = map,
            lastSyncMs = cached.maxOf { it.updatedAtMs },
            isOfflineFallback = true
        )
    }

    suspend fun refreshAllPrices(): MarketSnapshot = withContext(Dispatchers.IO) {
        val cachedMap = cachedPriceDao.getCachedPricesOnce().associateBy { it.assetKey }

        if (!isNetworkAvailable()) {
            return@withContext loadCachedSnapshot()
        }

        val now = System.currentTimeMillis()

        // Phase 1: Fetch global commodities & Iranian open-market USD/EUR in parallel
        val phase1 = coroutineScope {
            val usdDeferred = async { fetchIranianUsd(cachedMap) }
            val eurDeferred = async { fetchIranianEur(cachedMap) }
            val goldOzDeferred = async { fetchGlobalGoldOunce(cachedMap) }
            val silverOzDeferred = async { fetchGlobalSilverOunce(cachedMap) }
            val copperDeferred = async { fetchGlobalCopper(cachedMap) }
            val ironDeferred = async { fetchGlobalIronOre(cachedMap) }

            listOfNotNull(
                usdDeferred.await(),
                eurDeferred.await(),
                goldOzDeferred.await(),
                silverOzDeferred.await(),
                copperDeferred.await(),
                ironDeferred.await()
            ).associateBy { it.key }.toMutableMap()
        }

        // Phase 2: Resolve EUR cross-rate fallback if EUR missed sources 1-4
        val usdRate = phase1[MarketKeys.USD_TOMAN]?.price ?: 0.0
        val eurQuote = phase1[MarketKeys.EUR_TOMAN]
        if ((eurQuote == null || eurQuote.isFromCache) && usdRate > 0.0) {
            val eurUsd = fetchYahooChartPrice("EURUSD=X")
            if (eurUsd != null && eurUsd in 0.7..1.6) {
                phase1[MarketKeys.EUR_TOMAN] = MarketQuote(
                    key = MarketKeys.EUR_TOMAN,
                    price = usdRate * eurUsd,
                    sourceIndex = 5,
                    sourceName = "Calc Cross-Rate",
                    updatedAtMs = now,
                    isFromCache = false
                )
            }
        }

        // Phase 3: Fetch Iranian 18k Gold (Sources 1-4 domestic, Source 5 Calculation Fallback Engine)
        val goldOz = phase1[MarketKeys.GOLD_OUNCE_USD]?.price ?: 0.0
        val gold18k = fetchIranianGold18k(
            goldOunceUsd = goldOz,
            usdRateToman = usdRate,
            cachedMap = cachedMap
        )
        if (gold18k != null) {
            phase1[MarketKeys.GOLD_18K_TOMAN] = gold18k
        }

        // Persist freshly fetched quotes locally for offline-first fallback
        val freshEntities = phase1.values
            .filter { !it.isFromCache && it.price > 0.0 }
            .map { q ->
                CachedPriceEntity(
                    assetKey = q.key,
                    price = q.price,
                    sourceIndex = q.sourceIndex,
                    sourceName = q.sourceName,
                    updatedAtMs = q.updatedAtMs
                )
            }
        if (freshEntities.isNotEmpty()) {
            cachedPriceDao.upsertPrices(freshEntities)
        }

        val anyFresh = freshEntities.isNotEmpty()
        val latestTimestamp = phase1.values.maxOfOrNull { it.updatedAtMs } ?: now

        MarketSnapshot(
            quotes = phase1,
            lastSyncMs = latestTimestamp,
            isOfflineFallback = !anyFresh
        )
    }

    // =========================================================================
    // IRANIAN OPEN-MARKET CURRENCIES & DOMESTIC 18K GOLD (5 SOURCES EACH)
    // =========================================================================

    private suspend fun fetchIranianUsd(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.USD_TOMAN,
        minValid = 10_000.0,
        maxValid = 5_000_000.0,
        cachedMap = cachedMap,
        sources = listOf(
            "TGJU" to { parseTgjuPrice("price_dollar_rl", divideByTen = true) },
            "Bonbast" to { parseBonbastPrice(listOf("usd1", "usd2")) },
            "AlanChand" to { parseAlanChandCurrency(listOf("usd", "دلار")) },
            "Navasan/Sarafi" to { parseNavasanOrSarafi("usd_sell", "usd") },
            "Cached/Ref Fallback" to { cachedMap[MarketKeys.USD_TOMAN]?.price }
        )
    )

    private suspend fun fetchIranianEur(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.EUR_TOMAN,
        minValid = 10_000.0,
        maxValid = 6_000_000.0,
        cachedMap = cachedMap,
        sources = listOf(
            "TGJU" to { parseTgjuPrice("price_eur", divideByTen = true) },
            "Bonbast" to { parseBonbastPrice(listOf("eur1", "eur2")) },
            "AlanChand" to { parseAlanChandCurrency(listOf("eur", "یورو")) },
            "Navasan/Sarafi" to { parseNavasanOrSarafi("eur", "eur_sell") },
            "Cached/Ref Fallback" to { cachedMap[MarketKeys.EUR_TOMAN]?.price }
        )
    )

    private suspend fun fetchIranianGold18k(
        goldOunceUsd: Double,
        usdRateToman: Double,
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.GOLD_18K_TOMAN,
        minValid = 500_000.0,
        maxValid = 100_000_000.0,
        cachedMap = cachedMap,
        sources = listOf(
            "TGJU" to { parseTgjuPrice("geram18", divideByTen = true) },
            "Bonbast" to { parseBonbastPrice(listOf("gol18")) },
            "AlanChand" to { parseAlanChandGold18k() },
            "Navasan/Sarafi" to { parseNavasanOrSarafi("18ayar", "gold18") },
            "Calc Engine" to {
                CalculationEngine.calculate18kGoldIntrinsicToman(goldOunceUsd, usdRateToman)
                    .takeIf { it > 0.0 }
            }
        )
    )

    // =========================================================================
    // GLOBAL COMMODITIES (5 SOURCES EACH)
    // =========================================================================

    private suspend fun fetchGlobalGoldOunce(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.GOLD_OUNCE_USD,
        minValid = 500.0,
        maxValid = 25_000.0,
        cachedMap = cachedMap,
        sources = listOf(
            "Yahoo Finance" to { fetchYahooChartPrice("GC=F") },
            "Gold-API/Metals" to { fetchGoldApiOrMetalsLive("XAU", "gold") },
            "MarketWatch/Inv" to { fetchInvestingOrMarketWatch("https://www.marketwatch.com/investing/future/gc00", "https://www.investing.com/commodities/gold") },
            "TradingEconomics" to { fetchTradingEconomicsCommodity("Gold") },
            "Stooq" to { fetchStooqCsvPrice("xauusd") }
        )
    )

    private suspend fun fetchGlobalSilverOunce(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.SILVER_OUNCE_USD,
        minValid = 5.0,
        maxValid = 500.0,
        cachedMap = cachedMap,
        sources = listOf(
            "Yahoo Finance" to { fetchYahooChartPrice("SI=F") },
            "Gold-API/Metals" to { fetchGoldApiOrMetalsLive("XAG", "silver") },
            "MarketWatch/Inv" to { fetchInvestingOrMarketWatch("https://www.marketwatch.com/investing/future/si00", "https://www.investing.com/commodities/silver") },
            "TradingEconomics" to { fetchTradingEconomicsCommodity("Silver") },
            "Stooq" to { fetchStooqCsvPrice("xagusd") }
        )
    )

    private suspend fun fetchGlobalCopper(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.COPPER_USD_LB,
        minValid = 0.5,
        maxValid = 50.0,
        cachedMap = cachedMap,
        sources = listOf(
            "Yahoo Finance" to { fetchYahooChartPrice("HG=F") },
            "Metals.live" to { fetchGoldApiOrMetalsLive("HG", "copper") },
            "MarketWatch/Inv" to { fetchInvestingOrMarketWatch("https://www.marketwatch.com/investing/future/hg00", "https://www.investing.com/commodities/copper") },
            "TradingEconomics" to { fetchTradingEconomicsCommodity("Copper") },
            "Stooq" to { fetchStooqCsvPrice("hg.f") }
        )
    )

    private suspend fun fetchGlobalIronOre(
        cachedMap: Map<String, CachedPriceEntity>
    ): MarketQuote? = fetchWithFallback(
        key = MarketKeys.IRON_USD_TON,
        minValid = 20.0,
        maxValid = 1_000.0,
        cachedMap = cachedMap,
        sources = listOf(
            "Yahoo Finance" to { fetchYahooChartPrice("TIO=F") },
            "Metals.live" to { fetchGoldApiOrMetalsLive("IRON", "iron") },
            "MarketWatch/Inv" to { fetchInvestingOrMarketWatch("https://www.investing.com/commodities/iron-ore-62-cfr-futures", "https://www.marketwatch.com/investing/future/tio00") },
            "TradingEconomics" to { fetchTradingEconomicsCommodity("Iron Ore") },
            "Stooq" to { fetchStooqCsvPrice("tio.f") }
        )
    )

    // =========================================================================
    // FALLBACK RUNNER (3-SECOND TIMEOUT PER SOURCE)
    // =========================================================================

    private suspend fun fetchWithFallback(
        key: String,
        minValid: Double,
        maxValid: Double,
        cachedMap: Map<String, CachedPriceEntity>,
        sources: List<Pair<String, suspend () -> Double?>>
    ): MarketQuote? {
        val now = System.currentTimeMillis()
        sources.forEachIndexed { index, (sourceName, fetcher) ->
            val result = withTimeoutOrNull(3_000L) {
                runCatching { fetcher() }.getOrNull()
            }
            if (result != null && result.isFinite() && result in minValid..maxValid) {
                return MarketQuote(
                    key = key,
                    price = result,
                    sourceIndex = index + 1,
                    sourceName = sourceName,
                    updatedAtMs = now,
                    isFromCache = false
                )
            }
        }

        // Offline / all-5-failed fallback to Room cache
        val cached = cachedMap[key] ?: return null
        return MarketQuote(
            key = key,
            price = cached.price,
            sourceIndex = cached.sourceIndex,
            sourceName = "${cached.sourceName} (Cached)",
            updatedAtMs = cached.updatedAtMs,
            isFromCache = true
        )
    }

    // =========================================================================
    // SOURCE PARSERS — IRANIAN SOURCES
    // =========================================================================

    private fun parseTgjuPrice(slug: String, divideByTen: Boolean): Double? {
        // 1) Try TGJU lightweight JSON endpoint first
        val jsonBody = httpGet("https://call1.tgju.org/ajax.json")
        if (jsonBody != null) {
            runCatching {
                val root = JSONObject(jsonBody)
                val current = root.optJSONObject("current")
                val item = current?.optJSONObject(slug)
                val raw = item?.optString("p")
                val parsed = parseNumeric(raw)
                if (parsed != null && parsed > 0) {
                    return if (divideByTen) parsed / 10.0 else parsed
                }
            }
        }

        // 2) Fallback to TGJU HTML profile page
        val html = httpGet("https://www.tgju.org/profile/$slug") ?: return null
        val doc = Jsoup.parse(html)
        val priceText = doc.selectFirst("span[data-col=info.last_trade.PDrCotVal]")?.text()
            ?: doc.selectFirst("tr[data-market-row=$slug] td.nf")?.text()
            ?: doc.selectFirst(".value .text-left")?.text()
        val parsed = parseNumeric(priceText) ?: return null
        return if (divideByTen) parsed / 10.0 else parsed
    }

    private fun parseBonbastPrice(elementIds: List<String>): Double? {
        val html = httpGet("https://bonbast.com/") ?: return null
        val doc = Jsoup.parse(html)
        for (id in elementIds) {
            val raw = doc.selectFirst("#$id")?.text()
            val parsed = parseNumeric(raw)
            if (parsed != null && parsed > 0) return parsed
        }
        return null
    }

    private fun parseAlanChandCurrency(keywords: List<String>): Double? {
        val html = httpGet("https://alanchand.com/currencies-price") ?: return null
        val doc = Jsoup.parse(html)
        for (row in doc.select("table tr")) {
            val rowText = row.text().lowercase()
            if (keywords.any { rowText.contains(it.lowercase()) }) {
                val cells = row.select("td")
                for (cell in cells.drop(1)) {
                    val parsed = parseNumeric(cell.text())
                    if (parsed != null && parsed > 10_000.0) return parsed
                }
            }
        }
        return null
    }

    private fun parseAlanChandGold18k(): Double? {
        val html = httpGet("https://alanchand.com/gold-price") ?: return null
        val doc = Jsoup.parse(html)
        for (row in doc.select("table tr")) {
            val rowText = row.text()
            if (rowText.contains("18") || rowText.contains("۱۸")) {
                val cells = row.select("td")
                for (cell in cells.drop(1)) {
                    val parsed = parseNumeric(cell.text())
                    if (parsed != null && parsed > 500_000.0) return parsed
                }
            }
        }
        return null
    }

    private fun parseNavasanOrSarafi(vararg keys: String): Double? {
        // Navasan public JSON endpoint
        val jsonBody = httpGet("https://api.navasan.tech/latest/?api_key=free")
        if (jsonBody != null) {
            runCatching {
                val root = JSONObject(jsonBody)
                for (k in keys) {
                    val obj = root.optJSONObject(k)
                    val value = parseNumeric(obj?.optString("value"))
                    if (value != null && value > 0) return value
                }
            }
        }
        // Sarafi HTML fallback
        val html = httpGet("https://sarafi.io/") ?: return null
        val doc = Jsoup.parse(html)
        for (k in keys) {
            val el = doc.selectFirst("[data-symbol*=$k], [id*=$k]")
            val value = parseNumeric(el?.text())
            if (value != null && value > 0) return value
        }
        return null
    }

    // =========================================================================
    // SOURCE PARSERS — GLOBAL COMMODITIES
    // =========================================================================

    private fun fetchYahooChartPrice(symbol: String): Double? {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$symbol?interval=1d&range=1d"
        val body = httpGet(url) ?: return null
        return runCatching {
            val root = JSONObject(body)
            val result = root.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
            val meta = result.getJSONObject("meta")
            val price = meta.optDouble("regularMarketPrice", Double.NaN)
            if (price.isFinite() && price > 0.0) price else meta.optDouble("chartPreviousClose", Double.NaN)
        }.getOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    private fun fetchGoldApiOrMetalsLive(goldApiSymbol: String, metalsLiveKey: String): Double? {
        // 1) gold-api.com public JSON (no key needed for XAU/XAG)
        if (goldApiSymbol == "XAU" || goldApiSymbol == "XAG") {
            val body = httpGet("https://api.gold-api.com/price/$goldApiSymbol")
            if (body != null) {
                val price = runCatching { JSONObject(body).optDouble("price", Double.NaN) }.getOrNull()
                if (price != null && price.isFinite() && price > 0.0) return price
            }
        }
        // 2) metals.live public JSON feed
        val spotBody = httpGet("https://api.metals.live/v1/spot") ?: return null
        return runCatching {
            val arr = JSONArray(spotBody)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.has(metalsLiveKey)) {
                    val v = obj.optDouble(metalsLiveKey, Double.NaN)
                    if (v.isFinite() && v > 0.0) return@runCatching v
                }
            }
            null
        }.getOrNull()
    }

    private fun fetchInvestingOrMarketWatch(primaryUrl: String, secondaryUrl: String): Double? {
        for (url in listOf(primaryUrl, secondaryUrl)) {
            val html = httpGet(url) ?: continue
            val doc = Jsoup.parse(html)
            val candidate = doc.selectFirst("[data-test=instrument-price-last]")?.text()
                ?: doc.selectFirst(".intraday__price bg-quote")?.text()
                ?: doc.selectFirst(".intraday__price .value")?.text()
                ?: doc.selectFirst("meta[name=price]")?.attr("content")
            val parsed = parseNumeric(candidate)
            if (parsed != null && parsed > 0.0) return parsed
        }
        return null
    }

    private fun fetchTradingEconomicsCommodity(commodityName: String): Double? {
        val html = httpGet("https://tradingeconomics.com/commodities") ?: return null
        val doc = Jsoup.parse(html)
        for (row in doc.select("table tr")) {
            val nameCell = row.selectFirst("td a, td b")?.text()?.trim() ?: continue
            if (nameCell.equals(commodityName, ignoreCase = true)) {
                val priceCell = row.selectFirst("td#p")?.text()
                    ?: row.select("td").getOrNull(1)?.text()
                val parsed = parseNumeric(priceCell)
                if (parsed != null && parsed > 0.0) return parsed
            }
        }
        return null
    }

    private fun fetchStooqCsvPrice(symbol: String): Double? {
        val csv = httpGet("https://stooq.com/q/l/?s=$symbol&f=sd2t2ohlcv&h&e=csv") ?: return null
        val lines = csv.trim().lines()
        if (lines.size < 2) return null
        val cols = lines[1].split(",")
        // Format: Symbol,Date,Time,Open,High,Low,Close,Volume -> index 6 is Close
        if (cols.size < 7) return null
        return parseNumeric(cols[6])
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private fun httpGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/html, text/csv, */*")
            .build()
        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        }.getOrNull()
    }

    private fun parseNumeric(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val normalized = raw
            .replace('۰', '0').replace('۱', '1').replace('۲', '2')
            .replace('۳', '3').replace('۴', '4').replace('۵', '5')
            .replace('۶', '6').replace('۷', '7').replace('۸', '8').replace('۹', '9')
            .replace(",", "")
            .trim()
        val match = Regex("-?\\d+(\\.\\d+)?").find(normalized) ?: return null
        return match.value.toDoubleOrNull()
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
