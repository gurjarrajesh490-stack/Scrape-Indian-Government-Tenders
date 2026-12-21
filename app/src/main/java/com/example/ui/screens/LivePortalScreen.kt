package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.live.LivePortal
import com.example.data.model.Tender
import com.example.data.model.TenderDataSource
import com.example.ui.TendersUiState
import com.example.ui.components.TenderCard
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBg
import com.example.ui.theme.LiveGreenBright
import com.example.ui.theme.UrgentRed
import com.example.util.TenderFormatters
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

private const val PORTAL_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private enum class LiveViewMode { CARDS, WEBSITE }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePortalScreen(
    selectedPortal: LivePortal,
    uiState: TendersUiState,
    onSelectPortal: (LivePortal) -> Unit,
    onToggleSave: (Tender) -> Unit,
    onSyncLivePhone: () -> Unit,
    onLoadMoreLive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val appFilters = uiState.filters

    // Default to native no-login Tender Cards just like the Tenders tab
    var viewMode by rememberSaveable { mutableStateOf(LiveViewMode.CARDS) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var currentUrl by remember(selectedPortal) { mutableStateOf(selectedPortal.url) }
    var errorMessage by remember(selectedPortal) { mutableStateOf<String?>(null) }
    var lastLoadedPortal by remember { mutableStateOf<LivePortal?>(null) }
    var triedFallbackHome by remember(selectedPortal) { mutableStateOf(false) }
    var appliedFilterStatus by remember(selectedPortal) { mutableStateOf<String?>(null) }

    // Filter live tenders to match the selected portal (no login required!)
    val portalStatus = remember(uiState.portalStatuses, selectedPortal) {
        uiState.portalStatuses.firstOrNull { it.portal == selectedPortal }
    }
    val portalCards = remember(uiState.allTenders, uiState.dataSource, selectedPortal, appFilters) {
        if (!uiState.dataSource.isLive) {
            emptyList()
        } else {
            uiState.allTenders.filter { tender ->
                matchesPortal(tender.sourcePortal, selectedPortal)
            }.let { list ->
                val query = appFilters.searchQuery.trim().lowercase(Locale.US)
                val byQuery = if (query.isEmpty()) list else list.filter { t ->
                    t.city.lowercase(Locale.US).contains(query) ||
                        t.state.lowercase(Locale.US).contains(query) ||
                        t.title.lowercase(Locale.US).contains(query) ||
                        t.department.lowercase(Locale.US).contains(query) ||
                        t.effectiveId.lowercase(Locale.US).contains(query)
                }
                val byBudget = if (appFilters.maxValueInr == null) byQuery else byQuery.filter { t ->
                    t.estimatedValue <= 0.0 || t.estimatedValue <= appFilters.maxValueInr
                }
                byBudget
            }
        }
    }

    val activeSearchTerm = remember(appFilters) {
        appFilters.searchQuery.trim().ifBlank {
            if (appFilters.selectedState != com.example.data.model.TenderFilters.ALL_OPTION) appFilters.selectedState else ""
        }
    }
    val hasAnyFilter = activeSearchTerm.isNotBlank() ||
        appFilters.maxValueInr != null ||
        appFilters.selectedCategory != com.example.data.model.TenderFilters.ALL_OPTION

    val filterSummaryText = remember(appFilters, activeSearchTerm) {
        buildList {
            if (activeSearchTerm.isNotBlank()) add(activeSearchTerm.take(18))
            appFilters.maxValueInr?.let { add("≤ ${TenderFormatters.formatInrCompact(it)}") }
            if (appFilters.selectedCategory != com.example.data.model.TenderFilters.ALL_OPTION) add(appFilters.selectedCategory)
        }.joinToString(" • ")
    }

    fun applyAppFilterToPage(showToast: Boolean) {
        val wv = webViewRef ?: return
        val term = activeSearchTerm
        if (term.isBlank()) {
            if (showToast) {
                Toast.makeText(
                    context,
                    "Set a city or keyword in Tenders tab to auto-fill here",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }
        val js = buildAutoFillFilterScript(
            portal = selectedPortal,
            query = term,
            autoSubmit = selectedPortal == LivePortal.GEM
        )
        wv.evaluateJavascript(js) { rawResult ->
            val result = rawResult?.trim('"').orEmpty()
            when (result) {
                "submitted" -> {
                    appliedFilterStatus = "Applied \"$term\" on ${selectedPortal.shortLabel}"
                    if (showToast) {
                        Toast.makeText(context, "Filtered ${selectedPortal.shortLabel} for \"$term\"", Toast.LENGTH_SHORT).show()
                    }
                }
                "filled" -> {
                    appliedFilterStatus = "Filled \"$term\" — tap Search / captcha"
                    if (showToast) {
                        Toast.makeText(context, "Filled \"$term\" — enter captcha & tap Search", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    copyTextToClipboard(context, term)
                    appliedFilterStatus = "Copied \"$term\" (paste in portal search)"
                    if (showToast) {
                        Toast.makeText(context, "Copied \"$term\" — paste into this portal's search box", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun jumpPastLoginToActiveTenders() {
        val wv = webViewRef ?: return
        wv.evaluateJavascript(SKIP_LOGIN_TO_ACTIVE_TENDERS_SCRIPT) { rawResult ->
            val result = rawResult?.trim('"').orEmpty()
            if (result == "clicked") {
                Toast.makeText(context, "Opening public Active Tenders…", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "No login needed — browse public links below", Toast.LENGTH_SHORT).show()
            }
        }
    }

    BackHandler(enabled = viewMode == LiveViewMode.WEBSITE && canGoBack) {
        webViewRef?.goBack()
    }

    LaunchedEffect(selectedPortal, webViewRef, viewMode) {
        if (viewMode != LiveViewMode.WEBSITE) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        if (lastLoadedPortal != selectedPortal) {
            errorMessage = null
            appliedFilterStatus = null
            triedFallbackHome = false
            isLoading = true
            loadProgress = 10
            lastLoadedPortal = selectedPortal
            currentUrl = selectedPortal.url
            wv.loadUrl(selectedPortal.url)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("live_portal_screen")
    ) {
        // Deep Navy Header + Portal Switcher + Cards/Website Toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeepNavy)
                .padding(top = statusBarTop + 10.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = LiveGreenBright,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Live Tenders (No Login)",
                            style = MaterialTheme.typography.titleMedium,
                            color = CrispWhite,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (viewMode == LiveViewMode.CARDS) {
                                "Clean mobile cards • Direct PDF download"
                            } else {
                                "Public portal • Mobile view"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispWhite.copy(alpha = 0.80f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = {
                        if (viewMode == LiveViewMode.CARDS) onSyncLivePhone()
                        else {
                            errorMessage = null
                            webViewRef?.reload()
                        }
                    },
                    modifier = Modifier.testTag("live_header_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh live portal",
                        tint = CrispWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Portal Switcher Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LivePortal.entries.forEach { portal ->
                    val selected = portal == selectedPortal
                    val statusForChip = uiState.portalStatuses.firstOrNull { it.portal == portal }
                    val chipText = if (statusForChip != null && statusForChip.succeeded) {
                        "${portal.shortLabel} (${formatCompactLive(maxOf(statusForChip.totalAvailable, statusForChip.count))})"
                    } else {
                        portal.shortLabel
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPortal(portal) },
                        label = {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = LiveGreen,
                            selectedLabelColor = CrispWhite,
                            containerColor = CrispWhite.copy(alpha = 0.12f),
                            labelColor = CrispWhite.copy(alpha = 0.90f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = CrispWhite.copy(alpha = 0.22f),
                            selectedBorderColor = LiveGreenBright
                        ),
                        modifier = Modifier.testTag("live_portal_chip_${portal.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Clean Cards vs Website Segmented Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CrispWhite.copy(alpha = 0.10f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModePill(
                    label = "Cards View",
                    icon = Icons.Rounded.ViewAgenda,
                    selected = viewMode == LiveViewMode.CARDS,
                    onClick = { viewMode = LiveViewMode.CARDS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_mode_cards")
                )
                ModePill(
                    label = "Website View",
                    icon = Icons.Rounded.Language,
                    selected = viewMode == LiveViewMode.WEBSITE,
                    onClick = { viewMode = LiveViewMode.WEBSITE },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_mode_website")
                )
            }
        }

        if (viewMode == LiveViewMode.CARDS) {
            // Native No-Login Tender Cards Feed (exact same design as Tenders tab!)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("live_cards_list"),
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (uiState.isDirectSyncing) {
                    item(key = "live_syncing_banner") {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = LiveGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Fetching live ${selectedPortal.label} tenders without login…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (portalCards.isEmpty() && !uiState.isDirectSyncing) {
                    item(key = "portal_cards_empty") {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 560.dp)
                                .padding(horizontal = 16.dp, vertical = 18.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = LiveGreen,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${selectedPortal.label} Public Feed",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val reason = if (activeSearchTerm.isNotBlank() && portalStatus?.succeeded == true) {
                                    "No loaded ${selectedPortal.shortLabel} cards matched \"$activeSearchTerm\". Clear search or browse the public website directly."
                                } else {
                                    "${selectedPortal.label} requires browser verification / captcha for bulk listing. No login is needed — tap Open Public Website to see live tenders."
                                }
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = onSyncLivePhone,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("live_cards_retry_button")
                                    ) {
                                        Text("Retry Feed")
                                    }
                                    Button(
                                        onClick = { viewMode = LiveViewMode.WEBSITE },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("live_cards_open_website_button")
                                    ) {
                                        Text("Public Website")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "portal_cards_summary") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val totalAvailable = maxOf(portalStatus?.totalAvailable ?: portalCards.size, portalCards.size)
                            val countText = if (totalAvailable > portalCards.size) {
                                "Showing ${formatIndianLive(portalCards.size)} of ${formatIndianLive(totalAvailable)}"
                            } else {
                                "${formatIndianLive(portalCards.size)} Live Tenders"
                            }
                            Text(
                                text = "${selectedPortal.shortLabel} • $countText",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "No login needed",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiveGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    items(
                        items = portalCards,
                        key = { it.effectiveId }
                    ) { tender ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            TenderCard(
                                tender = tender,
                                isSaved = uiState.savedIds.contains(tender.effectiveId),
                                onToggleSave = { onToggleSave(tender) },
                                onOpenPdf = { TenderFormatters.downloadOrOpenPdf(context, tender.pdfUrl, tender.effectiveId) },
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

                    if (selectedPortal == LivePortal.GEM && uiState.dataSource == TenderDataSource.DeviceLive) {
                        item(key = "live_cards_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onLoadMoreLive,
                                    enabled = !uiState.isLoadingMore && !uiState.isDirectSyncing,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("live_cards_load_more_button")
                                ) {
                                    if (uiState.isLoadingMore) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Loading more GeM bids…")
                                    } else {
                                        Text("Load More Live Bids (+30)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Website View (Pure Mobile-Only + Skip Login helper + App Filter Auto-Fill)
            if (hasAnyFilter) {
                Surface(
                    color = LiveGreenBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "App Filter: $filterSummaryText",
                                style = MaterialTheme.typography.labelMedium,
                                color = LiveGreen,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (appliedFilterStatus != null) {
                                Text(
                                    text = appliedFilterStatus.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveGreen.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { applyAppFilterToPage(showToast = true) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LiveGreen,
                                contentColor = CrispWhite
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("live_apply_app_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Apply app filter to portal",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Apply",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.testTag("live_web_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Previous page",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward,
                        modifier = Modifier.testTag("live_web_forward")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Next page",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            errorMessage = null
                            triedFallbackHome = false
                            webViewRef?.loadUrl(selectedPortal.url)
                        },
                        modifier = Modifier.testTag("live_web_home")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Portal home",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { TenderFormatters.openExternalUrl(context, currentUrl.ifBlank { selectedPortal.url }) },
                        modifier = Modifier.testTag("live_open_external_browser")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open in Chrome",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (selectedPortal != LivePortal.GEM) {
                        OutlinedButton(
                            onClick = { jumpPastLoginToActiveTenders() },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .padding(end = 4.dp)
                                .testTag("live_skip_login_public_button")
                        ) {
                            Text(
                                text = "Public Tenders",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    } else if (activeSearchTerm.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                copyTextToClipboard(context, activeSearchTerm)
                                Toast.makeText(context, "Copied \"$activeSearchTerm\"", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .padding(end = 4.dp)
                                .testTag("live_copy_city_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy city filter",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = activeSearchTerm.take(10),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = LiveGreen,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowFileAccess = false
                                allowContentAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                setSupportMultipleWindows(false)
                                builtInZoomControls = true
                                displayZoomControls = false
                                useWideViewPort = false
                                loadWithOverviewMode = false
                                textZoom = 105
                                javaScriptCanOpenWindowsAutomatically = false
                                userAgentString = PORTAL_USER_AGENT
                            }

                            setDownloadListener(
                                DownloadListener { url, _, _, _, _ ->
                                    if (url.startsWith("https://")) {
                                        TenderFormatters.downloadOrOpenPdf(ctx, url, selectedPortal.shortLabel)
                                    }
                                }
                            )

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isLoading = newProgress < 100
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    errorMessage = null
                                    isLoading = true
                                    if (!url.isNullOrBlank()) currentUrl = url
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    loadProgress = 100
                                    if (!url.isNullOrBlank()) currentUrl = url
                                    canGoBack = view?.canGoBack() == true
                                    canGoForward = view?.canGoForward() == true
                                    if (errorMessage == null) {
                                        view?.evaluateJavascript(MOBILE_VIEWPORT_SCRIPT, null)
                                    }
                                    if (activeSearchTerm.isNotBlank() && errorMessage == null) {
                                        applyAppFilterToPage(showToast = false)
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        val status = errorResponse?.statusCode ?: return
                                        if (status == 404 && !triedFallbackHome && selectedPortal.homeUrl != selectedPortal.url) {
                                            triedFallbackHome = true
                                            view?.loadUrl(selectedPortal.homeUrl)
                                        }
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    val scheme = uri.scheme?.lowercase().orEmpty()
                                    val host = uri.host?.lowercase().orEmpty()
                                    val fullUrl = uri.toString()

                                    if (scheme != "https") return true

                                    if (fullUrl.endsWith(".pdf", ignoreCase = true) ||
                                        fullUrl.contains("showbidDocument", ignoreCase = true)
                                    ) {
                                        TenderFormatters.downloadOrOpenPdf(ctx, fullUrl, selectedPortal.shortLabel)
                                        return true
                                    }

                                    return if (host.endsWith(".gov.in") || host.endsWith(".nic.in")) {
                                        false
                                    } else {
                                        TenderFormatters.openExternalUrl(ctx, fullUrl)
                                        true
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    handler?.cancel()
                                    isLoading = false
                                    errorMessage = "Security certificate check failed for this portal. Tap Open in Chrome to view safely."
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        if (!triedFallbackHome && selectedPortal.homeUrl != selectedPortal.url) {
                                            triedFallbackHome = true
                                            view?.loadUrl(selectedPortal.homeUrl)
                                            return
                                        }
                                        isLoading = false
                                        val desc = error?.description?.toString().orEmpty()
                                        errorMessage = if (desc.isNotBlank()) {
                                            "Could not load ${selectedPortal.label}: $desc"
                                        } else {
                                            "Could not load ${selectedPortal.label}. Check your internet connection or try Chrome."
                                        }
                                    }
                                }
                            }

                            webViewRef = this
                            lastLoadedPortal = selectedPortal
                            loadUrl(selectedPortal.url)
                        }
                    },
                    update = { _ -> }
                )

                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = UrgentRed,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Portal Load Interrupted",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            errorMessage = null
                                            triedFallbackHome = false
                                            webViewRef?.loadUrl(selectedPortal.url)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Retry")
                                    }
                                    Button(
                                        onClick = { TenderFormatters.openExternalUrl(context, selectedPortal.url) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Open in Chrome")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) LiveGreen else CrispWhite.copy(alpha = 0f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) CrispWhite else CrispWhite.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) CrispWhite else CrispWhite.copy(alpha = 0.85f),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

private fun matchesPortal(sourcePortal: String, selected: LivePortal): Boolean {
    val src = sourcePortal.lowercase(Locale.US)
    return when (selected) {
        LivePortal.GEM -> src.contains("gem")
        LivePortal.CPPP -> src.contains("cppp")
        LivePortal.RAJ_EPROC -> src.contains("eproc rajasthan") || (src.contains("rajasthan") && !src.contains("sppp"))
        LivePortal.RAJ_SPPP -> src.contains("sppp")
        LivePortal.CENTRAL_ETENDERS -> src.contains("central eproc") || src.contains("etender")
    }
}

private fun formatIndianLive(count: Int): String =
    NumberFormat.getIntegerInstance(Locale("en", "IN")).format(count.coerceAtLeast(0))

private fun formatCompactLive(count: Int): String = when {
    count >= 100_000 -> String.format(Locale.US, "%.1fL", count / 100_000.0)
    count >= 10_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> formatIndianLive(count)
}

private fun buildAutoFillFilterScript(
    portal: LivePortal,
    query: String,
    autoSubmit: Boolean
): String {
    val quotedQuery = JSONObject.quote(query)
    val submitFlag = if (autoSubmit) "true" else "false"
    val selectors = when (portal) {
        LivePortal.GEM -> "['#searchBid', 'input[name=\"searchBid\"]', 'input[placeholder*=\"Search\"]']"
        LivePortal.CPPP, LivePortal.RAJ_EPROC, LivePortal.CENTRAL_ETENDERS ->
            "['#Keyword', '#txtKeyword', '#TenderId', 'input[name*=\"keyword\" i]', 'input[name*=\"tender\" i]', 'input[placeholder*=\"keyword\" i]', 'input[placeholder*=\"search\" i]', 'input[type=\"search\"]']"
        LivePortal.RAJ_SPPP ->
            "['input[name*=\"title\" i]', 'input[name*=\"search\" i]', 'input[name*=\"bid\" i]', 'input[placeholder*=\"search\" i]', 'input[type=\"search\"]', 'input[type=\"text\"]']"
    }
    return """
        (function() {
          try {
            var q = $quotedQuery;
            var shouldSubmit = $submitFlag;
            var sels = $selectors;
            var target = null;
            for (var i = 0; i < sels.length; i++) {
              var els = document.querySelectorAll(sels[i]);
              for (var j = 0; j < els.length; j++) {
                var el = els[j];
                if (el && el.offsetParent !== null && !el.disabled && !el.readOnly && (el.type === 'text' || el.type === 'search' || !el.type)) {
                  target = el;
                  break;
                }
              }
              if (target) break;
            }
            if (!target) return 'not_found';
            target.focus();
            target.value = q;
            target.style.border = '2px solid #059669';
            target.dispatchEvent(new Event('input', { bubbles: true }));
            target.dispatchEvent(new Event('change', { bubbles: true }));
            target.scrollIntoView({ behavior: 'smooth', block: 'center' });
            if (shouldSubmit) {
              var btn = document.querySelector('#searchBidRA, .search_btn, button[type="submit"], input[type="submit"]');
              if (btn) {
                setTimeout(function(){ btn.click(); }, 180);
                return 'submitted';
              }
            }
            return 'filled';
          } catch (e) {
            return 'error';
          }
        })();
    """.trimIndent()
}

private val SKIP_LOGIN_TO_ACTIVE_TENDERS_SCRIPT = """
    (function() {
      try {
        var links = Array.prototype.slice.call(document.querySelectorAll('a'));
        var wanted = ['latest active tenders', 'active tenders', 'search active tenders', 'tenders by location', 'latest tenders'];
        for (var w = 0; w < wanted.length; w++) {
          for (var i = 0; i < links.length; i++) {
            var txt = (links[i].innerText || links[i].textContent || '').trim().toLowerCase();
            if (txt.indexOf(wanted[w]) !== -1) {
              links[i].click();
              return 'clicked';
            }
          }
        }
        return 'not_found';
      } catch (e) {
        return 'error';
      }
    })();
""".trimIndent()

private val MOBILE_VIEWPORT_SCRIPT = """
    (function() {
      try {
        var meta = document.querySelector('meta[name="viewport"]');
        if (!meta) {
          meta = document.createElement('meta');
          meta.name = 'viewport';
          document.head && document.head.appendChild(meta);
        }
        if (meta) {
          meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes';
        }
        if (!document.getElementById('ith-mobile-style') && document.head) {
          var style = document.createElement('style');
          style.id = 'ith-mobile-style';
          style.textContent = 'html, body { max-width: 100vw !important; overflow-x: auto !important; -webkit-text-size-adjust: 105%; } table { max-width: 100% !important; display: block !important; overflow-x: auto !important; } img { max-width: 100% !important; height: auto !important; }';
          document.head.appendChild(style);
        }
      } catch (e) {}
    })();
""".trimIndent()

private fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("city_filter", text))
}
