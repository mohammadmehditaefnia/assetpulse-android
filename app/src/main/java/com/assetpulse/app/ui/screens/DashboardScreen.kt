package com.assetpulse.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetpulse.app.data.model.APP_VERSION
import com.assetpulse.app.data.model.DisplayCurrency
import com.assetpulse.app.data.model.HoldingValuation
import com.assetpulse.app.data.model.MarketTickerItem
import com.assetpulse.app.ui.AssetPulseViewModel
import com.assetpulse.app.ui.DashboardUiState
import com.assetpulse.app.ui.components.AddEditHoldingSheet
import com.assetpulse.app.ui.components.Formatters
import com.assetpulse.app.ui.components.GlassCard
import com.assetpulse.app.ui.components.SourceIndicatorDot
import com.assetpulse.app.ui.theme.AssetPulseColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(viewModel: AssetPulseViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Instant fetch on app launch & every time the app returns to foreground (ON_RESUME)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = AssetPulseColors.Background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::openAddSheet,
                containerColor = AssetPulseColors.GoldAccent,
                contentColor = Color(0xFF0D0F12),
                shape = RoundedCornerShape(16.dp),
                icon = { Icon(Icons.Rounded.Add, contentDescription = "Add Asset") },
                text = { Text("Add Asset", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refreshMarketPrices,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 12.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Header Bar
                item {
                    TopHeader(
                        isOffline = state.isOfflineFallback,
                        isRefreshing = state.isRefreshing,
                        onRefresh = viewModel::refreshMarketPrices
                    )
                }

                // 1. Top Hero Card (Total Net Worth)
                item {
                    HeroNetWorthCard(
                        state = state,
                        onToggleCurrency = viewModel::cycleDisplayCurrency,
                        onTogglePrivacy = viewModel::togglePrivacy
                    )
                }

                // 2. My Holdings Section
                item {
                    SectionLabel(
                        title = "MY HOLDINGS",
                        trailing = "${state.summary.holdingValuations.size} assets"
                    )
                }

                if (state.summary.holdingValuations.isEmpty()) {
                    item {
                        EmptyVaultCard(onAddClick = viewModel::openAddSheet)
                    }
                } else {
                    items(
                        items = state.summary.holdingValuations,
                        key = { it.holding.id }
                    ) { valuation ->
                        HoldingRowCard(
                            valuation = valuation,
                            displayCurrency = state.displayCurrency,
                            isPrivacyHidden = state.isPrivacyHidden,
                            onClick = { viewModel.openEditSheet(valuation.holding) }
                        )
                    }
                }

                // 3. Live Market Ticker Grid (Compact 2-column grid)
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    SectionLabel(
                        title = "LIVE MARKET TICKERS",
                        trailing = "Sources 1–5"
                    )
                }

                val tickerPairs = state.summary.tickers.chunked(2)
                items(tickerPairs) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { ticker ->
                            MarketTickerMiniCard(
                                ticker = ticker,
                                displayCurrency = state.displayCurrency,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (state.showAddEditSheet) {
        AddEditHoldingSheet(
            editingHolding = state.editingHolding,
            onDismiss = viewModel::closeSheet,
            onSave = viewModel::saveHolding,
            onDelete = viewModel::deleteHolding
        )
    }
}

@Composable
private fun TopHeader(
    isOffline: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "AssetPulse",
                style = MaterialTheme.typography.titleLarge,
                color = AssetPulseColors.TextPrimary
            )
            Surface(
                color = AssetPulseColors.CardSurfaceElevated,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = APP_VERSION,
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.GoldAccent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isOffline) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = "Offline cache",
                    tint = AssetPulseColors.GoldAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh prices",
                    tint = AssetPulseColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun HeroNetWorthCard(
    state: DashboardUiState,
    onToggleCurrency: () -> Unit,
    onTogglePrivacy: () -> Unit
) {
    val formattedTotal = when (state.displayCurrency) {
        DisplayCurrency.TOMAN -> Formatters.formatToman(state.summary.totalNetWorthToman)
        DisplayCurrency.USD -> Formatters.formatUsd(state.summary.totalNetWorthUsd)
        DisplayCurrency.RIAL -> Formatters.formatRial(state.summary.totalNetWorthRial)
    }

    val secondaryTotal = when (state.displayCurrency) {
        DisplayCurrency.TOMAN -> Formatters.formatUsd(state.summary.totalNetWorthUsd)
        DisplayCurrency.USD -> Formatters.formatToman(state.summary.totalNetWorthToman)
        DisplayCurrency.RIAL -> Formatters.formatUsd(state.summary.totalNetWorthUsd)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = AssetPulseColors.GoldAccent.copy(alpha = 0.22f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TOTAL NET WORTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.TextSecondary
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // One-tap currency toggle pill (TMN / USD / IRR)
                    Surface(
                        color = AssetPulseColors.Background.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleCurrency)
                    ) {
                        Text(
                            text = state.displayCurrency.code,
                            style = MaterialTheme.typography.labelSmall,
                            color = AssetPulseColors.GoldAccent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(
                        onClick = onTogglePrivacy,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isPrivacyHidden) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = "Toggle balance visibility",
                            tint = AssetPulseColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (state.isPrivacyHidden) "••••••••" else formattedTotal,
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isPrivacyHidden) "••••••" else "≈ $secondaryTotal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AssetPulseColors.EmeraldAccent
                )
                Text(
                    text = if (state.isOfflineFallback) {
                        "Cached • ${Formatters.formatSyncTime(state.lastSyncMs)}"
                    } else {
                        "Updated ${Formatters.formatSyncTime(state.lastSyncMs)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.TextMuted
                )
            }

            AnimatedVisibility(visible = state.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = AssetPulseColors.GoldAccent,
                    trackColor = AssetPulseColors.Background
                )
            }
        }
    }
}

@Composable
private fun HoldingRowCard(
    valuation: HoldingValuation,
    displayCurrency: DisplayCurrency,
    isPrivacyHidden: Boolean,
    onClick: () -> Unit
) {
    val primaryVal = when (displayCurrency) {
        DisplayCurrency.TOMAN -> Formatters.formatToman(valuation.totalValueToman)
        DisplayCurrency.USD -> Formatters.formatUsd(valuation.totalValueUsd)
        DisplayCurrency.RIAL -> Formatters.formatRial(valuation.totalValueToman * 10.0)
    }
    val secondaryVal = when (displayCurrency) {
        DisplayCurrency.USD -> Formatters.formatToman(valuation.totalValueToman)
        else -> Formatters.formatUsd(valuation.totalValueUsd)
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = valuation.assetType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (valuation.holding.note.isNotBlank()) {
                        Text(
                            text = "• ${valuation.holding.note}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AssetPulseColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (isPrivacyHidden) {
                        "••• ${valuation.assetType.unitLabel} • ${Formatters.formatToman(valuation.unitPriceToman)}/${valuation.assetType.unitLabel}"
                    } else {
                        "${Formatters.formatQuantity(valuation.holding.quantity, valuation.assetType.unitLabel)} • ${Formatters.formatToman(valuation.unitPriceToman)}/${valuation.assetType.unitLabel}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isPrivacyHidden) "••••••" else primaryVal,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AssetPulseColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isPrivacyHidden) "••••" else secondaryVal,
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.EmeraldAccent
                )
            }
        }
    }
}

