package com.example.data.live

import android.util.Log
import com.example.data.model.Tender
import com.example.util.TenderFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class LivePortal(
    val id: String,
    val label: String,
    val shortLabel: String,
    val url: String,
    val homeUrl: String
) {
    GEM(
        id = "gem",
        label = "GeM Bids",
        shortLabel = "GeM",
        url = "https://bidplus.gem.gov.in/all-bids",
        homeUrl = "https://bidplus.gem.gov.in/all-bids"
    ),
    CPPP(
        id = "cppp",
        label = "CPPP Central",
        shortLabel = "CPPP",
        url = "https://eprocure.gov.in/epublish/app",
        homeUrl = "https://eprocure.gov.in/cppp/"
    ),
    RAJ_EPROC(
        id = "raj_eproc",
        label = "eProc Rajasthan",
        shortLabel = "eProc Raj",
        url = "https://eproc.rajasthan.gov.in/nicgep/app",
        homeUrl = "https://eproc.rajasthan.gov.in/"
    ),
    RAJ_SPPP(
        id = "raj_sppp",
        label = "SPPP Rajasthan",
        shortLabel = "SPPP Raj",
        url = "https://sppp.rajasthan.gov.in/",
        homeUrl = "https://sppp.rajasthan.gov.in/bidsearch.php"
    ),
    CENTRAL_ETENDERS(
        id = "etenders",
        label = "Central eProc",
        shortLabel = "eTenders",
        url = "https://etenders.gov.in/eprocure/app",
        homeUrl = "https://etenders.gov.in/"
    )
}

data class PortalFetchStatus(
    val portal: LivePortal,
    val count: Int,
    val note: String,
    val succeeded: Boolean,
    val totalAvailable: Int = count
)

data class DirectSyncResult(
    val tenders: List<Tender>,
    val statuses: List<PortalFetchStatus>,
    val totalServerCount: Int,
    val syncedAtLabel: String
)

/**
 * Fetches active Indian government tenders directly from the user's device network
 * (Indian mobile/Wi-Fi IP), avoiding datacenter IP blocks seen on cloud CI runners.
 */
object DirectPortalFetcher {
    private const val TAG = "DirectPortalFetcher"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val JUNK_PHRASES = listOf(
        "re-login",
        "click here to",
        "for further information",
        "session expired",
        "access denied",
        "request rejected",
        "enable javascript",
        "captcha"
    )

    private val KNOWN_CITIES: List<Pair<String, String>> = listOf(
        "kotputli" to "rajasthan",
        "behror" to "rajasthan",
        "jaipur" to "rajasthan",
        "alwar" to "rajasthan",
        "jodhpur" to "rajasthan",
        "udaipur" to "rajasthan",
        "kota" to "rajasthan",
        "ajmer" to "rajasthan",
        "bikaner" to "rajasthan",
        "sikar" to "rajasthan",
        "bharatpur" to "rajasthan",
        "bhilwara" to "rajasthan",
        "pali" to "rajasthan",
        "barmer" to "rajasthan",
        "tonk" to "rajasthan",
        "dausa" to "rajasthan",
        "delhi" to "delhi",
        "new delhi" to "delhi",
        "noida" to "uttar pradesh",
        "gurugram" to "haryana",
        "gurgaon" to "haryana",
        "faridabad" to "haryana",
        "mumbai" to "maharashtra",
        "pune" to "maharashtra",
        "nagpur" to "maharashtra",
        "bengaluru" to "karnataka",
        "bangalore" to "karnataka",
        "hyderabad" to "telangana",
        "chennai" to "tamil nadu",
        "kolkata" to "west bengal",
        "ahmedabad" to "gujarat",
        "surat" to "gujarat",
        "lucknow" to "uttar pradesh",
        "kanpur" to "uttar pradesh",
        "varanasi" to "uttar pradesh",
        "bhopal" to "madhya pradesh",
        "indore" to "madhya pradesh",
        "chandigarh" to "chandigarh",
        "patna" to "bihar",
        "dehradun" to "uttarakhand",
        "shimla" to "himachal pradesh",
        "ranchi" to "jharkhand",
        "raipur" to "chhattisgarh",
        "guwahati" to "assam",
        "bhubaneswar" to "odisha"
    )

