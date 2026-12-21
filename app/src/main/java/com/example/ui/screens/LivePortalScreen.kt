package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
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
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.live.DirectPortalFetcher
import com.example.data.live.LivePortal
import com.example.data.model.Tender
import com.example.data.model.TenderDataSource
import com.example.data.model.TenderFilters
import com.example.ui.TendersUiState
import com.example.ui.components.TenderCard
import com.example.ui.components.TenderDetailSheet
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.LiveGreenBg
import com.example.ui.theme.LiveGreenBright
import com.example.ui.theme.UrgentRed
import com.example.util.TenderFormatters
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale

private enum class LiveViewMode { CARDS, WEBSITE }
private enum class ExtractState { IDLE, SCANNING, CAPTCHA, EMPTY }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePortalScreen(
    selectedPortal: LivePortal,
    uiState: TendersUiState,
    onSelectPortal: (LivePortal) -> Unit,
    onToggleSave: (Tender) -> Unit,
    onSyncLivePhone: () -> Unit,
    onLoadMoreLive: () -> Unit,
    onExtractedTenders: (LivePortal, List<Tender>, String) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val appFilters = uiState.filters

    // Default to native no-login Tender Cards just like the Tenders tab
    var viewMode by rememberSaveable { mutableStateOf(LiveViewMode.CARDS) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var currentUrl by remember(selectedPortal) { mutableStateOf(selectedPortal.url) }
    var errorMessage by remember(selectedPortal) { mutableStateOf<String?>(null) }
    var lastLoadedPortal by remember { mutableStateOf<LivePortal?>(null) }
    var triedFallbackHome by remember(selectedPortal) { mutableStateOf(false) }
    var triedAutoSkipLogin by remember(selectedPortal) { mutableStateOf(false) }
    var appliedFilterStatus by remember(selectedPortal) { mutableStateOf<String?>(null) }
    var triedSessionRecovery by remember(selectedPortal) { mutableStateOf(false) }
    var extractState by remember(selectedPortal) { mutableStateOf(ExtractState.IDLE) }
    var detailTender by remember { mutableStateOf<Tender?>(null) }

    val portalStatus = remember(uiState.portalStatuses, selectedPortal) {
        uiState.portalStatuses.firstOrNull { it.portal == selectedPortal }
    }

    // All real live cards loaded for the selected portal (ignores search query so we never hide real results silently)
    val allPortalCards = remember(uiState.allTenders, uiState.dataSource, selectedPortal) {
        if (!uiState.dataSource.isLive) emptyList()
        else uiState.allTenders.filter { matchesPortal(it.sourcePortal, selectedPortal) }
    }

    val activeSearchTerm = remember(appFilters) {
        appFilters.searchQuery.trim().ifBlank {
            if (appFilters.selectedState != TenderFilters.ALL_OPTION) appFilters.selectedState else ""
        }
    }

    val filteredPortalCards = remember(allPortalCards, appFilters) {
        val query = appFilters.searchQuery.trim().lowercase(Locale.US)
        val byQuery = if (query.isEmpty()) allPortalCards else allPortalCards.filter { t ->
            t.city.lowercase(Locale.US).contains(query) ||
                t.state.lowercase(Locale.US).contains(query) ||
                t.title.lowercase(Locale.US).contains(query) ||
                t.department.lowercase(Locale.US).contains(query) ||
                t.effectiveId.lowercase(Locale.US).contains(query)
        }
        if (appFilters.maxValueInr == null) byQuery else byQuery.filter { t ->
            t.estimatedValue <= 0.0 || t.estimatedValue <= appFilters.maxValueInr
        }
    }

    // When a non-GeM portal has real cards but the active keyword matched 0, show all loaded cards with a clear notice
    val showingUnfilteredFallback = activeSearchTerm.isNotBlank() &&
        filteredPortalCards.isEmpty() &&
        allPortalCards.isNotEmpty()
    val displayedCards = if (showingUnfilteredFallback) allPortalCards else filteredPortalCards

    val hasAnyFilter = activeSearchTerm.isNotBlank() ||
        appFilters.maxValueInr != null ||
        appFilters.selectedCategory != TenderFilters.ALL_OPTION

    val filterSummaryText = remember(appFilters, activeSearchTerm) {
        buildList {
            if (activeSearchTerm.isNotBlank()) add(activeSearchTerm.take(18))
            appFilters.maxValueInr?.let { add("≤ ${TenderFormatters.formatInrCompact(it)}") }
            if (appFilters.selectedCategory != TenderFilters.ALL_OPTION) add(appFilters.selectedCategory)
        }.joinToString(" • ")
    }

    fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            JSONObject("{\"v\":$raw}").optString("v", "")
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    fun runDomExtractor(portal: LivePortal, wv: WebView, attempt: Int = 0) {
        wv.evaluateJavascript(EXTRACT_PORTAL_TENDERS_SCRIPT) { rawResult ->
            val decoded = decodeJsString(rawResult)
            if (decoded.isBlank()) {
                if (attempt == 0) extractState = ExtractState.EMPTY
                return@evaluateJavascript
            }
            try {
                val obj = JSONObject(decoded)
                val status = obj.optString("status")
                val items = obj.optJSONArray("items")?.toString().orEmpty()
                if (status == "ok" && items.startsWith("[")) {
                    val parsed = DirectPortalFetcher.parseExtractedJson(portal, items)
                    if (parsed.isNotEmpty()) {
                        extractState = ExtractState.IDLE
                        onExtractedTenders(portal, parsed, "Live via browser")
                        return@evaluateJavascript
                    }
                }
                if (attempt == 0 && status != "captcha") {
                    // Retry once after JS tables settle on SPPP / NIC portals
                    mainHandler.postDelayed({
                        if (webViewRef === wv && lastLoadedPortal == portal) {
                            runDomExtractor(portal, wv, attempt = 1)
                        }
                    }, 1200L)
                    return@evaluateJavascript
                }
                // Try clicking public Active Tenders link once silently if homepage landed on a portal shell
                if (!triedAutoSkipLogin && portal != LivePortal.GEM && status != "captcha") {
                    triedAutoSkipLogin = true
                    wv.evaluateJavascript(SKIP_LOGIN_TO_ACTIVE_TENDERS_SCRIPT) { skipRaw ->
                        if (skipRaw?.trim('"') != "clicked") {
                            extractState = ExtractState.EMPTY
                        }
                    }
                    return@evaluateJavascript
                }
                if (status == "empty" && !triedFallbackHome && portal.homeUrl != portal.url) {
                    triedFallbackHome = true
                    wv.loadUrl(portal.homeUrl)
                    return@evaluateJavascript
                }
                extractState = if (status == "captcha") ExtractState.CAPTCHA else ExtractState.EMPTY
            } catch (_: Exception) {
                extractState = ExtractState.EMPTY
            }
        }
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
                    if (showToast) {
                        copyTextToClipboard(context, term)
                        appliedFilterStatus = "Copied \"$term\" (paste in portal search)"
                        Toast.makeText(context, "Copied \"$term\" — paste into this portal's search box", Toast.LENGTH_SHORT).show()
                    } else {
                        appliedFilterStatus = "Tap Apply to copy \"$term\" for search"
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

    // Hard timeout so eProc Raj / SPPP Raj / eTenders never spin forever
    LaunchedEffect(selectedPortal, extractState) {
        if (extractState == ExtractState.SCANNING) {
            delay(10_000L)
            if (extractState == ExtractState.SCANNING) {
                isLoading = false
                extractState = ExtractState.EMPTY
            }
        }
    }

    // Automatically load the selected portal in the real Chromium WebView whenever:
    //  - the user switches to Website View, OR
    //  - a non-GeM portal has 0 direct HTTP cards (so Chromium extracts real table rows in the background!)
    LaunchedEffect(selectedPortal, webViewRef, viewMode, allPortalCards.size, uiState.isDirectSyncing) {
        val wv = webViewRef ?: return@LaunchedEffect
        val needsBgExtract = selectedPortal != LivePortal.GEM &&
            allPortalCards.isEmpty() &&
            !uiState.isDirectSyncing &&
            extractState != ExtractState.CAPTCHA &&
            extractState != ExtractState.EMPTY
        val shouldLoad = (viewMode == LiveViewMode.WEBSITE || needsBgExtract) &&
            lastLoadedPortal != selectedPortal
        if (shouldLoad) {
            errorMessage = null
            appliedFilterStatus = null
            triedFallbackHome = false
            triedAutoSkipLogin = false
            if (selectedPortal != LivePortal.GEM && allPortalCards.isEmpty()) {
                extractState = ExtractState.SCANNING
            }
            isLoading = true
            loadProgress = 10
            lastLoadedPortal = selectedPortal
            currentUrl = selectedPortal.url
            wv.loadUrl(selectedPortal.url)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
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
                        if (viewMode == LiveViewMode.CARDS) {
                            if (selectedPortal == LivePortal.GEM) {
                                onSyncLivePhone()
                            } else {
                                errorMessage = null
                                triedFallbackHome = false
                                triedAutoSkipLogin = false
                                extractState = ExtractState.SCANNING
                                lastLoadedPortal = selectedPortal
                                webViewRef?.loadUrl(selectedPortal.url)
                            }
                        } else {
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

        // Website-mode toolbar (hidden in Cards View)
        if (viewMode == LiveViewMode.WEBSITE) {
            if (hasAnyFilter) {
                Surface(color = LiveGreenBg, modifier = Modifier.fillMaxWidth()) {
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
                            Text("Apply", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }

            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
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
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Previous page", Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward,
                        modifier = Modifier.testTag("live_web_forward")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Next page", Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = {
                            errorMessage = null
                            triedFallbackHome = false
                            webViewRef?.loadUrl(selectedPortal.url)
                        },
                        modifier = Modifier.testTag("live_web_home")
                    ) {
                        Icon(Icons.Rounded.Home, "Portal home", Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { TenderFormatters.openExternalUrl(context, currentUrl.ifBlank { selectedPortal.url }) },
                        modifier = Modifier.testTag("live_open_external_browser")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in Chrome", Modifier.size(20.dp))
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
                                maxLines = 1,
                                softWrap = false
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
                            Icon(Icons.Rounded.ContentCopy, "Copy city filter", Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(activeSearchTerm.take(10), style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
        }

        // Single always-mounted WebView layer shared between background extraction and Website View
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (viewMode == LiveViewMode.WEBSITE) 1f else 0f),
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
                                if (view != null && errorMessage == null) {
                                    val activePortal = lastLoadedPortal ?: selectedPortal
                                    view.evaluateJavascript(MOBILE_VIEWPORT_SCRIPT, null)
                                    view.evaluateJavascript(DETECT_SESSION_EXPIRED_SCRIPT) { raw ->
                                        val state = raw?.trim('"').orEmpty()
                                        if ((state == "expired" || state == "recovered") && !triedSessionRecovery) {
                                            triedSessionRecovery = true
                                            if (state == "expired") {
                                                view.loadUrl(activePortal.homeUrl)
                                            }
                                            return@evaluateJavascript
                                        }
                                        if (activePortal != LivePortal.GEM) {
                                            runDomExtractor(activePortal, view, attempt = 0)
                                        }
                                        if (viewMode == LiveViewMode.WEBSITE && activeSearchTerm.isNotBlank()) {
                                            applyAppFilterToPage(showToast = false)
                                        }
                                    }
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val status = errorResponse?.statusCode ?: return
                                    val activePortal = lastLoadedPortal ?: selectedPortal
                                    if (status >= 400) {
                                        if (!triedFallbackHome && activePortal.homeUrl != activePortal.url) {
                                            triedFallbackHome = true
                                            view?.loadUrl(activePortal.homeUrl)
                                        } else {
                                            isLoading = false
                                            extractState = ExtractState.EMPTY
                                        }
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
                                extractState = ExtractState.EMPTY
                                errorMessage = "Security certificate check failed for this portal. Tap Open in Chrome to view safely."
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val activePortal = lastLoadedPortal ?: selectedPortal
                                    if (!triedFallbackHome && activePortal.homeUrl != activePortal.url) {
                                        triedFallbackHome = true
                                        view?.loadUrl(activePortal.homeUrl)
                                        return
                                    }
                                    isLoading = false
                                    extractState = ExtractState.EMPTY
                                    val desc = error?.description?.toString().orEmpty()
                                    errorMessage = if (desc.isNotBlank()) {
                                        "Could not load ${activePortal.label}: $desc"
                                    } else {
                                        "Could not load ${activePortal.label}. Check your internet connection or try Chrome."
                                    }
                                }
                            }
                        }

                        webViewRef = this
                        if (selectedPortal != LivePortal.GEM && allPortalCards.isEmpty()) {
                            extractState = ExtractState.SCANNING
                            lastLoadedPortal = selectedPortal
                            loadUrl(selectedPortal.url)
                        }
                    }
                },
                update = { _ -> }
            )

            // Cards View overlay (opaque surface sitting cleanly over the background extractor WebView)
            if (viewMode == LiveViewMode.CARDS) {
                val isScanningNow = uiState.isDirectSyncing ||
                    (selectedPortal != LivePortal.GEM && allPortalCards.isEmpty() && extractState == ExtractState.SCANNING)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .testTag("live_cards_list"),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isScanningNow) {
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
                                        text = if (selectedPortal == LivePortal.GEM) {
                                            "Fetching live GeM bids without login…"
                                        } else {
                                            "Loading live ${selectedPortal.label} tenders without login…"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Helpful search clarity banner when Kotputli/keyword narrows GeM or returns 0 on other portals
                    if (activeSearchTerm.isNotBlank() && allPortalCards.isNotEmpty() && !isScanningNow) {
                        item(key = "live_search_hint_banner") {
                            Surface(
                                color = LiveGreenBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = LiveGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val bannerText = when {
                                        showingUnfilteredFallback ->
                                            "0 matched \"$activeSearchTerm\" — showing all ${allPortalCards.size} live ${selectedPortal.shortLabel} tenders."
                                        selectedPortal == LivePortal.GEM ->
                                            "GeM currently has ${filteredPortalCards.size} live bid${if (filteredPortalCards.size == 1) "" else "s"} matching \"$activeSearchTerm\"."
                                        else ->
                                            "Showing ${filteredPortalCards.size} ${selectedPortal.shortLabel} match${if (filteredPortalCards.size == 1) "" else "es"} for \"$activeSearchTerm\"."
                                    }
                                    Text(
                                        text = bannerText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiveGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    TextButton(
                                        onClick = {
                                            if (selectedPortal == LivePortal.GEM) {
                                                onClearSearch()
                                            } else {
                                                viewMode = LiveViewMode.WEBSITE
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("live_hint_action_button")
                                    ) {
                                        Text(
                                            text = if (selectedPortal == LivePortal.GEM) "All GeM" else "Search Site",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = LiveGreen,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (displayedCards.isEmpty() && !isScanningNow) {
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
                                    val reason = when {
                                        activeSearchTerm.isNotBlank() && selectedPortal == LivePortal.GEM ->
                                            "No active GeM bids matched \"$activeSearchTerm\" right now. Tap All GeM Bids to browse thousands of live tenders."
                                        extractState == ExtractState.CAPTCHA ->
                                            "${selectedPortal.label} is showing a captcha check on its site. No login is needed — tap Open Site to view live tenders (cards auto-sync once opened)."
                                        else ->
                                            "${selectedPortal.label} did not expose a direct card table yet. Tap Retry or Open Site to browse active tenders in mobile view with no login."
                                    }
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                if (activeSearchTerm.isNotBlank() && selectedPortal == LivePortal.GEM) {
                                                    onClearSearch()
                                                } else if (selectedPortal == LivePortal.GEM) {
                                                    onSyncLivePhone()
                                                } else {
                                                    triedFallbackHome = false
                                                    triedAutoSkipLogin = false
                                                    extractState = ExtractState.SCANNING
                                                    lastLoadedPortal = selectedPortal
                                                    webViewRef?.loadUrl(selectedPortal.url)
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("live_cards_retry_button")
                                        ) {
                                            Text(
                                                text = if (activeSearchTerm.isNotBlank() && selectedPortal == LivePortal.GEM) "All GeM" else "Retry",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Button(
                                            onClick = { viewMode = LiveViewMode.WEBSITE },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("live_cards_open_website_button")
                                        ) {
                                            Text(
                                                text = "Open Site",
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (displayedCards.isNotEmpty()) {
                        item(key = "portal_cards_summary") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val totalAvailable = maxOf(portalStatus?.totalAvailable ?: displayedCards.size, displayedCards.size)
                                val countText = if (totalAvailable > displayedCards.size) {
                                    "Showing ${formatIndianLive(displayedCards.size)} of ${formatIndianLive(totalAvailable)}"
                                } else {
                                    "${formatIndianLive(displayedCards.size)} Live Tenders"
                                }
                                Text(
                                    text = "${selectedPortal.shortLabel} • $countText",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "No login",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiveGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        items(items = displayedCards, key = { it.effectiveId }) { tender ->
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
            }

            // Website View error state overlay
            if (viewMode == LiveViewMode.WEBSITE && errorMessage != null) {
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
                            Icon(Icons.Rounded.WifiOff, null, tint = UrgentRed, modifier = Modifier.size(40.dp))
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        errorMessage = null
                                        triedFallbackHome = false
                                        webViewRef?.loadUrl(selectedPortal.url)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Retry", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { TenderFormatters.openExternalUrl(context, selectedPortal.url) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Chrome", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detailTender?.let { active ->
        TenderDetailSheet(
            tender = active,
            isSaved = uiState.savedIds.contains(active.effectiveId),
            onDismiss = { detailTender = null },
            onToggleSave = { onToggleSave(active) },
            onOpenOnPortal = { portal ->
                onSelectPortal(portal)
                viewMode = LiveViewMode.WEBSITE
            }
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: ImageVector,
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
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
