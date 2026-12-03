package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notifications.KhatabaNotificationManager
import com.example.ui.components.AddStoryDialog
import com.example.ui.components.ExternalActions
import com.example.ui.components.FiltersAndSearchSection
import com.example.ui.components.FloatingBottomBar
import com.example.ui.components.MagicHeader
import com.example.ui.components.NotificationsCenterDialog
import com.example.ui.components.ProfileMagicCard
import com.example.ui.components.QuickLoginDialog
import com.example.ui.components.StoriesStripSection
import com.example.ui.components.StoryViewerDialog
import com.example.ui.screens.AccountPortalScreen
import com.example.ui.screens.AddRequestModal
import com.example.ui.screens.LiveChatScreen
import com.example.ui.screens.MatchmakersDirectoryScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.ProfileSpotlightScreen
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhatabaNativeApp(
    viewModel: KhatabaViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val allProfiles by viewModel.profiles.collectAsStateWithLifecycle()
    val filteredProfiles by viewModel.filteredProfiles.collectAsStateWithLifecycle()
    val paginatedProfiles by viewModel.paginatedProfiles.collectAsStateWithLifecycle()
    val isLoadingMoreProfiles by viewModel.isLoadingMoreProfiles.collectAsStateWithLifecycle()
    val hasMoreProfilesToShow by viewModel.hasMoreProfilesToShow.collectAsStateWithLifecycle()
    val matchmakers by viewModel.matchmakers.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val stories by viewModel.stories.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val followedMatchmakers by viewModel.followedMatchmakers.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val isDarkMode by viewModel.isDarkMode.collectAsStateWithLifecycle()
    val isInitialLoading by viewModel.isInitialLoading.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()

    val activeBottomTab by viewModel.activeBottomTab.collectAsStateWithLifecycle()
    val selectedQuickTab by viewModel.selectedQuickTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val genderFilter by viewModel.genderFilter.collectAsStateWithLifecycle()
    val selectedCountry by viewModel.selectedCountry.collectAsStateWithLifecycle()
    val selectedCity by viewModel.selectedCity.collectAsStateWithLifecycle()
    val selectedMatchmakerFilter by viewModel.selectedMatchmakerFilter.collectAsStateWithLifecycle()
    val maritalStatusFilter by viewModel.maritalStatusFilter.collectAsStateWithLifecycle()
    val marriageTypeFilter by viewModel.marriageTypeFilter.collectAsStateWithLifecycle()
    val ageRangeFilter by viewModel.ageRangeFilter.collectAsStateWithLifecycle()

    var showNotificationsModal by remember { mutableStateOf(false) }
    var showAddStoryModal by remember { mutableStateOf(false) }
    var activeStoryViewerIndex by remember { mutableStateOf<Int?>(null) }

    val selectedSpotlightProfile by viewModel.selectedProfileForSpotlight.collectAsStateWithLifecycle()
    val showAddModal by viewModel.showAddRequestModal.collectAsStateWithLifecycle()
    val editingProfile by viewModel.editingProfile.collectAsStateWithLifecycle()
    val showAuthGateModal by viewModel.showAuthGateModal.collectAsStateWithLifecycle()

    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val chatFilterTab by viewModel.chatFilterTab.collectAsStateWithLifecycle()
    val unreadMessagesCount by viewModel.totalUnreadMessagesCount.collectAsStateWithLifecycle()

    val currentMember by viewModel.currentMember.collectAsStateWithLifecycle()
    val currentMatchmaker by viewModel.currentMatchmaker.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdminLoggedIn.collectAsStateWithLifecycle()
    val updatingPhotoProfileId by viewModel.updatingPhotoProfileId.collectAsStateWithLifecycle()
    val platformSettings by viewModel.platformSettings.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val shouldShowStoreReviewPrompt by viewModel.shouldShowStoreReviewPrompt.collectAsStateWithLifecycle()

    val liveChatMessages by viewModel.liveChatMessages.collectAsStateWithLifecycle()
    val quickGuestSession by viewModel.quickGuestSession.collectAsStateWithLifecycle()
    val showQuickLoginDialog by viewModel.showQuickLoginDialog.collectAsStateWithLifecycle()
    val isQuickLoginSubmitting by viewModel.isQuickLoginSubmitting.collectAsStateWithLifecycle()
    val isLiveChatLoading by viewModel.isLiveChatLoading.collectAsStateWithLifecycle()
    val isLiveChatSending by viewModel.isLiveChatSending.collectAsStateWithLifecycle()
    val liveChatError by viewModel.liveChatError.collectAsStateWithLifecycle()
    val liveChatSnackbarMessage by viewModel.liveChatSnackbarMessage.collectAsStateWithLifecycle()
    val quickBannerDismissed by viewModel.quickBannerDismissed.collectAsStateWithLifecycle()

    var pendingAdminPhotoProfile by remember { mutableStateOf<com.example.model.MarriageProfile?>(null) }
    var pendingAdminDeleteProfile by remember { mutableStateOf<com.example.model.MarriageProfile?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            KhatabaNotificationManager.createNotificationChannels(context)
        }
    }

    LaunchedEffect(Unit) {
        KhatabaNotificationManager.createNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val adminCardPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingAdminPhotoProfile
        pendingAdminPhotoProfile = null
        if (uri != null && target != null) {
            viewModel.replaceProfilePhotoDirect(target, uri)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModel.onAppResumed()
            }
        }
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
            }
        }
    }

    val isVerifiedAuthenticated = currentMember != null ||
        currentMatchmaker != null ||
        isAdmin
    val hasChatIdentity = isVerifiedAuthenticated || quickGuestSession != null

    val greetingName = remember(currentMember, currentMatchmaker, isAdmin) {
        when {
            currentMember != null -> currentMember!!.name
            currentMatchmaker != null -> currentMatchmaker!!.displayName
            isAdmin -> "إدارة المنصة"
            else -> ""
        }
    }
    val userAvatarUrl = currentMember?.avatarUrl ?: ""
    val currentAuthUserId = viewModel.repository.currentAuthenticatedUserIdOrNull() ?: ""

    val isInsideActiveChat = activeBottomTab == BottomNavTab.MESSAGES &&
        activeConversationId != null &&
        conversations.any { it.id == activeConversationId || activeConversationId in it.allKnownConvIds() }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(3200)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(lifecycleOwner, hasChatIdentity, quickGuestSession?.userId) {
        if (hasChatIdentity) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.repository.mergeConversationsAndMessages(persistToPrefs = false)
                viewModel.repository.fetchChatStateFromServer()
                while (true) {
                    delay(15000L)
                    viewModel.repository.fetchChatStateFromServer()
                }
            }
        }
    }

    LaunchedEffect(activeBottomTab, activeConversationId, hasChatIdentity) {
        if (activeBottomTab == BottomNavTab.MESSAGES && hasChatIdentity) {
            if (activeConversationId != null) {
                viewModel.repository.markConversationRead(activeConversationId!!)
            }
            viewModel.repository.fetchChatStateFromServer()
        }
    }

    LaunchedEffect(activeBottomTab, hasChatIdentity) {
        if (activeBottomTab == BottomNavTab.MESSAGES && !hasChatIdentity) {
            viewModel.selectBottomTab(BottomNavTab.ACCOUNT)
        }
    }

    if (selectedSpotlightProfile == null && activeBottomTab != BottomNavTab.OFFERS && !isInsideActiveChat) {
        BackHandler {
            viewModel.selectBottomTab(BottomNavTab.OFFERS)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KhatabaColors.screenBackgroundBrush(isDarkMode))
        ) {
            if (selectedSpotlightProfile != null) {
                val p = selectedSpotlightProfile!!
                val canModify = isAdmin ||
                    (currentMember != null && (p.ownerId == currentMember!!.id || p.ownerEmail.equals(currentMember!!.email, ignoreCase = true))) ||
                    (currentMatchmaker != null && p.matchmakerUsername.equals(currentMatchmaker!!.cleanId, ignoreCase = true))

                ProfileSpotlightScreen(
                    profile = p,
                    isFavorite = p.id in favoriteIds,
                    isDarkMode = isDarkMode,
                    canEditOrDelete = canModify,
                    isAdmin = isAdmin,
                    isPhotoUpdating = updatingPhotoProfileId == p.id,
                    onBack = { viewModel.closeProfileSpotlight() },
                    onToggleFavorite = { viewModel.toggleFavorite(p.id) },
                    onOpenInternalChat = { viewModel.openInternalChatWithProfile(p) },
                    onRequireAuthBeforeAction = { action -> viewModel.requireVerifiedAuthThen(action) },
                    onReportProfile = { reason -> viewModel.reportTarget(p.id, reason) },
                    onEditProfile = { viewModel.openAddRequestModal(p) },
                    onDeleteProfile = { viewModel.deleteProfile(p.id) },
                    onQuickChangePhoto = { uri -> viewModel.replaceProfilePhotoDirect(p, uri) },
                    onRemovePhoto = { viewModel.removeProfilePhotoDirect(p) },
                    onTogglePhotoPrivacy = { viewModel.toggleProfilePhotoPrivacy(p) },
                    onToggleVerification = { viewModel.toggleProfileVerification(p) }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!isInsideActiveChat && activeBottomTab != BottomNavTab.LIVE_CHAT) {
                        MagicHeader(
                            activeProfileCount = allProfiles.size,
                            isDarkMode = isDarkMode,
                            isAccountActive = activeBottomTab == BottomNavTab.ACCOUNT,
                            showQuickTabs = activeBottomTab == BottomNavTab.OFFERS,
                            unreadNotificationsCount = unreadMessagesCount,
                            selectedQuickTab = selectedQuickTab,
                            userGreetingName = greetingName,
                            userAvatarUrl = userAvatarUrl,
                            onAddRequestClick = { viewModel.openAddRequestModal(null) },
                            onToggleDarkMode = { viewModel.toggleDarkMode() },
                            onNotificationsClick = { showNotificationsModal = true },
                            onAccountClick = { viewModel.selectBottomTab(BottomNavTab.ACCOUNT) },
                            onSelectQuickTab = { tab -> viewModel.selectQuickTab(tab) }
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (activeBottomTab) {
                            BottomNavTab.OFFERS -> {
                                val offersGridState = rememberLazyGridState()
                                val hasActiveFilters = searchQuery.isNotBlank() ||
                                    genderFilter != "all" ||
                                    (selectedCountry != "all" && selectedCountry.isNotBlank()) ||
                                    (selectedCity != "all" && selectedCity.isNotBlank()) ||
                                    selectedMatchmakerFilter.isNotBlank() ||
                                    (maritalStatusFilter != "all" && maritalStatusFilter.isNotBlank()) ||
                                    (marriageTypeFilter != "all" && marriageTypeFilter.isNotBlank()) ||
                                    (ageRangeFilter != "all" && ageRangeFilter.isNotBlank())

                                LaunchedEffect(offersGridState, paginatedProfiles.size, hasMoreProfilesToShow, isLoadingMoreProfiles) {
                                    snapshotFlow {
                                        val layoutInfo = offersGridState.layoutInfo
                                        val totalItems = layoutInfo.totalItemsCount
                                        val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                        totalItems > 0 && lastVisibleIndex >= (totalItems - 6)
                                    }
                                        .distinctUntilChanged()
                                        .collect { nearEnd ->
                                            if (nearEnd && hasMoreProfilesToShow && !isLoadingMoreProfiles) {
                                                viewModel.loadMoreProfiles()
                                            }
                                        }
                                }

                                // عند تفعيل فلاتر بحث وقلة النتائج في الدفعة الحالية، نجلب دفعة إضافية تلقائياً
                                LaunchedEffect(hasActiveFilters, paginatedProfiles.size, hasMoreProfilesToShow, isLoadingMoreProfiles) {
                                    if (hasActiveFilters &&
                                        paginatedProfiles.size < 10 &&
                                        hasMoreProfilesToShow &&
                                        !isLoadingMoreProfiles
                                    ) {
                                        viewModel.loadMoreProfiles()
                                    }
                                }

                                PullToRefreshBox(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { viewModel.refreshAllNow() },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    LazyVerticalGrid(
                                        state = offersGridState,
                                        columns = GridCells.Fixed(2),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 12.dp,
                                            end = 12.dp,
                                            bottom = 24.dp
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        // شريط الإدارة السريع عند تسجيل دخول مدير المنصة
                                        if (isAdmin) {
                                            item(span = { GridItemSpan(2) }) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(Color(0xFF2B134C))
                                                        .border(1.dp, KhatabaColors.RoyalGold.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                                                        .clickable { viewModel.openAdminDashboard() }
                                                        .testTag("active_admin_quick_bar")
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "🛡️ وضع الإدارة الشاملة نشط (كامل الصلاحيات)",
                                                        fontFamily = CairoFontFamily,
                                                        color = KhatabaColors.SoftGold,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "فتح اللوحة ←",
                                                        fontFamily = CairoFontFamily,
                                                        color = Color.White,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        }

                                        // شريط الإعلان الرسمي من إدارة المنصة (يُتحكم به حياً من لوحة الإدارة)
                                        if (platformSettings.announcementBanner.isNotBlank()) {
                                            item(span = { GridItemSpan(2) }) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (isDarkMode) Color(0xFF2A1947) else Color(0xFFFDF4FF)
                                                        )
                                                        .border(
                                                            1.dp,
                                                            KhatabaColors.RoyalGold.copy(alpha = 0.55f),
                                                            RoundedCornerShape(14.dp)
                                                        )
                                                        .testTag("platform_announcement_banner")
                                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                                ) {
                                                    Text(
                                                        text = "📢 ${platformSettings.announcementBanner}",
                                                        fontFamily = CairoFontFamily,
                                                        color = KhatabaColors.primaryTextColor(isDarkMode),
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }

                                        // شريط القصص والحالات
                                        item(span = { GridItemSpan(2) }) {
                                            StoriesStripSection(
                                                stories = stories,
                                                isDarkMode = isDarkMode,
                                                currentUserId = currentAuthUserId,
                                                onAddStoryClick = {
                                                    viewModel.requireVerifiedAuthThen {
                                                        showAddStoryModal = true
                                                    }
                                                },
                                                onOpenStory = { idx ->
                                                    activeStoryViewerIndex = idx
                                                }
                                            )
                                        }

                                        // شريط البحث والفلاتر الأنيق
                                        item(span = { GridItemSpan(2) }) {
                                            FiltersAndSearchSection(
                                                searchQuery = searchQuery,
                                                genderFilter = genderFilter,
                                                selectedCountry = selectedCountry,
                                                selectedCity = selectedCity,
                                                selectedMatchmakerFilter = selectedMatchmakerFilter,
                                                maritalStatusFilter = maritalStatusFilter,
                                                marriageTypeFilter = marriageTypeFilter,
                                                ageRangeFilter = ageRangeFilter,
                                                isDarkMode = isDarkMode,
                                                onSearchChange = { viewModel.setSearchQuery(it) },
                                                onGenderChange = { viewModel.setGenderFilter(it) },
                                                onCountryChange = { viewModel.setCountryFilter(it) },
                                                onCityChange = { viewModel.setCityFilter(it) },
                                                onMaritalStatusChange = { viewModel.setMaritalStatusFilter(it) },
                                                onMarriageTypeChange = { viewModel.setMarriageTypeFilter(it) },
                                                onAgeRangeChange = { viewModel.setAgeRangeFilter(it) },
                                                onClearMatchmakerFilter = { viewModel.clearMatchmakerFilter() }
                                            )
                                        }

                                        if (lastSyncError != null && allProfiles.isNotEmpty()) {
                                            item(span = { GridItemSpan(2) }) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (isDarkMode) Color(0xFF3A1822) else Color(0xFFFFF1F2)
                                                        )
                                                        .border(
                                                            1.dp,
                                                            Color(0xFFF43F5E).copy(alpha = 0.45f),
                                                            RoundedCornerShape(14.dp)
                                                        )
                                                        .testTag("sync_error_banner")
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = "⚠️ خطأ في مزامنة البيانات مع الخادم",
                                                        fontFamily = CairoFontFamily,
                                                        color = if (isDarkMode) Color(0xFFFDA4AF) else Color(0xFFBE123C),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = lastSyncError.orEmpty(),
                                                        fontFamily = TajawalFontFamily,
                                                        color = KhatabaColors.primaryTextColor(isDarkMode),
                                                        fontSize = 12.sp
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(50))
                                                            .background(KhatabaColors.MagicHeaderBrush)
                                                            .clickable { viewModel.refreshAllNow() }
                                                            .testTag("retry_sync_banner_button")
                                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(
                                                            text = "🔄 إعادة المحاولة",
                                                            fontFamily = CairoFontFamily,
                                                            color = Color.White,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (filteredProfiles.isEmpty()) {
                                            val hasActiveFilters = searchQuery.isNotBlank() ||
                                                genderFilter != "all" ||
                                                selectedCountry != "all" && selectedCountry.isNotBlank() ||
                                                selectedCity != "all" && selectedCity.isNotBlank() ||
                                                selectedMatchmakerFilter.isNotBlank() ||
                                                maritalStatusFilter != "all" && maritalStatusFilter.isNotBlank() ||
                                                marriageTypeFilter != "all" && marriageTypeFilter.isNotBlank() ||
                                                ageRangeFilter != "all" && ageRangeFilter.isNotBlank()
                                            item(span = { GridItemSpan(2) }) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 48.dp, horizontal = 20.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    if (allProfiles.isEmpty() && (isInitialLoading || isRefreshing)) {
                                                        CircularProgressIndicator(
                                                            color = KhatabaColors.RoseSoft,
                                                            modifier = Modifier.size(38.dp)
                                                        )
                                                        Spacer(modifier = Modifier.height(14.dp))
                                                        Text(
                                                            text = "جاري تحميل العروض والحالات الحية...",
                                                            fontFamily = CairoFontFamily,
                                                            color = KhatabaColors.primaryTextColor(isDarkMode),
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = "يتم الآن الاتصال المباشر بقاعدة البيانات لجلب أحدث الطلبات المنشورة",
                                                            fontFamily = TajawalFontFamily,
                                                            color = KhatabaColors.secondaryTextColor(isDarkMode),
                                                            fontSize = 12.5.sp,
                                                            textAlign = TextAlign.Center
                                                        )
                                                    } else if (allProfiles.isEmpty() && lastSyncError != null) {
                                                        Text("📡", fontSize = 40.sp)
                                                        Spacer(modifier = Modifier.height(8.dp))
                                                        Text(
                                                            text = "تعذر تحميل العروض الحية",
                                                            fontFamily = CairoFontFamily,
                                                            color = KhatabaColors.primaryTextColor(isDarkMode),
                                                            fontSize = 15.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = lastSyncError ?: "يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى",
                                                            fontFamily = TajawalFontFamily,
                                                            color = KhatabaColors.secondaryTextColor(isDarkMode),
                                                            fontSize = 12.5.sp,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Spacer(modifier = Modifier.height(14.dp))
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(50))
                                                                .background(KhatabaColors.MagicHeaderBrush)
                                                                .clickable { viewModel.refreshAllNow() }
                                                                .testTag("retry_sync_button")
                                                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                                        ) {
                                                            Text(
                                                                text = "🔄 إعادة المحاولة وتحديث العروض",
                                                                fontFamily = CairoFontFamily,
                                                                color = Color.White,
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    } else {
                                                        Text(if (hasActiveFilters) "🔍" else "💍", fontSize = 42.sp)
                                                        Spacer(modifier = Modifier.height(8.dp))
                                                        Text(
                                                            text = if (hasActiveFilters) {
                                                                "لا توجد نتائج مطابقة للبحث الحالي"
                                                            } else {
                                                                "لا توجد عروض زواج منشورة حالياً"
                                                            },
                                                            fontFamily = CairoFontFamily,
                                                            color = KhatabaColors.primaryTextColor(isDarkMode),
                                                            fontSize = 15.5.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Spacer(modifier = Modifier.height(6.dp))
                                                        Text(
                                                            text = if (hasActiveFilters) {
                                                                "جرب تغيير خيارات الدولة أو الفئة العمرية لعرض المزيد من الملفات"
                                                            } else {
                                                                "اسحب الشاشة للأسفل للتحديث أو كن أول من يضيف طلب زواج موثق"
                                                            },
                                                            fontFamily = TajawalFontFamily,
                                                            color = KhatabaColors.secondaryTextColor(isDarkMode),
                                                            fontSize = 12.5.sp,
                                                            textAlign = TextAlign.Center
                                                        )
                                                        Spacer(modifier = Modifier.height(14.dp))
                                                        if (hasActiveFilters) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(50))
                                                                    .background(KhatabaColors.MagicHeaderBrush)
                                                                    .clickable { viewModel.resetAllFilters() }
                                                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                                                            ) {
                                                                Text(
                                                                    text = "إعادة ضبط الفلاتر",
                                                                    fontFamily = CairoFontFamily,
                                                                    color = Color.White,
                                                                    fontSize = 12.5.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        } else {
                                                            Row(
                                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(50))
                                                                        .background(KhatabaColors.MagicHeaderBrush)
                                                                        .clickable { viewModel.selectBottomTab(BottomNavTab.ADD) }
                                                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "+ أضف طلب زواج جديد",
                                                                        fontFamily = CairoFontFamily,
                                                                        color = Color.White,
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(50))
                                                                        .background(KhatabaColors.surfaceCardColor(isDarkMode))
                                                                        .border(1.dp, KhatabaColors.subtleBorderColor(isDarkMode), RoundedCornerShape(50))
                                                                        .clickable { viewModel.refreshAllNow() }
                                                                        .testTag("refresh_offers_button")
                                                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "🔄 تحديث الآن",
                                                                        fontFamily = CairoFontFamily,
                                                                        color = KhatabaColors.primaryTextColor(isDarkMode),
                                                                        fontSize = 12.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            itemsIndexed(
                                                items = paginatedProfiles,
                                                key = { _, item -> item.id },
                                                contentType = { _, _ -> "profile_card" }
                                            ) { _, profile ->
                                                ProfileMagicCard(
                                                    profile = profile,
                                                    isFavorite = profile.id in favoriteIds,
                                                    isAdmin = isAdmin,
                                                    isPhotoUpdating = updatingPhotoProfileId == profile.id,
                                                    onCardClick = { viewModel.openProfileSpotlight(profile) },
                                                    onFavoriteClick = { viewModel.toggleFavorite(profile.id) },
                                                    onMessageClick = { viewModel.openInternalChatWithProfile(profile) },
                                                    onWhatsAppClick = {
                                                        ExternalActions.openWhatsAppForProfileInquiry(context, profile)
                                                    },
                                                    onAdminChangePhoto = {
                                                        pendingAdminPhotoProfile = profile
                                                        adminCardPhotoPicker.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    },
                                                    onAdminEditClick = {
                                                        viewModel.openAddRequestModal(profile)
                                                    },
                                                    onAdminDeleteClick = {
                                                        pendingAdminDeleteProfile = profile
                                                    }
                                                )
                                            }

                                            if (isLoadingMoreProfiles || hasMoreProfilesToShow) {
                                                item(
                                                    key = "offers_pagination_footer",
                                                    span = { GridItemSpan(2) },
                                                    contentType = "pagination_footer"
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 12.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (isLoadingMoreProfiles) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                CircularProgressIndicator(
                                                                    color = KhatabaColors.SoftGold,
                                                                    strokeWidth = 2.dp,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                                Text(
                                                                    text = "جاري تحميل المزيد من العروض...",
                                                                    fontFamily = CairoFontFamily,
                                                                    color = KhatabaColors.secondaryTextColor(isDarkMode),
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        } else if (hasMoreProfilesToShow) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(50))
                                                                    .background(KhatabaColors.surfaceCardColor(isDarkMode))
                                                                    .border(
                                                                        1.dp,
                                                                        KhatabaColors.subtleBorderColor(isDarkMode),
                                                                        RoundedCornerShape(50)
                                                                    )
                                                                    .clickable { viewModel.loadMoreProfiles() }
                                                                    .testTag("load_more_offers_button")
                                                                    .padding(horizontal = 18.dp, vertical = 8.dp)
                                                            ) {
                                                                Text(
                                                                    text = "تحميل المزيد من العروض",
                                                                    fontFamily = CairoFontFamily,
                                                                    color = KhatabaColors.primaryTextColor(isDarkMode),
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            BottomNavTab.MATCHMAKERS -> {
                                PullToRefreshBox(
                                    isRefreshing = isRefreshing,
                                    onRefresh = { viewModel.refreshAllNow() },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    MatchmakersDirectoryScreen(
                                        matchmakers = matchmakers,
                                        allProfiles = allProfiles,
                                        followedMatchmakers = followedMatchmakers,
                                        isDarkMode = isDarkMode,
                                        onSelectMatchmakerRequests = { mmName ->
                                            viewModel.filterByMatchmaker(mmName)
                                        },
                                        onToggleFollowMatchmaker = { mmCleanId ->
                                            viewModel.toggleFollowMatchmaker(mmCleanId)
                                        },
                                        onOpenInternalChatWithMatchmaker = { _, firstProfile ->
                                            if (firstProfile != null) {
                                                viewModel.openInternalChatWithProfile(firstProfile)
                                            }
                                        },
                                        onOpenMatchmakerLogin = {
                                            viewModel.setRequestedPortalTab("matchmaker")
                                            viewModel.selectBottomTab(BottomNavTab.ACCOUNT)
                                        },
                                        onRequireAuthBeforeAction = { action ->
                                            viewModel.requireVerifiedAuthThen(action)
                                        }
                                    )
                                }
                            }

                            BottomNavTab.LIVE_CHAT -> {
                                val (liveSenderId, liveSenderName, _) = remember(
                                    currentMember,
                                    currentMatchmaker,
                                    isAdmin,
                                    quickGuestSession
                                ) {
                                    viewModel.resolveLiveChatSenderIdentity()
                                }
                                val hasLiveIdentity = currentMember != null ||
                                    currentMatchmaker != null ||
                                    isAdmin ||
                                    quickGuestSession != null
                                val isQuickGuestOnly = currentMember == null &&
                                    currentMatchmaker == null &&
                                    !isAdmin &&
                                    quickGuestSession != null

                                LiveChatScreen(
                                    messages = liveChatMessages,
                                    currentUserId = liveSenderId,
                                    currentUserName = liveSenderName,
                                    hasLiveChatIdentity = hasLiveIdentity,
                                    isQuickGuestUser = isQuickGuestOnly,
                                    isQuickBannerDismissed = quickBannerDismissed,
                                    isAdmin = isAdmin,
                                    isDarkMode = isDarkMode,
                                    isLoading = isLiveChatLoading,
                                    isSending = isLiveChatSending,
                                    errorMessage = liveChatError,
                                    snackbarMessage = liveChatSnackbarMessage,
                                    onClearSnackbar = { viewModel.clearLiveChatSnackbar() },
                                    onPollMessages = { viewModel.refreshLiveChatMessages(silent = true) },
                                    onManualRefresh = { viewModel.refreshLiveChatMessages(silent = false) },
                                    onOpenQuickLogin = { viewModel.openQuickLoginDialog() },
                                    onSendMessage = { content, replyTo, onSent ->
                                        viewModel.sendLiveChatMessage(content, replyTo, onSent)
                                    },
                                    onStartPrivateChat = { msg ->
                                        viewModel.startPrivateChatFromLiveChat(msg)
                                    },
                                    onReportMessage = { msg, reason ->
                                        viewModel.reportLiveChatMessage(msg, reason)
                                    },
                                    onBlockUser = { msg ->
                                        viewModel.blockLiveChatUser(msg)
                                    },
                                    onDeleteMessageAdmin = { msgId ->
                                        viewModel.deleteLiveChatMessageAdmin(msgId)
                                    },
                                    onDismissQuickBanner = { viewModel.dismissQuickLoginBanner() },
                                    onGoToCompleteRegistration = { viewModel.goToAccountFromLiveChat() }
                                )
                            }

                            BottomNavTab.MESSAGES -> {
                                val scope = rememberCoroutineScope()
                                val chatUserId = viewModel.repository.currentChatUserIdOrNull() ?: ""
                                val chatUserName = viewModel.repository.currentChatUserName()
                                val chatUserAliases = viewModel.repository.getCurrentUserAliases()
                                MessagesScreen(
                                    conversations = conversations,
                                    allProfiles = allProfiles,
                                    activeConversationId = activeConversationId,
                                    currentUserId = chatUserId,
                                    currentUserName = chatUserName,
                                    currentUserAliases = chatUserAliases,
                                    chatFilterTab = chatFilterTab,
                                    isDarkMode = isDarkMode,
                                    onSelectFilterTab = { viewModel.setChatFilterTab(it) },
                                    onSelectConversation = { viewModel.selectConversation(it) },
                                    onMarkRead = { convId -> viewModel.markConversationRead(convId) },
                                    onSendMessage = { convId, text -> viewModel.sendChatMessage(convId, text) },
                                    onCompressPhoto = { uri -> viewModel.uploadChatPhoto(uri, activeConversationId.orEmpty()) },
                                    onToggleBlock = { convId -> viewModel.toggleBlockConversation(convId) },
                                    onReportConversation = { convId ->
                                        viewModel.reportTarget(convId, "إبلاغ عن محادثة")
                                    },
                                    onOpenListingCard = { code ->
                                        viewModel.openListingSpotlightByCode(code)
                                    },
                                    onRetrySync = {
                                        scope.launch {
                                            viewModel.repository.fetchChatStateFromServer()
                                        }
                                    }
                                )
                            }

                            BottomNavTab.ACCOUNT, BottomNavTab.ADD -> {
                                AccountPortalScreen(
                                    viewModel = viewModel,
                                    isDarkMode = isDarkMode,
                                    onOpenNotifications = { showNotificationsModal = true },
                                    onOpenAddStory = { showAddStoryModal = true }
                                )
                            }
                        }
                    }

                    if (!isInsideActiveChat) {
                        FloatingBottomBar(
                            activeTab = activeBottomTab,
                            unreadMessagesCount = unreadMessagesCount,
                            isDarkMode = isDarkMode,
                            onSelectTab = { viewModel.selectBottomTab(it) }
                        )
                    }
                }
            }

            if (showQuickLoginDialog) {
                QuickLoginDialog(
                    isDarkMode = isDarkMode,
                    isSubmitting = isQuickLoginSubmitting,
                    onDismiss = { viewModel.dismissQuickLoginDialog() },
                    onSubmitNickname = { nickname -> viewModel.submitQuickLogin(nickname) }
                )
            }

            if (showAddModal) {
                AddRequestModal(
                    viewModel = viewModel,
                    editingProfile = editingProfile,
                    activeMatchmaker = currentMatchmaker,
                    onDismiss = { viewModel.closeAddRequestModal() },
                    onSwitchToAddStory = {
                        viewModel.closeAddRequestModal()
                        showAddStoryModal = true
                    }
                )
            }

            if (showAddStoryModal) {
                val storyPublishState by viewModel.storyPublishState.collectAsStateWithLifecycle()
                AddStoryDialog(
                    defaultCountry = currentMember?.country ?: "السعودية",
                    isPublishing = storyPublishState is com.example.interactions.SubmitState.Loading,
                    onCompressPhoto = { uri -> viewModel.uploadStoryPhoto(uri) },
                    onUploadPhotoResult = { uri -> viewModel.uploadStoryPhotoResult(uri) },
                    onPublishStory = { text, photoB64, country ->
                        viewModel.publishStory(text, photoB64, country) {
                            showAddStoryModal = false
                        }
                    },
                    onDismiss = { showAddStoryModal = false }
                )
            }

            if (pendingAdminDeleteProfile != null) {
                val targetDelete = pendingAdminDeleteProfile!!
                AlertDialog(
                    onDismissRequest = { pendingAdminDeleteProfile = null },
                    containerColor = Color(0xFF170B2C),
                    title = {
                        Text(
                            text = "🗑️ حذف الطلب #${targetDelete.id}",
                            fontFamily = CairoFontFamily,
                            color = Color(0xFFFCA5A5),
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Text(
                            text = "هل تريد حذف الطلب #${targetDelete.id} (${targetDelete.name}) نهائياً من Supabase؟",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFE2E8F0),
                            fontSize = 13.sp
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                pendingAdminDeleteProfile = null
                                viewModel.deleteProfile(targetDelete.id)
                            }
                        ) {
                            Text(
                                text = "تأكيد الحذف",
                                fontFamily = CairoFontFamily,
                                color = Color(0xFFEF4444),
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingAdminDeleteProfile = null }) {
                            Text("إلغاء", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1))
                        }
                    }
                )
            }

            if (activeStoryViewerIndex != null) {
                StoryViewerDialog(
                    stories = stories,
                    initialIndex = activeStoryViewerIndex!!,
                    canDeleteStory = { s ->
                        isAdmin || (currentAuthUserId.isNotBlank() && s.authorId == currentAuthUserId)
                    },
                    onViewStory = { s -> viewModel.incrementStoryViews(s) },
                    onDeleteStory = { s -> viewModel.deleteStory(s.id) },
                    onContactStoryAuthor = { s -> viewModel.contactStoryAuthor(s) },
                    onDismiss = { activeStoryViewerIndex = null }
                )
            }

            if (showNotificationsModal) {
                NotificationsCenterDialog(
                    notifications = notifications,
                    onNotificationClick = { item ->
                        when (item.type) {
                            "message" -> {
                                viewModel.selectBottomTab(BottomNavTab.MESSAGES)
                                viewModel.selectConversation(item.targetId)
                            }
                            "matchmaker" -> {
                                viewModel.openListingSpotlightByCode(item.targetId)
                            }
                            "story" -> {
                                val idx = stories.indexOfFirst { it.id == item.targetId }
                                if (idx >= 0) activeStoryViewerIndex = idx
                            }
                        }
                    },
                    onDismiss = { showNotificationsModal = false }
                )
            }

            if (showAuthGateModal) {
                val gateScope = rememberCoroutineScope()
                var isGateGoogleLoading by remember { mutableStateOf(false) }

                val gateGoogleSignInLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) { activityResult ->
                    gateScope.launch {
                        isGateGoogleLoading = true
                        val res = viewModel.repository.handleGoogleSignInResult(activityResult.data)
                        res.onSuccess { member ->
                            viewModel.dismissAuthGateModal()
                            viewModel.showToast("مرحباً بك ${member.name} — تم تسجيل دخولك بنجاح ✨")
                        }.onFailure { err ->
                            viewModel.showToast(err.message ?: "تعذر تسجيل الدخول بحساب قوقل")
                        }
                        isGateGoogleLoading = false
                    }
                }

                AlertDialog(
                    onDismissRequest = { viewModel.dismissAuthGateModal() },
                    containerColor = Color(0xFF170B2C),
                    title = {
                        Text(
                            text = "🔒 تسجيل الدخول مطلوب",
                            fontFamily = CairoFontFamily,
                            color = KhatabaColors.SoftGold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "يرجى تسجيل الدخول أو إنشاء حساب لتتمكن من مراسلة الأعضاء والخطابات ونشر الطلبات:",
                                fontFamily = TajawalFontFamily,
                                color = Color.White,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        viewModel.navigateToMemberAuthFromGate()
                                    }
                                    .testTag("auth_gate_go_to_login_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "📧 التسجيل / الدخول بالبريد الإلكتروني",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .clickable(enabled = !isGateGoogleLoading) {
                                        isGateGoogleLoading = true
                                        val intent = viewModel.repository.buildGoogleSignInIntent(context)
                                        gateGoogleSignInLauncher.launch(intent)
                                    }
                                    .testTag("auth_gate_google_signin_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4285F4)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "G",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isGateGoogleLoading) "جاري الدخول..."
                                        else "تسجيل دخول سريع بحساب Google",
                                        fontFamily = CairoFontFamily,
                                        color = Color(0xFF1E1035),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissAuthGateModal() }) {
                            Text("تصفح العروض فقط", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1), fontWeight = FontWeight.SemiBold)
                        }
                    }
                )
            }

            if (shouldShowStoreReviewPrompt && isVerifiedAuthenticated && activeBottomTab == BottomNavTab.OFFERS) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissStoreReviewPrompt() },
                    containerColor = Color(0xFF170B2C),
                    title = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "⭐⭐⭐⭐⭐",
                                fontSize = 19.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "رأيك يهمنا ويساعدنا على التطوير",
                                fontFamily = CairoFontFamily,
                                color = KhatabaColors.SoftGold,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "نسعد بتجربتك معنا، ومشاركتك لتقييمك على متجر Google Play تساعدنا على تقديم خدمة أفضل للجميع.",
                                fontFamily = TajawalFontFamily,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        viewModel.dismissStoreReviewPrompt()
                                        ExternalActions.openGooglePlayStoreReview(context)
                                    }
                                    .testTag("store_review_rate_now_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⭐ قيّم التطبيق على Google Play",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable {
                                        viewModel.dismissStoreReviewPrompt()
                                    }
                                    .testTag("store_review_later_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "لاحقاً",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {}
                )
            }

            AnimatedVisibility(
                visible = toastMessage != null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 56.dp, start = 18.dp, end = 18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF140726).copy(alpha = 0.96f))
                        .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = toastMessage ?: "",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
