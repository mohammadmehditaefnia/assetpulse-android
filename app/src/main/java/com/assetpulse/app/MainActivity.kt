package com.assetpulse.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.assetpulse.app.data.local.PortfolioDatabase
import com.assetpulse.app.data.repository.PriceRepository
import com.assetpulse.app.ui.AssetPulseViewModel
import com.assetpulse.app.ui.screens.DashboardScreen
import com.assetpulse.app.ui.theme.AssetPulseTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val database = PortfolioDatabase.getInstance(applicationContext)
        val priceRepository = PriceRepository(
            context = applicationContext,
            cachedPriceDao = database.cachedPriceDao()
        )
        val factory = AssetPulseViewModel.Factory(
            holdingDao = database.holdingDao(),
            priceRepository = priceRepository
        )
        val viewModel = ViewModelProvider(this, factory)[AssetPulseViewModel::class.java]

        setContent {
            AssetPulseTheme {
                DashboardScreen(viewModel = viewModel)
            }
        }
    }
}