    suspend fun fetchAll(searchHint: String = ""): DirectSyncResult = withContext(Dispatchers.IO) {
        val cleanHint = searchHint.trim().take(40)
        val gemDeferred = async { fetchGemBidsPages(searchHint = cleanHint, startPage = 1, pageCount = 5) }
        val cpppDeferred = async { fetchCpppCentral() }
        val rajDeferred = async {
            fetchNicgepPortal(
                portal = LivePortal.RAJ_EPROC,
                warmupUrl = "https://eproc.rajasthan.gov.in/nicgep/app",
                activeUrls = listOf(
                    "https://eproc.rajasthan.gov.in/nicgep/app?page=FrontEndLatestActiveTenders&service=page",
                    "https://eproc.rajasthan.gov.in/nicgep/app"
                ),
                defaultState = "rajasthan"
            )
        }
        val spppDeferred = async { fetchSpppRajasthan() }
        val etendersDeferred = async {
            fetchNicgepPortal(
                portal = LivePortal.CENTRAL_ETENDERS,
                warmupUrl = "https://etenders.gov.in/eprocure/app",
                activeUrls = listOf(
                    "https://etenders.gov.in/eprocure/app?page=FrontEndLatestActiveTenders&service=page",
                    "https://etenders.gov.in/eprocure/app"
                ),
                defaultState = "central"
            )
        }

        val results = listOf(
            gemDeferred.await(),
            cpppDeferred.await(),
            rajDeferred.await(),
            spppDeferred.await(),
            etendersDeferred.await()
        )

        val deduped = LinkedHashMap<String, Tender>()
        for ((tenders, _) in results) {
            for (t in tenders) {
                val id = t.effectiveId
                if (id.isNotBlank() && !deduped.containsKey(id)) {
                    deduped[id] = t
                }
            }
        }

        val statuses = results.map { it.second }
        val totalServerCount = statuses.sumOf { maxOf(it.totalAvailable, it.count) }
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)
        DirectSyncResult(
            tenders = deduped.values.toList(),
            statuses = statuses,
            totalServerCount = maxOf(totalServerCount, deduped.size),
            syncedAtLabel = timeFmt.format(Date())
        )
    }

    suspend fun fetchMoreGemBids(
        startPage: Int,
        pageCount: Int = 3,
        searchHint: String = ""
    ): Pair<List<Tender>, PortalFetchStatus> =
        withContext(Dispatchers.IO) {
            fetchGemBidsPages(
                searchHint = searchHint.trim().take(40),
                startPage = startPage.coerceAtLeast(1),
                pageCount = pageCount.coerceIn(1, 5)
            )
        }

    private fun fetchGemBidsPages(
        searchHint: String,
        startPage: Int,
        pageCount: Int
    ): Pair<List<Tender>, PortalFetchStatus> {
        val cookies = mutableMapOf<String, String>()
        return try {
            val warmup = executeGet(
                urlStr = LivePortal.GEM.url,
                cookies = cookies
            )
            if (warmup.code !in 200..299) {
                return emptyList<Tender>() to PortalFetchStatus(
                    portal = LivePortal.GEM,
                    count = 0,
                    note = "HTTP ${warmup.code} — open Live tab",
                    succeeded = false
                )
            }

            val csrf = extractGemCsrf(warmup.body) ?: cookies["csrf_gem_cookie"].orEmpty()
            val deduped = LinkedHashMap<String, Tender>()
            var lastApiCode = 200
            var reportedTotal = 0

            for (page in startPage until (startPage + pageCount)) {
                val payloadObj = JSONObject().apply {
                    put("param", JSONObject().apply {
                        put("searchBid", searchHint)
                        put("searchType", "fullText")
                    })
                    put("filter", JSONObject().apply {
                        put("bidStatusType", "ongoing_bids")
                        put("byType", "all")
                        put("highBidValue", "")
                        put("byEndDate", JSONObject().apply {
                            put("from", "")
                            put("to", "")
                        })
                        put("sort", "Bid-Start-Date-Latest")
                    })
                    put("page", page)
                }

                val formBody = buildString {
                    append("payload=")
                    append(URLEncoder.encode(payloadObj.toString(), "UTF-8"))
                    if (csrf.isNotBlank()) {
                        append("&csrf_bd_gem_nk=")
                        append(URLEncoder.encode(csrf, "UTF-8"))
                    }
                }

                val headers = mutableMapOf(
                    "X-Requested-With" to "XMLHttpRequest",
                    "Referer" to LivePortal.GEM.url,
                    "Origin" to "https://bidplus.gem.gov.in",
                    "Accept" to "application/json, text/javascript, */*; q=0.01"
                )
                if (csrf.isNotBlank()) {
                    headers["csrf_bd_gem_nk"] = csrf
                }

                val apiResp = executePostForm(
                    urlStr = "https://bidplus.gem.gov.in/all-bids-data",
                    body = formBody,
                    cookies = cookies,
                    extraHeaders = headers
                )
                lastApiCode = apiResp.code

                if (apiResp.code !in 200..299 || !apiResp.body.trimStart().startsWith("{")) {
                    break
                }

                val root = JSONObject(apiResp.body)
                val innerResp = root.optJSONObject("response")?.optJSONObject("response")
                if (innerResp != null) {
                    val found = innerResp.optInt("numFound", 0)
                    if (found > reportedTotal) reportedTotal = found
                }
                val docs = innerResp?.optJSONArray("docs")
                    ?: root.optJSONObject("response")?.optJSONArray("docs")
                    ?: JSONArray()

                if (docs.length() == 0) break

                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val bidNumber = firstJsonString(doc, "b_bid_number", "bid_number")
                    val bidId = firstJsonString(doc, "b_id", "id")
                    val categoryName = firstJsonString(doc, "b_category_name", "b_sub_category_name")
                        .ifBlank { "GeM Active Bid" }
                    val deptName = firstJsonString(
                        doc,
                        "ba_official_details_deptName",
                        "ba_official_details_minName",
                        "ministry_name"
                    ).ifBlank { "Government Department (GeM)" }
                    val ministryName = firstJsonString(doc, "ba_official_details_minName")
                    val endDateRaw = firstJsonString(doc, "final_end_date_sort", "b_bid_end_date")
                    val closingIso = normalizeDateToIso(endDateRaw) ?: continue
                    val qty = firstJsonString(doc, "b_total_quantity")
                    val title = buildString {
                        append(categoryName)
                        if (qty.isNotBlank() && qty != "0") {
                            append(" (Qty: ")
                            append(qty)
                            append(")")
                        }
                    }.take(240)
                    if (isJunkText("$title $deptName")) continue

                    val safeId = sanitizeDocId(if (bidNumber.isNotBlank()) bidNumber else "GEM_${bidId.ifBlank { "${page}_$i" }}")
                    val pdfUrl = if (bidId.isNotBlank()) {
                        "https://bidplus.gem.gov.in/showbidDocument/$bidId"
                    } else {
                        LivePortal.GEM.url
                    }

                    val fallbackState = when {
                        ministryName.isNotBlank() && !ministryName.equals("NA", ignoreCase = true) -> {
                            ministryName.replace("Ministry of ", "", ignoreCase = true).take(24).trim().lowercase(Locale.US)
                        }
                        else -> "central"
                    }
                    val (city, state) = inferLocation(
                        text = "$title $deptName $ministryName $searchHint",
                        defaultCity = if (searchHint.isNotBlank()) searchHint.lowercase(Locale.US) else "india",
                        defaultState = if (searchHint.isNotBlank()) {
                            inferLocation(searchHint, "", "central").second
                        } else fallbackState
                    )

                    val estVal = parseDoubleSafe(firstJsonString(doc, "b_bid_value", "ba_bid_value", "estimated_value", "b_estimated_value"))
                        .let { if (it > 0.0) it else TenderFormatters.extractInrAmount(title) }
                    val emdVal = parseDoubleSafe(firstJsonString(doc, "bd_emd_amount", "emd_amount", "b_emd_amount"))
                    deduped[safeId] = Tender(
                        docId = safeId,
                        tenderId = bidNumber.ifBlank { safeId },
                        title = title,
                        department = deptName.take(180),
                        sourcePortal = "GeM",
                        city = city,
                        state = state,
                        category = inferCategory(title),
                        estimatedValue = estVal,
                        emdAmount = emdVal,
                        closingDate = closingIso,
                        pdfUrl = pdfUrl
                    )
                }
            }

            val list = deduped.values.toList()
            if (list.isNotEmpty()) {
                val totalAvail = maxOf(reportedTotal, list.size)
                list to PortalFetchStatus(
                    portal = LivePortal.GEM,
                    count = list.size,
                    totalAvailable = totalAvail,
                    note = "Live from phone",
                    succeeded = true
                )
            } else {
                emptyList<Tender>() to PortalFetchStatus(
                    portal = LivePortal.GEM,
                    count = 0,
                    totalAvailable = 0,
                    note = if (lastApiCode !in 200..299) "HTTP $lastApiCode — open Live tab" else "0 bids — try Any / clear search",
                    succeeded = false
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "GeM direct fetch failed", e)
            emptyList<Tender>() to PortalFetchStatus(
                portal = LivePortal.GEM,
                count = 0,
                totalAvailable = 0,
                note = conciseError(e),
                succeeded = false
            )
        }
    }

    private fun fetchCpppCentral(): Pair<List<Tender>, PortalFetchStatus> {
        val cookies = mutableMapOf<String, String>()
        val candidates = listOf(
            "https://eprocure.gov.in/epublish/app" to "https://eprocure.gov.in/epublish/app?page=FrontEndActiveTenders&service=page",
            "https://eprocure.gov.in/eprocure/app" to "https://eprocure.gov.in/eprocure/app?page=FrontEndLatestActiveTenders&service=page",
            "https://eprocure.gov.in/eprocure/app" to "https://eprocure.gov.in/eprocure/app",
            "https://eprocure.gov.in/epublish/app" to "https://eprocure.gov.in/epublish/app"
        )
        return try {
            var lastCode = 200
            var hadCaptcha = false
            val combined = LinkedHashMap<String, Tender>()
            for ((warmup, target) in candidates) {
                if (target != warmup) {
                    executeGet(warmup, cookies)
                }
                val resp = executeGet(
                    urlStr = target,
                    cookies = cookies,
                    extraHeaders = mapOf("Referer" to warmup)
                )
                lastCode = resp.code
                if (resp.code !in 200..299) continue
                if (looksLikeCaptchaBlock(resp.body)) hadCaptcha = true
                val tenders = parseHtmlTenderTable(
                    html = resp.body,
                    portalName = "CPPP",
                    baseUrl = "https://eprocure.gov.in",
                    fallbackUrl = warmup,
                    defaultState = "central"
                )
                for (t in tenders) {
                    if (!combined.containsKey(t.effectiveId)) {
                        combined[t.effectiveId] = t
                    }
                }
                if (combined.size >= 80) break
            }
            if (combined.isNotEmpty()) {
                val list = combined.values.toList()
                return list to PortalFetchStatus(
                    portal = LivePortal.CPPP,
                    count = list.size,
                    note = "Live from phone",
                    succeeded = true,
                    totalAvailable = list.size
                )
            }
            val note = when {
                hadCaptcha -> "Browser check — tap Live"
                lastCode !in 200..299 -> "HTTP $lastCode — tap Live"
                else -> "JS load — tap Live"
            }
            emptyList<Tender>() to PortalFetchStatus(
                portal = LivePortal.CPPP,
                count = 0,
                note = note,
                succeeded = false,
                totalAvailable = 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "CPPP direct fetch failed", e)
            emptyList<Tender>() to PortalFetchStatus(
                portal = LivePortal.CPPP,
                count = 0,
                note = conciseError(e),
                succeeded = false,
                totalAvailable = 0
            )
        }
    }

    private fun fetchSpppRajasthan(): Pair<List<Tender>, PortalFetchStatus> {
        val cookies = mutableMapOf<String, String>()
        val urls = listOf(
            "https://sppp.rajasthan.gov.in/bidsearch.php",
            "https://sppp.rajasthan.gov.in/bidlist.php",
            "https://sppp.rajasthan.gov.in/"
        )
        return try {
            var lastCode = 200
            var hadCaptcha = false
            for (url in urls) {
                val resp = executeGet(
                    urlStr = url,
                    cookies = cookies,
                    extraHeaders = mapOf("Referer" to "https://sppp.rajasthan.gov.in/")
                )
                lastCode = resp.code
                if (resp.code !in 200..299) continue
                if (looksLikeCaptchaBlock(resp.body)) hadCaptcha = true
                val tenders = parseHtmlTenderTable(
                    html = resp.body,
                    portalName = LivePortal.RAJ_SPPP.label,
                    baseUrl = "https://sppp.rajasthan.gov.in",
                    fallbackUrl = url,
                    defaultState = "rajasthan"
                )
                if (tenders.isNotEmpty()) {
                    return tenders to PortalFetchStatus(
                        portal = LivePortal.RAJ_SPPP,
                        count = tenders.size,
                        note = "Live from phone",
                        succeeded = true,
                        totalAvailable = tenders.size
                    )
                }
            }
            val note = when {
                hadCaptcha -> "Browser check — tap Live"
                lastCode !in 200..299 -> "HTTP $lastCode — tap Live"
                else -> "JS load — tap Live"
            }
            emptyList<Tender>() to PortalFetchStatus(
                portal = LivePortal.RAJ_SPPP,
                count = 0,
                note = note,
                succeeded = false,
                totalAvailable = 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "SPPP direct fetch failed", e)
            emptyList<Tender>() to PortalFetchStatus(
                portal = LivePortal.RAJ_SPPP,
                count = 0,
                note = conciseError(e),
                succeeded = false,
                totalAvailable = 0
            )
        }
    }

    private fun fetchNicgepPortal(
        portal: LivePortal,
        warmupUrl: String,
        activeUrls: List<String>,
        defaultState: String
    ): Pair<List<Tender>, PortalFetchStatus> {
        val cookies = mutableMapOf<String, String>()
        return try {
            executeGet(warmupUrl, cookies)
            var lastCode = 200
            var hadCaptcha = false
            for (url in activeUrls) {
                val resp = executeGet(
                    urlStr = url,
                    cookies = cookies,
                    extraHeaders = mapOf("Referer" to warmupUrl)
                )
                lastCode = resp.code
                if (resp.code !in 200..299) continue
                if (looksLikeCaptchaBlock(resp.body)) hadCaptcha = true
                val baseOrigin = URL(url).let { "${it.protocol}://${it.host}" }
                val tenders = parseHtmlTenderTable(
                    html = resp.body,
                    portalName = portal.label,
                    baseUrl = baseOrigin,
                    fallbackUrl = url,
                    defaultState = defaultState
                )
                if (tenders.isNotEmpty()) {
                    return tenders to PortalFetchStatus(
                        portal = portal,
                        count = tenders.size,
                        note = "Live from phone",
                        succeeded = true,
                        totalAvailable = tenders.size
                    )
                }
            }
            val note = when {
                hadCaptcha -> "Browser check — tap Live"
                lastCode !in 200..299 -> "HTTP $lastCode — tap Live"
                else -> "JS load — tap Live"
            }
            emptyList<Tender>() to PortalFetchStatus(
                portal = portal,
                count = 0,
                note = note,
                succeeded = false,
                totalAvailable = 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "${portal.label} direct fetch failed", e)
            emptyList<Tender>() to PortalFetchStatus(
                portal = portal,
                count = 0,
                note = conciseError(e),
                succeeded = false,
                totalAvailable = 0
            )
        }
    }

    /**
     * Converts read-only DOM table rows extracted by the in-app Chromium WebView
     * into real [Tender] objects (used when a portal relies on JS/cookies/TLS browser checks).
     */
    fun parseExtractedJson(
        portal: LivePortal,
        rawJsonArray: String
    ): List<Tender> {
        val clean = rawJsonArray.trim()
        if (!clean.startsWith("[")) return emptyList()
        val baseOrigin = try {
            URL(portal.url).let { "${it.protocol}://${it.host}" }
        } catch (_: Exception) {
            portal.homeUrl
        }
        val defaultState = if (portal == LivePortal.RAJ_EPROC || portal == LivePortal.RAJ_SPPP) "rajasthan" else "central"
        val portalName = if (portal == LivePortal.CPPP) "CPPP" else portal.label
        val deduped = LinkedHashMap<String, Tender>()
        return try {
            val arr = JSONArray(clean)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val dept = obj.optString("dept").trim().ifBlank { portalName }
                val rawDate = obj.optString("date").trim()
                val refId = obj.optString("refId").trim()
                val rawHref = obj.optString("href").trim()
                if (title.length < 10 || isJunkText("$title $dept")) continue

                val closingIso = normalizeDateToIso(rawDate)
                    ?: normalizeDateToIso(title)
                    ?: continue
                val rawId = refId.ifBlank {
                    "${portalName.uppercase(Locale.US).replace(" ", "")}_${shaShort(title + closingIso)}"
                }
                val safeId = sanitizeDocId(rawId)
                if (deduped.containsKey(safeId)) continue

                val resolvedUrl = resolveUrl(baseOrigin, rawHref, portal.homeUrl)
                val estRaw = obj.optString("estValue").trim()
                val emdRaw = obj.optString("emd").trim()
                val estVal = TenderFormatters.extractInrAmount(estRaw)
                    .let { if (it > 0.0) it else parseDoubleSafe(estRaw).takeIf { v -> v in 100.0..1e13 } ?: 0.0 }
                    .let { if (it > 0.0) it else TenderFormatters.extractInrAmount(title) }
                val emdVal = TenderFormatters.extractInrAmount(emdRaw)
                    .let { if (it > 0.0) it else parseDoubleSafe(emdRaw).takeIf { v -> v in 100.0..1e12 } ?: 0.0 }
                val (city, state) = inferLocation(
                    text = "$title $dept",
                    defaultCity = if (defaultState == "rajasthan") "rajasthan" else "india",
                    defaultState = defaultState
                )
                deduped[safeId] = Tender(
                    docId = safeId,
                    tenderId = rawId.take(64),
                    title = title.take(260),
                    department = dept.take(180),
                    sourcePortal = portalName,
                    city = city,
                    state = state,
                    category = inferCategory(title),
                    estimatedValue = estVal,
                    emdAmount = emdVal,
                    closingDate = closingIso,
                    pdfUrl = resolvedUrl
                )
                if (deduped.size >= 200) break
            }
            deduped.values.toList()
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing extracted DOM JSON for ${portal.label}", e)
            emptyList()
        }
    }

    private fun parseHtmlTenderTable(
        html: String,
        portalName: String,
        baseUrl: String,
        fallbackUrl: String,
        defaultState: String
    ): List<Tender> {
        if (html.length < 200) return emptyList()
        // Match only innermost <tr> blocks so nested layout tables on NIC GePNIC pages don't corrupt rows
        val innerRowRegex = Regex(
            "<tr\\b[^>]*>((?:(?!<tr\\b|<table\\b).)*?)</tr>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val cellRegex = Regex("<td[^>]*>(.*?)</td>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val hrefRegex = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)

        val deduped = LinkedHashMap<String, Tender>()
        for (rowMatch in innerRowRegex.findAll(html)) {
            val rowHtml = rowMatch.groupValues[1]
            val cells = cellRegex.findAll(rowHtml).map { stripHtml(it.groupValues[1]) }.filter { it.isNotBlank() }.toList()
            if (cells.size < 3) continue

            // Prefer closing date (last/latest valid date in row) over published date
            val rowDates = cells.mapNotNull { normalizeDateToIso(it) }
            if (rowDates.isEmpty()) continue
            val closingIso = rowDates.maxOrNull() ?: continue

            val candidateTitle = cells
                .filter { it.length >= 12 && normalizeDateToIso(it) == null }
                .maxByOrNull { it.length }
                ?.replace(Regex("^\\d{1,3}\\.\\s*"), "")
                ?.trim()
                ?: continue

            if (candidateTitle.length < 10 || isJunkText(candidateTitle)) continue

            val refMatch = cells.firstOrNull {
                it != candidateTitle && Regex("[A-Z0-9]{2,}[/_-][A-Z0-9/_-]{3,}").containsMatchIn(it)
            }
            val dept = cells.lastOrNull {
                it != candidateTitle &&
                    it != refMatch &&
                    it.length >= 5 &&
                    normalizeDateToIso(it) == null &&
                    !Regex("^\\d{1,4}\\.?$").matches(it) &&
                    !Regex("^[A-Z0-9/_-]{6,}$").matches(it)
            } ?: if (portalName == "CPPP") "Central Govt Dept (CPPP)" else portalName
            if (isJunkText(dept)) continue
            val rawId = refMatch ?: "${portalName.uppercase(Locale.US).replace(" ", "")}_${shaShort(candidateTitle + closingIso)}"
            val safeId = sanitizeDocId(rawId)
            if (deduped.containsKey(safeId)) continue

            val rawHref = hrefRegex.find(rowHtml)?.groupValues?.getOrNull(1).orEmpty()
            val resolvedUrl = resolveUrl(baseUrl, rawHref, fallbackUrl)
            val rowAmounts = cells.map { TenderFormatters.extractInrAmount(it) }.filter { it > 0.0 }
            val estVal = rowAmounts.maxOrNull() ?: 0.0
            val emdVal = if (rowAmounts.size >= 2) rowAmounts.minOrNull() ?: 0.0 else 0.0
            val (city, state) = inferLocation(
                text = "$candidateTitle $dept",
                defaultCity = if (defaultState == "rajasthan") "rajasthan" else "india",
                defaultState = defaultState
            )

            deduped[safeId] = Tender(
                docId = safeId,
                tenderId = rawId.take(64),
                title = candidateTitle.take(260),
                department = dept.take(180),
                sourcePortal = portalName,
                city = city,
                state = state,
                category = inferCategory(candidateTitle),
                estimatedValue = estVal,
                emdAmount = emdVal,
                closingDate = closingIso,
                pdfUrl = resolvedUrl
            )
            if (deduped.size >= 200) break
        }
        return deduped.values.toList()
    }

    private fun looksLikeCaptchaBlock(html: String): Boolean {
        val lower = html.lowercase(Locale.US)
        return lower.contains("captcha") && !lower.contains("activetender") && !lower.contains("latest tender")
    }

    private data class HttpResponseData(val code: Int, val body: String)

    private fun executeGet(
        urlStr: String,
        cookies: MutableMap<String, String>,
        extraHeaders: Map<String, String> = emptyMap(),
        maxRedirects: Int = 5
    ): HttpResponseData {
        var currentUrl = urlStr
        var redirectsLeft = maxRedirects
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "en-IN,en;q=0.9,hi;q=0.8")
                if (cookies.isNotEmpty()) {
                    setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
                }
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                captureCookies(conn, cookies)
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308) && redirectsLeft > 0) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank()) {
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        if (nextUrl.startsWith("https://")) {
                            currentUrl = nextUrl
                            redirectsLeft--
                            continue
                        }
                    }
                }
                val stream = if (code in 200..399) conn.inputStream else conn.errorStream
                val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
                return HttpResponseData(code, body)
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun executePostForm(
        urlStr: String,
        body: String,
        cookies: MutableMap<String, String>,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponseData {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
            if (cookies.isNotEmpty()) {
                setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            }
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
                writer.flush()
            }
            captureCookies(conn, cookies)
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val respBody = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }.orEmpty()
            HttpResponseData(code, respBody)
        } finally {
            conn.disconnect()
        }
    }

    private fun captureCookies(conn: HttpURLConnection, cookies: MutableMap<String, String>) {
        val setCookies = conn.headerFields["Set-Cookie"] ?: conn.headerFields["set-cookie"] ?: return
        for (raw in setCookies) {
            val firstPair = raw.substringBefore(";").trim()
            val eqIdx = firstPair.indexOf('=')
            if (eqIdx > 0) {
                val name = firstPair.substring(0, eqIdx).trim()
                val value = firstPair.substring(eqIdx + 1).trim()
                if (name.isNotEmpty()) cookies[name] = value
            }
        }
    }

    private fun extractGemCsrf(html: String): String? {
        val patterns = listOf(
            Regex("csrf_bd_gem_nk['\"]?\\s*[:=]\\s*['\"]([a-fA-F0-9]{16,64})['\"]"),
            Regex("name=['\"]csrf_bd_gem_nk['\"]\\s+value=['\"]([a-fA-F0-9]{16,64})['\"]")
        )
        for (p in patterns) {
            val match = p.find(html)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    private fun firstJsonString(obj: JSONObject, vararg keys: String): String {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val value = obj.opt(k)
            when (value) {
                is JSONArray -> {
                    val first = value.optString(0).trim()
                    if (first.isNotBlank() && first != "null") return first
                }
                is String -> {
                    val clean = value.trim()
                    if (clean.isNotBlank() && clean != "null") return clean
                }
                else -> {
                    val str = value?.toString()?.trim().orEmpty()
                    if (str.isNotBlank() && str != "null") return str
                }
            }
        }
        return ""
    }

    private fun normalizeDateToIso(raw: String): String? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val isoRegex = Regex("(\\d{4}-\\d{2}-\\d{2})")
        isoRegex.find(cleaned)?.let { return it.groupValues[1] }

        val dmyAlphaRegex = Regex("(\\d{1,2}[-/ ](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[-/ ]\\d{2,4})", RegexOption.IGNORE_CASE)
        dmyAlphaRegex.find(cleaned)?.let { match ->
            val candidate = match.groupValues[1].replace('/', '-').replace(' ', '-')
            val patterns = listOf("d-MMM-yyyy", "d-MMMM-yyyy", "d-MMM-yy")
            for (pat in patterns) {
                try {
                    val inFmt = SimpleDateFormat(pat, Locale.US).apply {
                        isLenient = false
                        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                    }
                    val parsed = inFmt.parse(candidate) ?: continue
                    val outFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    return outFmt.format(parsed)
                } catch (_: Exception) {
                    // try next pattern
                }
            }
        }

        val dmyNumRegex = Regex("(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4})")
        dmyNumRegex.find(cleaned)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val y = m.groupValues[3].toIntOrNull() ?: return null
            if (d in 1..31 && mo in 1..12 && y in 2024..2035) {
                return String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
            }
        }
        return null
    }

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun resolveUrl(baseUrl: String, href: String, fallback: String): String {
        val h = href.trim()
        if (h.isEmpty() || h.startsWith("javascript:", ignoreCase = true) || h == "#") return fallback
        val candidate = when {
            h.startsWith("https://") -> h
            h.startsWith("http://") -> return fallback
            else -> try {
                URL(URL(baseUrl), h).toString().takeIf { it.startsWith("https://") } ?: return fallback
            } catch (_: Exception) {
                return fallback
            }
        }
        // NIC session-bound links expire immediately outside the original browser session
        return if (TenderFormatters.isSessionBoundPortalUrl(candidate)) fallback else candidate
    }

    private fun inferLocation(text: String, defaultCity: String, defaultState: String): Pair<String, String> {
        val lower = text.lowercase(Locale.US)
        for ((city, state) in KNOWN_CITIES) {
            if (lower.contains(city)) return city to state
        }
        return defaultCity to defaultState
    }

    private fun inferCategory(title: String): String {
        val lower = title.lowercase(Locale.US)
        return when {
            lower.contains("transport") || lower.contains("freight") || lower.contains("logistics") ||
                lower.contains("food grain") || lower.contains("vehicle") -> "Transport"
            lower.contains("solar") || lower.contains("electric") || lower.contains("transformer") ||
                lower.contains("cable") || lower.contains("led") -> "Electrical"
            lower.contains("medical") || lower.contains("hospital") || lower.contains("medicine") ||
                lower.contains("drug") || lower.contains("diagnostic") || lower.contains("pharma") -> "Medical"
            lower.contains("computer") || lower.contains("laptop") || lower.contains("printer") ||
                lower.contains("software") || lower.contains("cctv") || lower.contains("network") -> "IT & Tech"
            lower.contains("road") || lower.contains("civil") || lower.contains("building") ||
                lower.contains("repair") || lower.contains("construction") || lower.contains("water") ||
                lower.contains("pipeline") || lower.contains("bridge") -> "Civil Works"
            lower.contains("service") || lower.contains("manpower") || lower.contains("security") ||
                lower.contains("housekeeping") || lower.contains("hiring") || lower.contains("maintenance") ||
                lower.contains("consultancy") -> "Services"
            else -> "Supply"
        }
    }

    private fun isJunkText(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        return JUNK_PHRASES.any { lower.contains(it) }
    }

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').take(80).ifBlank { "TENDER_${shaShort(raw)}" }

    private fun parseDoubleSafe(raw: String): Double =
        raw.replace(Regex("[^0-9.]"), "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    private fun shaShort(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.take(5).joinToString("") { String.format(Locale.US, "%02X", it) }
    }

    private fun conciseError(e: Exception): String {
        val msg = e.message.orEmpty().lowercase(Locale.US)
        return when {
            msg.contains("timed out") || msg.contains("timeout") -> "Timeout — open Live tab"
            msg.contains("unable to resolve host") -> "No internet / DNS"
            msg.contains("ssl") || msg.contains("cert") -> "SSL check — open Live tab"
            else -> "Blocked — open Live tab"
        }
    }
}
