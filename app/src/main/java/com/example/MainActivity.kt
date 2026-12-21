package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.live.LivePortal
import com.example.data.local.GuestBookmarksStore
import com.example.data.repository.TenderRepository
import com.example.ui.TenderViewModel
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.LivePortalScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.IndiaTenderHubTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class HubTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    EXPLORE(
        route = "explore",
        labelRes = R.string.tab_explore,
        selectedIcon = Icons.Rounded.TravelExplore,
        unselectedIcon = Icons.Outlined.TravelExplore
    ),
    LIVE(
        route = "live",
        labelRes = R.string.tab_live,
        selectedIcon = Icons.Rounded.Public,
        unselectedIcon = Icons.Outlined.Public
    ),
    SAVED(
        route = "saved",
        labelRes = R.string.tab_saved,
        selectedIcon = Icons.Rounded.Bookmark,
        unselectedIcon = Icons.Outlined.BookmarkBorder
    ),
    AUTOMATION(
        route = "automation",
        labelRes = R.string.tab_automation,
        selectedIcon = Icons.Rounded.Sync,
        unselectedIcon = Icons.Outlined.Sync
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IndiaTenderHubTheme {
                IndiaTenderHubApp()
            }
        }
    }
}

@Composable
private fun IndiaTenderHubApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val viewModel: TenderViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                TenderViewModel(
                    repository = TenderRepository(db),
                    guestBookmarksStore = GuestBookmarksStore(app)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(HubTab.EXPLORE) }
    var selectedLivePortal by rememberSaveable { mutableStateOf(LivePortal.GEM) }
    var guestBrowseEnabled by rememberSaveable { mutableStateOf(false) }
    var isCheckingAuth by remember { mutableStateOf(auth.currentUser == null) }

    // Silent startup Credential Manager auto sign-in for returning users
    LaunchedEffect(Unit) {
        if (auth.currentUser != null) {
            isCheckingAuth = false
        } else {
            val credentialManager = CredentialManager.create(context)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { isCheckingAuth = false },
                onUnauthenticated = { isCheckingAuth = false }
            )
        }
    }

    // Keep ViewModel synced with auth state so cloud listeners only attach when signed in
    LaunchedEffect(currentUser?.uid) {
        viewModel.setAuthenticatedUser(currentUser?.uid)
        if (currentUser != null) {
            isCheckingAuth = false
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (isCheckingAuth && currentUser == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeepNavy),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(
                    color = CrispWhite,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = CrispWhite
                )
            }
        }
        return
    }

    if (currentUser == null && !guestBrowseEnabled) {
        LoginScreen(
            onLoginSuccess = {
                guestBrowseEnabled = false
                activeTab = HubTab.EXPLORE
            },
            onContinueAsGuest = {
                guestBrowseEnabled = true
                activeTab = HubTab.EXPLORE
            }
        )
        return
    }

    if (activeTab != HubTab.EXPLORE) {
        BackHandler { activeTab = HubTab.EXPLORE }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        HubTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        savedCount = uiState.savedTenders.size
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        HubTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        savedCount = uiState.savedTenders.size
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        HubTab.EXPLORE -> ExploreScreen(
                            uiState = uiState,
                            onSearchChange = viewModel::updateSearchQuery,
                            onQuickCityClick = viewModel::selectQuickCity,
                            onMaxValueSelect = viewModel::setMaxValueLimit,
                            onUpdateFilters = viewModel::updateFilters,
                            onClearAll = viewModel::clearSearchAndFilters,
                            onRefresh = viewModel::refreshTenders,
                            onSyncLivePhone = { viewModel.syncLiveFromPhone(silent = false, force = true) },
                            onLoadMoreLive = viewModel::loadMoreLiveBids,
                            onOpenLivePortal = { portal ->
                                selectedLivePortal = portal
                                activeTab = HubTab.LIVE
                            },
                            onToggleSave = viewModel::toggleBookmark,
                            isSignedIn = currentUser != null,
                            onGoogleAccountClick = {
                                if (currentUser != null) {
                                    activeTab = HubTab.SAVED
                                } else {
                                    guestBrowseEnabled = false
                                }
                            }
                        )

                        HubTab.LIVE -> LivePortalScreen(
                            selectedPortal = selectedLivePortal,
                            activeCityFilter = uiState.filters.searchQuery,
                            onSelectPortal = { selectedLivePortal = it }
                        )

                        HubTab.SAVED -> SavedScreen(
                            currentUser = currentUser,
                            uiState = uiState,
                            onToggleSave = viewModel::toggleBookmark,
                            onSyncGuestBookmarks = viewModel::syncGuestBookmarksToCloud,
                            onExploreClick = { activeTab = HubTab.EXPLORE }
                        )

                        HubTab.AUTOMATION -> AutomationScreen(
                            uiState = uiState,
                            onSyncLivePhone = { viewModel.syncLiveFromPhone(silent = false) },
                            onOpenLivePortal = { portal ->
                                selectedLivePortal = portal
                                activeTab = HubTab.LIVE
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: HubTab,
    selected: Boolean,
    savedCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    val label = stringResource(tab.labelRes)
    if (tab == HubTab.SAVED && savedCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ) {
                    Text(if (savedCount > 99) "99+" else savedCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