@Composable
private fun MarketTickerMiniCard(
    ticker: MarketTickerItem,
    displayCurrency: DisplayCurrency,
    modifier: Modifier = Modifier
) {
    val displayedPrice = when (displayCurrency) {
        DisplayCurrency.USD -> Formatters.formatUsd(ticker.priceUsd)
        DisplayCurrency.RIAL -> Formatters.formatRial(ticker.priceToman * 10.0)
        DisplayCurrency.TOMAN -> Formatters.formatToman(ticker.priceToman)
    }

    GlassCard(
        modifier = modifier,
        cornerRadius = 16.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${ticker.title} (${ticker.unitSuffix})",
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                SourceIndicatorDot(sourceIndex = ticker.sourceIndex)
            }

            Text(
                text = displayedPrice,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = AssetPulseColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (ticker.intrinsicBenchmarkToman != null) {
                Text(
                    text = "Calc: ${Formatters.formatToman(ticker.intrinsicBenchmarkToman)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.GoldAccent.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "S${ticker.sourceIndex} • ${ticker.sourceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = Formatters.formatSyncTime(ticker.updatedAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = AssetPulseColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun EmptyVaultCard(onAddClick: () -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        onClick = onAddClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Your Private Vault is Empty",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Tap + Add Asset to track USD, EUR, Gold, Silver, Copper, or Iron privately on-device.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SectionLabel(title: String, trailing: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = AssetPulseColors.TextSecondary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelSmall,
            color = AssetPulseColors.TextMuted
        )
    }
}
