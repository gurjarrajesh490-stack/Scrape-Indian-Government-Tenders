package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.live.DirectPortalFetcher
import com.example.data.live.PortalFetchStatus
import com.example.data.local.GuestBookmarksStore
import com.example.data.model.ClosingWindow
import com.example.data.model.SampleTenders
import com.example.data.model.SavedTender
import com.example.data.model.SortOption
import com.example.data.model.Tender
import com.example.data.model.TenderDataSource
import com.example.data.model.TenderFilters
import com.example.data.repository.TenderRepository
import com.example.util.TenderFormatters
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TendersUiState(
    val isLoading: Boolean = true,
    val dataSource: TenderDataSource = TenderDataSource.FallbackSample,
    val allTenders: List<Tender> = emptyList(),
    val filteredTenders: List<Tender> = emptyList(),
    val savedTenders: List<Tender> = emptyList(),
    val savedIds: Set<String> = emptySet(),
    val guestSavedCount: Int = 0,
    val filters: TenderFilters = TenderFilters(),
    val availableStates: List<String> = listOf(TenderFilters.ALL_OPTION),
    val availablePortals: List<String> = listOf(TenderFilters.ALL_OPTION),
    val availableCategories: List<String> = listOf(TenderFilters.ALL_OPTION),
    val totalActiveCount: Int = 0,
    val totalServerAvailable: Int = 0,
    val matchingCount: Int = 0,
    val closingSoonCount: Int = 0,
    val isDirectSyncing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val gemPagesLoaded: Int = 0,
    val portalStatuses: List<PortalFetchStatus> = emptyList(),
    val lastDirectSyncLabel: String? = null,
    val errorBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class TenderViewModel(
    private val repository: TenderRepository,
    private val guestBookmarksStore: GuestBookmarksStore
) : ViewModel() {

    private val _currentUserId = MutableStateFlow<String?>(null)
    private val _filters = MutableStateFlow(TenderFilters())
    private val _refreshTick = MutableStateFlow(0)
    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage = _snackbarMessage.asSharedFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private data class DirectSyncState(
        val tenders: List<Tender> = emptyList(),
        val statuses: List<PortalFetchStatus> = emptyList(),
        val totalServerAvailable: Int = 0,
        val isSyncing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val gemPagesLoaded: Int = 0,
        val lastSyncedLabel: String? = null
    )

    private val _directSyncState = MutableStateFlow(DirectSyncState())
    private var autoDirectSyncTriggered = false

    private val sampleFallback = SampleTenders.build()

    init {
        viewModelScope.launch {
            guestBookmarksStore.maxTenderValueLimit.collect { savedMax ->
                _filters.update { current ->
                    if (current.maxValueInr == savedMax) current
                    else current.copy(maxValueInr = savedMax)
                }
            }
        }
    }

    fun setAuthenticatedUser(uid: String?) {
        _currentUserId.value = uid?.takeIf { it.isNotBlank() }
    }

    private data class CatalogSnapshot(
        val tenders: List<Tender>,
        val dataSource: TenderDataSource,
        val isLoading: Boolean,
        val errorMessage: String?
    )

    private val catalogFlow: StateFlow<CatalogSnapshot> = _refreshTick
        .flatMapLatest {
            repository.observeTenders()
                .map { remoteTenders ->
                    val validTenders = remoteTenders.filterNot { isJunkTender(it) }
                    if (validTenders.isEmpty()) {
                        if (!autoDirectSyncTriggered) {
                            autoDirectSyncTriggered = true
                            syncLiveFromPhone(silent = true)
                        }
                        CatalogSnapshot(
                            tenders = emptyList(),
                            dataSource = TenderDataSource.FallbackSample,
                            isLoading = false,
                            errorMessage = null
                        )
                    } else {
                        CatalogSnapshot(
                            tenders = validTenders,
                            dataSource = TenderDataSource.FirestoreLive,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Unable to stream live tenders; using fallback sample data", rootError)
                    if (!autoDirectSyncTriggered) {
                        autoDirectSyncTriggered = true
                        syncLiveFromPhone(silent = true)
                    }
                    emit(
                        CatalogSnapshot(
                            tenders = emptyList(),
                            dataSource = TenderDataSource.FallbackSample,
                            isLoading = false,
                            errorMessage = "Cloud feed unavailable — syncing directly from your phone network."
                        )
                    )
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CatalogSnapshot(
                tenders = emptyList(),
                dataSource = TenderDataSource.FallbackSample,
                isLoading = true,
                errorMessage = null
            )
        )

    private val cloudBookmarksFlow: StateFlow<List<SavedTender>> = _currentUserId
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeSavedTenders(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing saved tenders", rootError)
                        _errorBanner.value = rootError.message ?: "Failed to sync saved tenders."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val guestIdsFlow: StateFlow<Set<String>> = guestBookmarksStore.savedTenderIds
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    private data class CatalogCombined(
        val tenders: List<Tender>,
        val dataSource: TenderDataSource,
        val isLoading: Boolean,
        val errorMessage: String?,
        val directSync: DirectSyncState
    )

    private val effectiveCatalogFlow = combine(
        catalogFlow,
        _directSyncState
    ) { cloud, direct ->
        val mergedMap = LinkedHashMap<String, Tender>()
        for (t in direct.tenders) {
            if (!isJunkTender(t) && t.effectiveId.isNotBlank()) {
                mergedMap[t.effectiveId] = t
            }
        }
        for (t in cloud.tenders) {
            if (!isJunkTender(t) && t.effectiveId.isNotBlank()) {
                mergedMap[t.effectiveId] = t
            }
        }
        val merged = mergedMap.values.toList()
        val effectiveSource = when {
            cloud.dataSource == TenderDataSource.FirestoreLive && cloud.tenders.isNotEmpty() ->
                TenderDataSource.FirestoreLive
            direct.tenders.isNotEmpty() ->
                TenderDataSource.DeviceLive
            else ->
                TenderDataSource.FallbackSample
        }
        CatalogCombined(
            tenders = if (merged.isNotEmpty()) merged else sampleFallback,
            dataSource = effectiveSource,
            isLoading = cloud.isLoading,
            errorMessage = if (effectiveSource == TenderDataSource.DeviceLive) null else cloud.errorMessage,
            directSync = direct
        )
    }

    val uiState: StateFlow<TendersUiState> = combine(
        effectiveCatalogFlow,
        cloudBookmarksFlow,
        guestIdsFlow,
        _filters,
        _currentUserId
    ) { catalog, cloudBookmarks, guestIds, filters, uid ->
        val tenders = catalog.tenders
        val isSignedIn = !uid.isNullOrBlank()

        val savedIds = if (isSignedIn) {
            cloudBookmarks.map { it.tenderId.ifBlank { it.docId } }.toSet()
        } else {
            guestIds
        }

        val savedTenders = if (isSignedIn) {
            cloudBookmarks.map { it.toTender() }
                .sortedBy { TenderFormatters.daysUntilClosing(it.closingDate) ?: Int.MAX_VALUE }
        } else {
            tenders.filter { guestIds.contains(it.effectiveId) }
                .sortedBy { TenderFormatters.daysUntilClosing(it.closingDate) ?: Int.MAX_VALUE }
        }

        val states = buildOptions(tenders.map { TenderFormatters.toTitleCase(it.state) })
        val portals = buildOptions(tenders.map { it.sourcePortal.trim() })
        val categories = buildOptions(tenders.map { it.category.trim() })

        val filtered = applyFiltersAndSort(tenders, filters)

        val totalActive = tenders.count {
            val days = TenderFormatters.daysUntilClosing(it.closingDate)
            days == null || days >= 0
        }
        val closingSoon = filtered.count {
            val days = TenderFormatters.daysUntilClosing(it.closingDate)
            days != null && days in 0..3
        }

        TendersUiState(
            isLoading = catalog.isLoading,
            dataSource = catalog.dataSource,
            allTenders = tenders,
            filteredTenders = filtered,
            savedTenders = savedTenders,
            savedIds = savedIds,
            guestSavedCount = guestIds.size,
            filters = filters,
            availableStates = states,
            availablePortals = portals,
            availableCategories = categories,
            totalActiveCount = if (catalog.dataSource == TenderDataSource.DeviceLive && catalog.directSync.totalServerAvailable > totalActive) {
                catalog.directSync.totalServerAvailable
            } else totalActive,
            totalServerAvailable = catalog.directSync.totalServerAvailable,
            matchingCount = filtered.size,
            closingSoonCount = closingSoon,
            isDirectSyncing = catalog.directSync.isSyncing,
            isLoadingMore = catalog.directSync.isLoadingMore,
            gemPagesLoaded = catalog.directSync.gemPagesLoaded,
            portalStatuses = catalog.directSync.statuses,
            lastDirectSyncLabel = catalog.directSync.lastSyncedLabel,
            errorBanner = catalog.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TendersUiState(isLoading = true)
    )

    fun updateSearchQuery(query: String) {
        _filters.update { it.copy(searchQuery = query) }
    }

    fun selectQuickCity(city: String) {
        val current = _filters.value.searchQuery.trim()
        val next = if (current.equals(city, ignoreCase = true)) "" else city
        _filters.update { it.copy(searchQuery = next) }
        syncLiveFromPhone(silent = false, force = true)
    }

    fun updateFilters(transform: (TenderFilters) -> TenderFilters) {
        val previousMax = _filters.value.maxValueInr
        _filters.update(transform)
        val updatedMax = _filters.value.maxValueInr
        if (updatedMax != previousMax) {
            viewModelScope.launch {
                guestBookmarksStore.setMaxTenderValueLimit(updatedMax)
            }
        }
    }

    fun setMaxValueLimit(valueInr: Double?) {
        _filters.update { it.copy(maxValueInr = valueInr) }
        viewModelScope.launch {
            guestBookmarksStore.setMaxTenderValueLimit(valueInr)
        }
    }

    fun clearSearchAndFilters() {
        val hadQuery = _filters.value.searchQuery.isNotBlank()
        _filters.value = TenderFilters()
        viewModelScope.launch {
            guestBookmarksStore.setMaxTenderValueLimit(null)
        }
        if (hadQuery) {
            syncLiveFromPhone(silent = true, force = true)
        }
    }

    fun refreshTenders() {
        _refreshTick.update { it + 1 }
        syncLiveFromPhone(silent = false, force = true)
    }

    fun syncLiveFromPhone(silent: Boolean = false, force: Boolean = false) {
        if (_directSyncState.value.isSyncing && !force) return
        val hint = _filters.value.searchQuery.trim()
        _directSyncState.update { it.copy(isSyncing = true, isLoadingMore = false) }
        viewModelScope.launch {
            val result = try {
                DirectPortalFetcher.fetchAll(searchHint = hint)
            } catch (e: Exception) {
                Log.w(TAG, "Direct phone sync failed", e)
                _directSyncState.update { it.copy(isSyncing = false) }
                if (!silent) {
                    _snackbarMessage.tryEmit("Direct sync failed — open Live tab to browse portals directly.")
                }
                return@launch
            }
            val prevTenders = _directSyncState.value.tenders
            val prevStatuses = _directSyncState.value.statuses
            val freshByPortal = result.statuses.associate { it.portal to it.count }
            val preservedTenders = prevTenders.filter { t ->
                val portal = detectPortal(t.sourcePortal) ?: return@filter false
                portal != com.example.data.live.LivePortal.GEM && (freshByPortal[portal] ?: 0) == 0
            }
            val mergedMap = LinkedHashMap<String, Tender>()
            for (t in result.tenders) mergedMap[t.effectiveId] = t
            for (t in preservedTenders) {
                if (!mergedMap.containsKey(t.effectiveId)) mergedMap[t.effectiveId] = t
            }
            val mergedTenders = mergedMap.values.toList()
            val mergedStatuses = result.statuses.map { st ->
                val prev = prevStatuses.firstOrNull { it.portal == st.portal }
                if (!st.succeeded && st.portal != com.example.data.live.LivePortal.GEM && prev != null && prev.succeeded && prev.count > 0) {
                    prev
                } else st
            }
            val gemCount = mergedStatuses.firstOrNull { it.portal == com.example.data.live.LivePortal.GEM }?.count ?: 0
            val totalServer = maxOf(
                result.totalServerCount,
                mergedStatuses.sumOf { maxOf(it.totalAvailable, it.count) },
                mergedTenders.size
            )
            _directSyncState.value = DirectSyncState(
                tenders = mergedTenders,
                statuses = mergedStatuses,
                totalServerAvailable = totalServer,
                isSyncing = false,
                isLoadingMore = false,
                gemPagesLoaded = if (gemCount > 0) 5 else 0,
                lastSyncedLabel = result.syncedAtLabel
            )
            if (!silent || mergedTenders.isNotEmpty()) {
                val msg = if (mergedTenders.isNotEmpty()) {
                    if (hint.isNotBlank()) {
                        "Loaded ${mergedTenders.size} of $totalServer live bids for \"$hint\""
                    } else {
                        "Loaded ${mergedTenders.size} of $totalServer live tenders"
                    }
                } else {
                    if (hint.isNotBlank()) {
                        "0 live bids found for \"$hint\" — try Live tab or clear search"
                    } else {
                        "Portals required browser view — tap Live tab to browse directly"
                    }
                }
                _snackbarMessage.tryEmit(msg)
            }
        }
    }

    fun loadMoreLiveBids() {
        val current = _directSyncState.value
        if (current.isSyncing || current.isLoadingMore) return
        val nextStartPage = (current.gemPagesLoaded + 1).coerceAtLeast(1)
        val batchSize = 3
        val hint = _filters.value.searchQuery.trim()
        _directSyncState.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            val (newTenders, gemStatus) = try {
                DirectPortalFetcher.fetchMoreGemBids(
                    startPage = nextStartPage,
                    pageCount = batchSize,
                    searchHint = hint
                )
            } catch (e: Exception) {
                Log.w(TAG, "Load more GeM bids failed", e)
                _directSyncState.update { it.copy(isLoadingMore = false) }
                _snackbarMessage.tryEmit("Could not load more bids right now.")
                return@launch
            }
            val mergedMap = LinkedHashMap<String, Tender>()
            for (t in _directSyncState.value.tenders) mergedMap[t.effectiveId] = t
            for (t in newTenders) mergedMap[t.effectiveId] = t
            val mergedList = mergedMap.values.toList()
            val addedCount = mergedList.size - _directSyncState.value.tenders.size
            val updatedStatuses = _directSyncState.value.statuses.map { st ->
                if (st.portal == com.example.data.live.LivePortal.GEM) {
                    gemStatus.copy(
                        count = mergedList.count { it.sourcePortal == "GeM" },
                        totalAvailable = maxOf(st.totalAvailable, gemStatus.totalAvailable),
                        succeeded = true
                    )
                } else st
            }
            val updatedServerTotal = maxOf(
                current.totalServerAvailable,
                updatedStatuses.sumOf { maxOf(it.totalAvailable, it.count) },
                mergedList.size
            )
            _directSyncState.update {
                it.copy(
                    tenders = mergedList,
                    statuses = updatedStatuses,
                    totalServerAvailable = updatedServerTotal,
                    isLoadingMore = false,
                    gemPagesLoaded = nextStartPage + batchSize - 1
                )
            }
            if (addedCount > 0) {
                _snackbarMessage.tryEmit("Added $addedCount more live bids (${mergedList.size} loaded)")
            }
        }
    }

    fun mergeExtractedPortalTenders(
        portal: com.example.data.live.LivePortal,
        tenders: List<Tender>,
        note: String = "Live via browser"
    ) {
        if (tenders.isEmpty()) return
        val current = _directSyncState.value
        val mergedMap = LinkedHashMap<String, Tender>()
        for (t in current.tenders) mergedMap[t.effectiveId] = t
        for (t in tenders) {
            if (!isJunkTender(t) && t.effectiveId.isNotBlank()) {
                mergedMap[t.effectiveId] = t
            }
        }
        val mergedList = mergedMap.values.toList()
        val portalCount = mergedList.count { t ->
            val src = t.sourcePortal.lowercase()
            when (portal) {
                com.example.data.live.LivePortal.GEM -> src.contains("gem")
                com.example.data.live.LivePortal.CPPP -> src.contains("cppp")
                com.example.data.live.LivePortal.RAJ_EPROC -> src.contains("eproc rajasthan") || (src.contains("rajasthan") && !src.contains("sppp"))
                com.example.data.live.LivePortal.RAJ_SPPP -> src.contains("sppp")
                com.example.data.live.LivePortal.CENTRAL_ETENDERS -> src.contains("central eproc") || src.contains("etender")
            }
        }
        val hasExisting = current.statuses.any { it.portal == portal }
        val updatedStatus = PortalFetchStatus(
            portal = portal,
            count = portalCount,
            note = note,
            succeeded = true,
            totalAvailable = maxOf(
                current.statuses.firstOrNull { it.portal == portal }?.totalAvailable ?: 0,
                portalCount
            )
        )
        val updatedStatuses = if (hasExisting) {
            current.statuses.map { if (it.portal == portal) updatedStatus else it }
        } else {
            current.statuses + updatedStatus
        }
        val updatedTotal = maxOf(
            current.totalServerAvailable,
            updatedStatuses.sumOf { maxOf(it.totalAvailable, it.count) },
            mergedList.size
        )
        _directSyncState.update {
            it.copy(
                tenders = mergedList,
                statuses = updatedStatuses,
                totalServerAvailable = updatedTotal
            )
        }
        _snackbarMessage.tryEmit("Loaded ${tenders.size} live ${portal.shortLabel} tenders")
    }

    fun dismissErrorBanner() {
        _errorBanner.value = null
    }

    fun toggleBookmark(tender: Tender) {
        val uid = _currentUserId.value
        val tenderId = tender.effectiveId
        viewModelScope.launch {
            if (!uid.isNullOrBlank()) {
                val isCurrentlySaved = cloudBookmarksFlow.value.any {
                    it.tenderId == tenderId || it.docId == tenderId
                }
                val result = if (isCurrentlySaved) {
                    repository.removeTenderBookmark(tenderId)
                } else {
                    repository.saveTenderBookmark(tender)
                }
                result.onSuccess {
                    _snackbarMessage.tryEmit(
                        if (isCurrentlySaved) "Removed from cloud bookmarks"
                        else "Saved to your cloud account"
                    )
                }.onFailure { err ->
                    _snackbarMessage.tryEmit(err.message ?: "Failed to update bookmark")
                }
            } else {
                val added = guestBookmarksStore.toggle(tenderId)
                _snackbarMessage.tryEmit(
                    if (added) "Saved on this device (sign in to sync)"
                    else "Removed from saved tenders"
                )
            }
        }
    }

    fun syncGuestBookmarksToCloud() {
        val uid = _currentUserId.value ?: return
        val guestIds = guestIdsFlow.value
        if (guestIds.isEmpty() || uid.isBlank()) return
        val combinedCandidates = (_directSyncState.value.tenders + catalogFlow.value.tenders + sampleFallback)
            .distinctBy { it.effectiveId }
        val tendersToSync = combinedCandidates.filter { guestIds.contains(it.effectiveId) }
        viewModelScope.launch {
            var synced = 0
            for (tender in tendersToSync) {
                val result = repository.saveTenderBookmark(tender)
                if (result.isSuccess) synced++
            }
            if (synced > 0) {
                guestBookmarksStore.clear()
                _snackbarMessage.tryEmit("Synced $synced bookmark${if (synced == 1) "" else "s"} to cloud")
            } else {
                _snackbarMessage.tryEmit("Could not sync guest bookmarks right now")
            }
        }
    }

    private fun buildOptions(rawValues: List<String>): List<String> =
        listOf(TenderFilters.ALL_OPTION) + rawValues
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

    private fun applyFiltersAndSort(tenders: List<Tender>, filters: TenderFilters): List<Tender> {
        val query = filters.searchQuery.trim().lowercase()

        val filtered = tenders.filter { tender ->
            val matchesQuery = query.isEmpty() ||
                tender.city.lowercase().contains(query) ||
                tender.state.lowercase().contains(query) ||
                tender.title.lowercase().contains(query) ||
                tender.effectiveId.lowercase().contains(query) ||
                tender.department.lowercase().contains(query) ||
                tender.sourcePortal.lowercase().contains(query) ||
                tender.category.lowercase().contains(query)

            val matchesState = filters.selectedState == TenderFilters.ALL_OPTION ||
                tender.state.equals(filters.selectedState, ignoreCase = true)

            val matchesPortal = filters.selectedPortal == TenderFilters.ALL_OPTION ||
                tender.sourcePortal.equals(filters.selectedPortal, ignoreCase = true)

            val matchesCategory = filters.selectedCategory == TenderFilters.ALL_OPTION ||
                tender.category.equals(filters.selectedCategory, ignoreCase = true)

            val daysLeft = TenderFormatters.daysUntilClosing(tender.closingDate)
            val matchesClosingWindow = when (filters.closingWindow) {
                ClosingWindow.ALL_ACTIVE -> daysLeft == null || daysLeft >= 0
                ClosingWindow.TODAY -> daysLeft == 0
                ClosingWindow.NEXT_7_DAYS -> daysLeft != null && daysLeft in 0..7
            }

            val matchesMaxValue = filters.maxValueInr == null ||
                tender.estimatedValue <= 0.0 ||
                tender.estimatedValue <= filters.maxValueInr

            matchesQuery && matchesState && matchesPortal && matchesCategory && matchesClosingWindow && matchesMaxValue
        }

        return when (filters.sortOption) {
            SortOption.CLOSING_SOONEST -> filtered.sortedBy {
                TenderFormatters.daysUntilClosing(it.closingDate)?.let { d -> if (d < 0) Int.MAX_VALUE else d }
                    ?: Int.MAX_VALUE
            }
            SortOption.HIGHEST_VALUE -> filtered.sortedByDescending { it.estimatedValue }
            SortOption.NEWEST_FIRST -> filtered.sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
        }
    }

    private fun detectPortal(sourcePortal: String): com.example.data.live.LivePortal? {
        val src = sourcePortal.lowercase()
        return when {
            src.contains("gem") -> com.example.data.live.LivePortal.GEM
            src.contains("cppp") -> com.example.data.live.LivePortal.CPPP
            src.contains("sppp") -> com.example.data.live.LivePortal.RAJ_SPPP
            src.contains("eproc rajasthan") || src.contains("rajasthan") -> com.example.data.live.LivePortal.RAJ_EPROC
            src.contains("central eproc") || src.contains("etender") -> com.example.data.live.LivePortal.CENTRAL_ETENDERS
            else -> null
        }
    }

    private fun isJunkTender(tender: Tender): Boolean {
        val combined = "${tender.title} ${tender.department}".lowercase()
        return combined.contains("re-login") ||
            combined.contains("click here to") ||
            combined.contains("session expired") ||
            combined.contains("for further information please")
    }

    private companion object {
        const val TAG = "TenderVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
