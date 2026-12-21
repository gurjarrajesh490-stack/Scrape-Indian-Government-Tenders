package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.live.LivePortal
import com.example.data.model.SampleTenders
import com.example.data.model.Tender
import com.example.data.model.TenderDataSource
import com.example.data.model.TenderFilters
import com.example.ui.TendersUiState
import com.example.ui.components.FilterSortSheet
import com.example.ui.components.TenderCard
import com.example.ui.components.TenderDetailSheet
import com.example.ui.theme.AmberHighlight
import com.example.ui.theme.AmberHighlightBg
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBright
import com.example.ui.theme.UrgentRed
import com.example.util.TenderFormatters

@Composable
fun ExploreScreen(
    uiState: TendersUiState,
    onSearchChange: (String) -> Unit,
    onQuickCityClick: (String) -> Unit,
    onMaxValueSelect: (Double?) -> Unit = {},
    onUpdateFilters: ((TenderFilters) -> TenderFilters) -> Unit,
    onClearAll: () -> Unit,
    onRefresh: () -> Unit,
    onSyncLivePhone: () -> Unit = {},
    onLoadMoreLive: () -> Unit = {},
    onOpenLivePortal: (LivePortal) -> Unit = {},
    onToggleSave: (Tender) -> Unit,
    isSignedIn: Boolean = false,
    onGoogleAccountClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showFilterSheet by remember { mutableStateOf(false) }
    var detailTender by remember { mutableStateOf<Tender?>(null) }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val listState = rememberLazyListState()

    // Auto-load next batch of live bids smoothly as user scrolls near the bottom
    val shouldAutoLoadMore by remember(
        uiState.dataSource,
        uiState.isLoadingMore,
        uiState.isDirectSyncing,
        uiState.filteredTenders.size
    ) {
        derivedStateOf {
            if (uiState.dataSource != TenderDataSource.DeviceLive) return@derivedStateOf false
            if (uiState.isLoadingMore || uiState.isDirectSyncing) return@derivedStateOf false
            if (uiState.filteredTenders.isEmpty()) return@derivedStateOf false
            val totalItems = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 6 && lastVisible >= totalItems - 5
        }
    }

    LaunchedEffect(shouldAutoLoadMore, uiState.allTenders.size) {
        if (shouldAutoLoadMore && uiState.allTenders.size < maxOf(uiState.totalServerAvailable, 1200)) {
            onLoadMoreLive()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("explore_tender_list"),
        contentPadding = PaddingValues(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Hero Banner + Overlapping Search Bar
        item(key = "hero_and_search") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                // Compact Deep Navy Mobile-First Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp + statusBarTop)
                        .background(DeepNavy)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_tender_hero_banner_1797783589072),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        alpha = 0.85f
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        DeepNavy.copy(alpha = 0.72f),
                                        DeepNavy.copy(alpha = 0.90f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .align(Alignment.TopCenter)
                            .padding(
                                top = statusBarTop + 10.dp,
                                start = 16.dp,
                                end = 10.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                // Live badge
                                Surface(
                                    color = if (uiState.dataSource.isLive) {
                                        LiveGreen.copy(alpha = 0.25f)
                                    } else {
                                        AmberHighlight.copy(alpha = 0.30f)
                                    },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (uiState.dataSource.isLive) {
                                                        LiveGreenBright
                                                    } else {
                                                        Color(0xFFFBBF24)
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = when (uiState.dataSource) {
                                                TenderDataSource.FirestoreLive -> stringResource(R.string.live_data_badge)
                                                TenderDataSource.DeviceLive -> stringResource(R.string.live_phone_badge)
                                                TenderDataSource.FallbackSample -> stringResource(R.string.sample_data_badge)
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CrispWhite,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = CrispWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onGoogleAccountClick,
                                    modifier = Modifier.testTag("home_google_login_button")
                                ) {
                                    Icon(
                                        imageVector = if (isSignedIn) {
                                            Icons.Rounded.VerifiedUser
                                        } else {
                                            Icons.Rounded.AccountCircle
                                        },
                                        contentDescription = if (isSignedIn) {
                                            "Signed in with Google"
                                        } else {
                                            stringResource(R.string.sign_in_google)
                                        },
                                        tint = if (isSignedIn) LiveGreenBright else CrispWhite
                                    )
                                }
                                IconButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("refresh_tenders_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh_tenders),
                                        tint = CrispWhite
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Primary City Search Bar overlapping the bottom of the hero
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 96.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (uiState.filters.searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_city_placeholder),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = uiState.filters.searchQuery,
                                    onValueChange = onSearchChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        focusManager.clearFocus()
                                        onSyncLivePhone()
                                    }),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("city_search_input")
                                )
                            }
                            if (uiState.filters.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchChange("") },
                                    modifier = Modifier.testTag("clear_search_icon_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Loading bar
        item(key = "loading_indicator") {
            AnimatedVisibility(visible = uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                )
            }
        }

        // Quick-select city chips
        item(key = "quick_cities") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SampleTenders.quickCities.forEach { city ->
                    val selected = uiState.filters.searchQuery.trim().equals(city, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            focusManager.clearFocus()
                            onQuickCityClick(city)
                        },
                        label = {
                            Text(
                                text = city,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("quick_city_chip_${city.lowercase()}")
                    )
                }
            }
        }

        // Quick-select Max Tender Value (Budget Limit) chips
        item(key = "quick_budget_limit") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CurrencyRupee,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Limit:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TenderFilters.budgetPresets.forEach { (label, value) ->
                    val selected = uiState.filters.maxValueInr == value
                    FilterChip(
                        selected = selected,
                        onClick = { onMaxValueSelect(value) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LiveGreen,
                            selectedLabelColor = CrispWhite
                        ),
                        modifier = Modifier.testTag("quick_budget_chip_${label.lowercase().replace(Regex("[^a-z0-9]"), "_")}")
                    )
                }
            }
        }

        // Smart Direct Phone-IP Live Sync & Official Portals Action Card
        if (uiState.dataSource == TenderDataSource.FallbackSample && !uiState.isLoading || uiState.isDirectSyncing) {
            item(key = "sample_notice") {
                Surface(
                    color = if (uiState.isDirectSyncing) MaterialTheme.colorScheme.surface else AmberHighlightBg,
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isDirectSyncing) MaterialTheme.colorScheme.outline else AmberHighlight.copy(alpha = 0.30f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (uiState.isDirectSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = LiveGreen
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Fetching live bids from GeM, CPPP & Rajasthan…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                Text(
                                    text = uiState.errorBanner ?: stringResource(R.string.sample_data_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberHighlight
                                )
                            }
                        }

                        if (uiState.portalStatuses.isNotEmpty() && !uiState.isDirectSyncing) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.portalStatuses.forEach { st ->
                                    Surface(
                                        color = if (st.succeeded) LiveGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (st.succeeded) LiveGreen.copy(alpha = 0.4f) else AmberHighlight.copy(alpha = 0.25f)
                                        ),
                                        modifier = Modifier.clickable { onOpenLivePortal(st.portal) }
                                    ) {
                                        Text(
                                            text = "${st.portal.shortLabel}: ${if (st.succeeded) "${st.count} live" else "Open"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (st.succeeded) LiveGreen else AmberHighlight,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onSyncLivePhone,
                                enabled = !uiState.isDirectSyncing,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sync_live_phone_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync live bids on phone network",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync Live", style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = { onOpenLivePortal(LivePortal.GEM) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("open_live_portals_tab_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = "Open in-app live portals",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Live Portals", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Compact live source status strip when DeviceLive succeeded
        if (uiState.dataSource == TenderDataSource.DeviceLive && uiState.portalStatuses.isNotEmpty() && !uiState.isDirectSyncing) {
            item(key = "live_source_strip") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    uiState.portalStatuses.forEach { st ->
                        Surface(
                            color = if (st.succeeded) LiveGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(
                                1.dp,
                                if (st.succeeded) LiveGreen.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.clickable { onOpenLivePortal(st.portal) }
                        ) {
                            val chipLabel = if (st.succeeded) {
                                val shownTotal = maxOf(st.totalAvailable, st.count)
                                "${st.portal.shortLabel}: ${formatCountCompact(shownTotal)} live"
                            } else {
                                "${st.portal.shortLabel}: Open"
                            }
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (st.succeeded) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        // Summary KPI strip (Total Active, Matching City, Closing Soon)
        item(key = "summary_strip") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCard(
                    label = stringResource(R.string.stat_total_active),
                    value = formatCountCompact(uiState.totalActiveCount),
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    label = if (uiState.filters.searchQuery.isNotBlank()) {
                        TenderFormatters.toTitleCase(uiState.filters.searchQuery.trim()).take(12)
                    } else {
                        stringResource(R.string.stat_city_count)
                    },
                    value = formatCountIndian(uiState.matchingCount),
                    accentColor = LiveGreen,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    label = stringResource(R.string.stat_closing_soon),
                    value = formatCountIndian(uiState.closingSoonCount),
                    accentColor = UrgentRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Filters & Sort toolbar
        item(key = "filter_toolbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val countHeadline = if (
                        uiState.dataSource == TenderDataSource.DeviceLive &&
                        uiState.totalServerAvailable > uiState.matchingCount
                    ) {
                        "Showing ${formatCountIndian(uiState.matchingCount)} of ${formatCountIndian(uiState.totalServerAvailable)}"
                    } else {
                        "${formatCountIndian(uiState.matchingCount)} Tender${if (uiState.matchingCount == 1) "" else "s"} Found"
                    }
                    Text(
                        text = countHeadline,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Text(
                        text = "Sorted by ${uiState.filters.sortOption.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = { showFilterSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_filters_button"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (uiState.filters.activeFilterCount > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(uiState.filters.activeFilterCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_open_filters),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.filters)} & ${stringResource(R.string.sort_by)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Active filter indicator chip to reset quickly
        if (uiState.filters.activeFilterCount > 0 || uiState.filters.searchQuery.isNotBlank()) {
            item(key = "active_clear_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearAll)
                            .testTag("clear_all_filters_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.clear_search),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Tender Cards OR Friendly Empty State
        if (uiState.filteredTenders.isEmpty() && !uiState.isLoading) {
            item(key = "empty_state") {
                EmptyTendersState(
                    onClearSearch = onClearAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .padding(horizontal = 24.dp, vertical = 24.dp)
                )
            }
        } else {
            items(
                items = uiState.filteredTenders,
                key = { it.effectiveId }
            ) { tender ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp, vertical = 7.dp)
                        .animateItem()
                ) {
                    TenderCard(
                        tender = tender,
                        isSaved = uiState.savedIds.contains(tender.effectiveId),
                        onToggleSave = { onToggleSave(tender) },
                        onCardClick = { detailTender = tender },
                        onOpenPdf = {
                            if (TenderFormatters.isDirectPdfUrl(tender.pdfUrl)) {
                                TenderFormatters.downloadOrOpenPdf(context, tender.pdfUrl, tender.effectiveId)
                            } else {
                                detailTender = tender
                            }
                        },
                        onShare = {
                            TenderFormatters.shareTender(
                                context,
                                tender.title,
                                tender.effectiveId,
                                tender.pdfUrl
                            )
                        }
                    )
                }
            }

            if (uiState.dataSource == TenderDataSource.DeviceLive) {
                item(key = "load_more_live") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        OutlinedButton(
                            onClick = onLoadMoreLive,
                            enabled = !uiState.isLoadingMore && !uiState.isDirectSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("load_more_live_button")
                        ) {
                            if (uiState.isLoadingMore) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Loading more live bids…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Load more live GeM bids",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Load More Live Bids (+30)")
                            }
                        }
                    }
                }
            }
        }
    }

    // Solid status-bar scrim so scrolled chips never clash with the system clock/battery icons
    if (statusBarTop > 0.dp) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBarTop)
                .background(DeepNavy.copy(alpha = 0.94f))
                .align(Alignment.TopCenter)
        )
    }
    }

    detailTender?.let { active ->
        TenderDetailSheet(
            tender = active,
            isSaved = uiState.savedIds.contains(active.effectiveId),
            onDismiss = { detailTender = null },
            onToggleSave = { onToggleSave(active) },
            onOpenOnPortal = { portal -> onOpenLivePortal(portal) }
        )
    }

    if (showFilterSheet) {
        FilterSortSheet(
            currentFilters = uiState.filters,
            availableStates = uiState.availableStates,
            availablePortals = uiState.availablePortals,
            availableCategories = uiState.availableCategories,
            onApply = { updated -> onUpdateFilters { updated } },
            onReset = onClearAll,
            onDismiss = { showFilterSheet = false }
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EmptyTendersState(
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_tenders_1797783591283),
                contentDescription = stringResource(R.string.cd_empty_state),
                modifier = Modifier
                    .height(150.dp)
                    .fillMaxWidth(),
                contentScale = ContentScale.Fit
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.empty_tenders_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.empty_tenders_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onClearSearch,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_clear_search_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.clear_search))
            }
        }
    }
}

private fun formatCountIndian(count: Int): String =
    NumberFormat.getIntegerInstance(Locale("en", "IN")).format(count.coerceAtLeast(0))

private fun formatCountCompact(count: Int): String = when {
    count >= 100_000 -> String.format(Locale.US, "%.1fL", count / 100_000.0)
    count >= 10_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> formatCountIndian(count)
}
