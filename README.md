# AssetPulse (`v1.0.0`)

A minimalist, offline-first, 100% private native Android portfolio tracker built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room Database**.

## Key Features
- **Instant Fetch on Launch:** Automatically refreshes live prices on `Lifecycle.Event.ON_RESUME` with a subtle progress bar and pull-to-refresh support.
- **100% Private Local Vault:** Holdings and cached market snapshots live strictly on-device in Room (`assetpulse_private_vault.db`) with cloud backup disabled (`android:allowBackup="false"`).
- **5-Source Resilient Fallback Engine (`PriceRepository.kt`):** Sequential 3-second-timeout fallback per asset across TGJU, Bonbast, AlanChand, Navasan/Sarafi, Yahoo Finance, Gold-API/Metals.live, MarketWatch/Investing.com, TradingEconomics, Stooq, and the offline Calculation Engine.
- **Exact On-Device Formulas (`CalculationEngine.kt`):**
  - 18k Gold (1g intrinsic benchmark): `(Gold_Ounce_USD * USD_Rate) / 41.4713`
  - 999 Pure Silver (1g): `(Silver_Ounce_USD * USD_Rate) / 31.1035`
  - 925 Sterling Silver (1g): `(Silver_Ounce_USD * USD_Rate) / 33.6254`
  - Copper (1kg): `Copper_USD_per_lb * 2.20462262 * USD_Rate`
  - Iron Ore (1kg): `(Iron_USD_per_metric_ton / 1000) * USD_Rate`
- **Dark Glassmorphism Dashboard:** Deep charcoal `#0D0F12` canvas, `#161A20` translucent cards with `1dp` hairline borders, one-tap `TMN / USD / IRR` toggle, eye privacy mask, and source-colored indicator dots (S1–S5).

## Build & Run in Android Studio
1. **Unzip** `AssetPulse-v1.0.0-Android.zip` to a local folder (e.g., `~/AndroidStudioProjects/AssetPulse`).
2. Open **Android Studio** (Ladybug 2024.2+ or newer with JDK 17).
3. Select **File → Open** and choose the unzipped `AssetPulse` directory.
4. Wait for **Gradle Sync** to download dependencies (Compose BOM, Room + KSP, OkHttp, Jsoup).
5. Connect an Android device (API 26+ / Android 8.0+) with USB Debugging enabled, or start an Android Emulator.
6. Click **Run ▶** (or press `Shift + F10`) to install and launch **AssetPulse**.
7. To run unit tests for the valuation formulas, run `./gradlew testDebugUnitTest` (or right-click `CalculationEngineTest.kt` → **Run**).

## Optional: Build APK via GitHub Actions
Push this folder to a GitHub repository and tag `v1.0.0`:

```bash
git init
git add .
git commit -m "Initial release: AssetPulse v1.0.0"
git branch -M main
git remote add origin https://github.com/<your-username>/assetpulse-android.git
git push -u origin main
git tag v1.0.0
git push origin v1.0.0
```

GitHub Actions (`.github/workflows/build-apk.yml`) will automatically compile and publish `AssetPulse-v1.0.0-debug-apk` under the **Actions** tab.
