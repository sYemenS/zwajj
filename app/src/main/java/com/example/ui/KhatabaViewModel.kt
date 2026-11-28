package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageUtils
import com.example.data.KhatabaRepository
import com.example.model.AdminPlatformSettings
import com.example.model.AdminReportItem
import com.example.model.AppNotificationItem
import com.example.model.ChatConversation
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.model.MemberAccount
import com.example.model.StoryItem
import com.example.model.compareProfilesByTrendAndPhoto
import com.example.model.currentIsoTimestamp
import com.example.model.generateSixDigitProfileId
import com.example.model.getCountryDialCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BottomNavTab {
    OFFERS,
    MATCHMAKERS,
    ADD,
    MESSAGES,
    ACCOUNT
}

enum class HeaderQuickTab {
    SUGGESTED,
    MATCHMAKER_REQUESTS,
    MEMBER_REQUESTS,
    LATEST_WITH_PHOTOS,
    MATCHMAKERS_DIRECTORY
}

class KhatabaViewModel(application: Application) : AndroidViewModel(application) {

    val repository = KhatabaRepository(application.applicationContext)

    val profiles: StateFlow<List<MarriageProfile>> = repository.profiles
    val matchmakers: StateFlow<List<MatchmakerAccount>> = repository.matchmakers
    val conversations: StateFlow<List<ChatConversation>> = repository.conversations
    val stories: StateFlow<List<StoryItem>> = repository.stories
    val favoriteIds: StateFlow<Set<String>> = repository.favoriteIds
    val followedMatchmakers: StateFlow<Set<String>> = repository.followedMatchmakers
    val isDarkMode: StateFlow<Boolean> = repository.isDarkMode

    val currentMember: StateFlow<MemberAccount?> = repository.currentMember
    val currentMatchmaker: StateFlow<MatchmakerAccount?> = repository.currentMatchmaker
    val isAdminLoggedIn: StateFlow<Boolean> = repository.isAdminLoggedIn
    val adminSessionEmail: StateFlow<String> = repository.adminSessionEmail
    val reports: StateFlow<List<AdminReportItem>> = repository.reports
    val platformSettings: StateFlow<AdminPlatformSettings> = repository.platformSettings
    val pendingVerificationEmail: StateFlow<String?> = repository.pendingVerificationEmail
    val shouldShowStoreReviewPrompt: StateFlow<Boolean> = repository.shouldShowStoreReviewPrompt
    val isInitialLoading: StateFlow<Boolean> = repository.isInitialLoading
    val isRefreshing: StateFlow<Boolean> = repository.isRefreshing
    val lastSyncError: StateFlow<String?> = repository.lastSyncError

    init {
        repository.ensureInitialSupabaseSyncStarted()
    }

    fun refreshAllNow() {
        repository.refreshAllNow(isUserInitiated = true)
    }

    fun onAppResumed() {
        repository.onAppResumed()
    }

    private val _isMigratingToSupabase = MutableStateFlow(false)
    val isMigratingToSupabase: StateFlow<Boolean> = _isMigratingToSupabase.asStateFlow()

    private val _migrationResultDialogMessage = MutableStateFlow<String?>(null)
    val migrationResultDialogMessage: StateFlow<String?> = _migrationResultDialogMessage.asStateFlow()

    fun dismissMigrationDialog() {
        _migrationResultDialogMessage.value = null
    }

    fun migrateFirestoreDataToSupabase() {
        if (_isMigratingToSupabase.value) return
        viewModelScope.launch {
            _isMigratingToSupabase.value = true
            try {
                val res = repository.migrateFirestoreDataToSupabase()
                res.onSuccess { summary ->
                    _migrationResultDialogMessage.value = summary
                }.onFailure { err ->
                    _migrationResultDialogMessage.value = "فشل الترحيل:\n${err.message}"
                }
            } finally {
                _isMigratingToSupabase.value = false
            }
        }
    }

    private val _activeBottomTab = MutableStateFlow(BottomNavTab.OFFERS)
    val activeBottomTab: StateFlow<BottomNavTab> = _activeBottomTab.asStateFlow()

    private val _requestedPortalTab = MutableStateFlow("member") // "member" | "matchmaker" | "admin"
    val requestedPortalTab: StateFlow<String> = _requestedPortalTab.asStateFlow()

    private val _selectedQuickTab = MutableStateFlow(HeaderQuickTab.SUGGESTED)
    val selectedQuickTab: StateFlow<HeaderQuickTab> = _selectedQuickTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _genderFilter = MutableStateFlow("all")
    val genderFilter: StateFlow<String> = _genderFilter.asStateFlow()

    private val _selectedCountry = MutableStateFlow("all")
    val selectedCountry: StateFlow<String> = _selectedCountry.asStateFlow()

    private val _selectedCity = MutableStateFlow("all")
    val selectedCity: StateFlow<String> = _selectedCity.asStateFlow()

    private val _selectedMatchmakerFilter = MutableStateFlow("")
    val selectedMatchmakerFilter: StateFlow<String> = _selectedMatchmakerFilter.asStateFlow()

    private val _maritalStatusFilter = MutableStateFlow("all")
    val maritalStatusFilter: StateFlow<String> = _maritalStatusFilter.asStateFlow()

    private val _marriageTypeFilter = MutableStateFlow("all")
    val marriageTypeFilter: StateFlow<String> = _marriageTypeFilter.asStateFlow()

    private val _ageRangeFilter = MutableStateFlow("all")
    val ageRangeFilter: StateFlow<String> = _ageRangeFilter.asStateFlow()

    private val _showFavoritesOnly = MutableStateFlow(false)
    val showFavoritesOnly: StateFlow<Boolean> = _showFavoritesOnly.asStateFlow()

    private val _selectedProfileForSpotlight = MutableStateFlow<MarriageProfile?>(null)
    val selectedProfileForSpotlight: StateFlow<MarriageProfile?> = _selectedProfileForSpotlight.asStateFlow()

    private val _showAddRequestModal = MutableStateFlow(false)
    val showAddRequestModal: StateFlow<Boolean> = _showAddRequestModal.asStateFlow()

    private val _editingProfile = MutableStateFlow<MarriageProfile?>(null)
    val editingProfile: StateFlow<MarriageProfile?> = _editingProfile.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _chatFilterTab = MutableStateFlow("all")
    val chatFilterTab: StateFlow<String> = _chatFilterTab.asStateFlow()

    // نافذة تنبيه منع غير المسجلين (الزوار) من الدردشة أو التواصل أو إضافة الطلبات
    private val _showAuthGateModal = MutableStateFlow(false)
    val showAuthGateModal: StateFlow<Boolean> = _showAuthGateModal.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val filteredProfiles: StateFlow<List<MarriageProfile>> = combine(
        profiles,
        selectedQuickTab,
        searchQuery,
        genderFilter,
        selectedCountry,
        selectedCity,
        selectedMatchmakerFilter,
        showFavoritesOnly,
        favoriteIds,
        maritalStatusFilter,
        marriageTypeFilter,
        ageRangeFilter
    ) { args ->
        @Suppress("UNCHECKED_CAST")
        val all = args[0] as List<MarriageProfile>
        val quickTab = args[1] as HeaderQuickTab
        val query = (args[2] as String).trim()
        val gender = args[3] as String
        val country = args[4] as String
        val city = args[5] as String
        val mmFilter = (args[6] as String).trim()
        val favOnly = args[7] as Boolean
        @Suppress("UNCHECKED_CAST")
        val favs = args[8] as Set<String>
        val maritalFilter = args[9] as String
        val typeFilter = args[10] as String
        val ageRange = args[11] as String

        all.filter { p ->
            val quickMatch = when (quickTab) {
                HeaderQuickTab.SUGGESTED -> true
                HeaderQuickTab.MATCHMAKER_REQUESTS -> p.isMatchmakerSupervised
                HeaderQuickTab.MEMBER_REQUESTS -> !p.isMatchmakerSupervised
                HeaderQuickTab.LATEST_WITH_PHOTOS -> p.isPublicRealPhoto
                HeaderQuickTab.MATCHMAKERS_DIRECTORY -> true
            }
            val genderMatch = when (gender) {
                "female" -> p.effectiveFemale
                "male" -> !p.effectiveFemale
                else -> true
            }
            val countryMatch = country == "all" || p.country.trim().equals(country.trim(), ignoreCase = true)
            val cityMatch = city == "all" ||
                p.region.trim().equals(city.trim(), ignoreCase = true) ||
                p.city.trim().equals(city.trim(), ignoreCase = true)
            val mmMatch = mmFilter.isBlank() ||
                p.matchmakerUsername.equals(mmFilter, ignoreCase = true) ||
                p.matchmakerName.contains(mmFilter, ignoreCase = true)
            val favMatch = !favOnly || (p.id in favs)
            val maritalMatch = when (maritalFilter) {
                "single" -> p.maritalStatus.contains("أعزب") || p.maritalStatus.contains("عزباء")
                "divorced" -> p.maritalStatus.contains("مطلق")
                "widowed" -> p.maritalStatus.contains("أرمل")
                "married" -> p.maritalStatus.contains("متزوج")
                else -> true
            }
            val typeMatch = when (typeFilter) {
                "misyar" -> p.marriageType.contains("مسيار")
                "declared" -> p.marriageType.contains("معلن")
                else -> true
            }
            val ageMatch = when (ageRange) {
                "18-28" -> p.age in 18..28
                "29-38" -> p.age in 29..38
                "39-50" -> p.age in 39..50
                "51+" -> p.age >= 51
                else -> true
            }
            val queryMatch = if (query.isBlank()) {
                true
            } else {
                val normQ = com.example.search.SearchEngine.normalizeArabic(query)
                val normHaystack = com.example.search.SearchEngine.normalizeArabic(
                    "${p.id} ${p.name} ${p.country} ${p.region} ${p.city} ${p.bio} ${p.maritalStatus} ${p.matchmakerName}"
                )
                normHaystack.contains(normQ)
            }
            quickMatch && genderMatch && countryMatch && cityMatch && mmMatch && favMatch &&
                maritalMatch && typeMatch && ageMatch && queryMatch
        }.sortedWith(compareProfilesByTrendAndPhoto)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, repository.profiles.value)

    val totalUnreadMessagesCount: StateFlow<Int> = combine(conversations) { arr ->
        arr[0].sumOf { it.unreadCount }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val notifications: StateFlow<List<AppNotificationItem>> = combine(
        conversations,
        stories,
        followedMatchmakers,
        profiles
    ) { convs, activeStories, followedMms, allProfs ->
        val items = mutableListOf<AppNotificationItem>()
        for (c in convs) {
            if (c.unreadCount > 0 || c.lastMessage.isNotBlank()) {
                    val rawSub = c.lastMessage.trim()
                    val cleanSub = when {
                        rawSub.startsWith("data:image/") ||
                            (rawSub.startsWith("https://") &&
                                (rawSub.contains("firebasestorage.googleapis.com") ||
                                    rawSub.contains(".firebasestorage.app") ||
                                    rawSub.contains(".supabase.co/storage/") ||
                                    rawSub.substringBefore("?").endsWith(".webp", ignoreCase = true))) ->
                            "📸 صورة مرفقة في المحادثة"
                        rawSub.isBlank() -> "اضغط لفتح المحادثة"
                        else -> rawSub
                    }
                    items.add(
                        AppNotificationItem(
                            id = "notif_conv_${c.id}",
                            title = "💬 رسالة في محادثة ${c.listingTitle.ifBlank { "طلب زواج" }}",
                            subtitle = cleanSub,
                            timestamp = c.lastTimestamp,
                            type = "message",
                            targetId = c.id,
                            isUnread = c.unreadCount > 0
                        )
                    )
            }
        }
        for (mmId in followedMms) {
            val latestForMm = allProfs.firstOrNull { it.matchmakerUsername.equals(mmId, ignoreCase = true) }
            if (latestForMm != null) {
                items.add(
                    AppNotificationItem(
                        id = "notif_mm_${latestForMm.id}",
                        title = "👑 طلب موثق من ${latestForMm.matchmakerName.ifBlank { "الخطابة $mmId" }}",
                        subtitle = "الطلب #${latestForMm.id} • ${latestForMm.name} (${latestForMm.country} - ${latestForMm.region})",
                        timestamp = latestForMm.updatedAt,
                        type = "matchmaker",
                        targetId = latestForMm.id,
                        isUnread = false
                    )
                )
            }
        }
        for (s in activeStories.take(4)) {
            items.add(
                AppNotificationItem(
                    id = "notif_story_${s.id}",
                    title = "✨ حالة يومية من ${s.authorName}",
                    subtitle = s.text.ifBlank { "صورة حالة يومية في ${s.country}" },
                    timestamp = s.createdAt,
                    type = "story",
                    targetId = s.id,
                    isUnread = false
                )
            )
        }
        items.sortedWith(
            compareByDescending<AppNotificationItem> { it.isUnread }
                .thenByDescending { it.timestamp }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setRequestedPortalTab(tab: String) {
        _requestedPortalTab.value = tab
    }

    /**
     * يتحقق من تسجيل الدخول وتأكيد الحساب قبل السماح بأي إجراء تواصل أو مراسلة أو نشر.
     * إذا كان زائراً أو غير مفعّل البريد، يفتح نافذة التنبيه الإجبارية فوراً.
     */
    fun requireVerifiedAuthThen(onAuthorized: () -> Unit) {
        if (repository.isAuthenticatedAndVerified()) {
            onAuthorized()
        } else {
            _showAuthGateModal.value = true
        }
    }

    fun dismissAuthGateModal() {
        _showAuthGateModal.value = false
    }

    fun dismissStoreReviewPrompt() {
        repository.markStoreReviewPromptSeen()
    }

    fun navigateToMemberAuthFromGate() {
        _showAuthGateModal.value = false
        _selectedProfileForSpotlight.value = null
        _activeConversationId.value = null
        _requestedPortalTab.value = "member"
        _activeBottomTab.value = BottomNavTab.ACCOUNT
    }

    fun selectBottomTab(tab: BottomNavTab) {
        if (tab == BottomNavTab.ADD) {
            requireVerifiedAuthThen {
                _editingProfile.value = null
                _showAddRequestModal.value = true
            }
            return
        }
        if (tab == BottomNavTab.MESSAGES) {
            requireVerifiedAuthThen {
                _selectedProfileForSpotlight.value = null
                _activeBottomTab.value = BottomNavTab.MESSAGES
                repository.triggerImmediateChatSync()
            }
            return
        }
        _activeConversationId.value = null
        _selectedProfileForSpotlight.value = null
        _activeBottomTab.value = tab
        if (tab == BottomNavTab.MATCHMAKERS) {
            _selectedQuickTab.value = HeaderQuickTab.MATCHMAKERS_DIRECTORY
        } else if (tab == BottomNavTab.OFFERS && _selectedQuickTab.value == HeaderQuickTab.MATCHMAKERS_DIRECTORY) {
            _selectedQuickTab.value = HeaderQuickTab.SUGGESTED
        }
    }

    fun selectQuickTab(tab: HeaderQuickTab) {
        _activeConversationId.value = null
        _selectedQuickTab.value = tab
        _selectedProfileForSpotlight.value = null
        if (tab == HeaderQuickTab.MATCHMAKERS_DIRECTORY) {
            _activeBottomTab.value = BottomNavTab.MATCHMAKERS
        } else {
            _activeBottomTab.value = BottomNavTab.OFFERS
        }
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setGenderFilter(g: String) {
        _genderFilter.value = g
    }

    fun setCountryFilter(country: String) {
        _selectedCountry.value = country
        _selectedCity.value = "all"
    }

    fun setCityFilter(city: String) {
        _selectedCity.value = city
    }

    fun setMaritalStatusFilter(status: String) {
        _maritalStatusFilter.value = status
    }

    fun setMarriageTypeFilter(type: String) {
        _marriageTypeFilter.value = type
    }

    fun setAgeRangeFilter(range: String) {
        _ageRangeFilter.value = range
    }

    fun resetAllFilters() {
        _searchQuery.value = ""
        _genderFilter.value = "all"
        _selectedCountry.value = "all"
        _selectedCity.value = "all"
        _selectedMatchmakerFilter.value = ""
        _maritalStatusFilter.value = "all"
        _marriageTypeFilter.value = "all"
        _ageRangeFilter.value = "all"
        _showFavoritesOnly.value = false
        _selectedQuickTab.value = HeaderQuickTab.SUGGESTED
    }

    fun toggleFollowMatchmaker(username: String) {
        val clean = username.trim().lowercase().removePrefix("@")
        viewModelScope.launch {
            repository.toggleFollowMatchmaker(username)
                .onSuccess { isNowFollowing ->
                    showToast(if (isNowFollowing) "تمت متابعة الخطابة @$clean 🔔" else "تم إلغاء متابعة @$clean")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث متابعة الخطابة في قاعدة البيانات")
                }
        }
    }

    private val storyPublishGuard = com.example.interactions.SafeSubmitGuard()
    val storyPublishState = storyPublishGuard.state

    fun publishStory(text: String, photoBase64: String, country: String, onSuccess: () -> Unit) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                storyPublishGuard.execute {
                    val res = repository.publishStory(text, photoBase64, country)
                    res.onSuccess {
                        onSuccess()
                        showToast("تم نشر قصتك بنجاح ✨")
                    }.onFailure { err ->
                        showToast(err.message ?: "يرجى كتابة نص الحالة أو إرفاق صورة")
                    }
                }
            }
        }
    }

    fun incrementStoryViews(story: StoryItem) {
        repository.incrementStoryViews(story)
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            repository.deleteStory(storyId)
                .onSuccess {
                    showToast("تم حذف الحالة اليومية نهائياً ✓")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر حذف الحالة اليومية من قاعدة البيانات")
                }
        }
    }

    fun contactStoryAuthor(story: StoryItem) {
        if (story.linkedProfileId.isNotBlank()) {
            val found = profiles.value.firstOrNull { it.id == story.linkedProfileId }
            if (found != null) {
                openProfileSpotlight(found)
                return
            }
        }
        if (story.authorRole == "matchmaker") {
            val cleanMm = story.authorId.removePrefix("mm_")
            filterByMatchmaker(cleanMm.ifBlank { story.authorName })
            return
        }
        val byAuthor = profiles.value.firstOrNull { it.ownerId == story.authorId }
        if (byAuthor != null) {
            openProfileSpotlight(byAuthor)
        } else {
            showToast("صاحب الحالة: ${story.authorName}")
        }
    }

    fun filterByMatchmaker(usernameOrName: String) {
        _activeConversationId.value = null
        _selectedMatchmakerFilter.value = usernameOrName
        _selectedQuickTab.value = HeaderQuickTab.MATCHMAKER_REQUESTS
        _activeBottomTab.value = BottomNavTab.OFFERS
        _selectedProfileForSpotlight.value = null
    }

    fun clearMatchmakerFilter() {
        _selectedMatchmakerFilter.value = ""
    }

    fun toggleFavoritesFilter() {
        _showFavoritesOnly.value = !_showFavoritesOnly.value
        if (_activeBottomTab.value != BottomNavTab.OFFERS) {
            _activeConversationId.value = null
            _activeBottomTab.value = BottomNavTab.OFFERS
        }
    }

    fun toggleFavorite(profileId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(profileId)
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث المفضلة في قاعدة البيانات")
                }
        }
    }

    fun toggleDarkMode() {
        repository.toggleDarkMode()
    }

    fun openProfileSpotlight(profile: MarriageProfile) {
        _selectedProfileForSpotlight.value = profile
    }

    fun openListingSpotlightByCode(listingCode: String) {
        val clean = listingCode.trim().removePrefix("#")
        if (clean.isBlank()) return
        val found = profiles.value.firstOrNull { it.id == clean }
        if (found != null) {
            _selectedProfileForSpotlight.value = found
        } else {
            showToast("الطلب رقم #$clean")
        }
    }

    fun closeProfileSpotlight() {
        _selectedProfileForSpotlight.value = null
    }

    fun openAddRequestModal(profileToEdit: MarriageProfile? = null) {
        if (profileToEdit == null && !isAdminLoggedIn.value && !platformSettings.value.allowNewPosts) {
            showToast("تم إيقاف نشر العروض الجديدة مؤقتاً من قِبل إدارة المنصة")
            return
        }
        requireVerifiedAuthThen {
            _editingProfile.value = profileToEdit
            _showAddRequestModal.value = true
        }
    }

    fun closeAddRequestModal() {
        _showAddRequestModal.value = false
        _editingProfile.value = null
    }

    fun openInternalChatWithProfile(profile: MarriageProfile) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                val conv = repository.startOrGetConversationForProfile(profile)
                if (conv != null) {
                    _selectedProfileForSpotlight.value = null
                    _activeConversationId.value = conv.id
                    _activeBottomTab.value = BottomNavTab.MESSAGES
                    repository.triggerImmediateChatSync()
                } else {
                    showToast("هذا طلبك الشخصي، لا يمكنك مراسلة نفسك")
                }
            }
        }
    }

    fun selectConversation(conversationId: String?) {
        if (conversationId == null) {
            _activeConversationId.value = null
            return
        }
        requireVerifiedAuthThen {
            _activeConversationId.value = conversationId
            viewModelScope.launch {
                repository.markConversationRead(conversationId)
                repository.fetchChatStateFromServer()
            }
        }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
        }
    }

    fun setChatFilterTab(tab: String) {
        _chatFilterTab.value = tab
    }

    private val chatSendGuard = com.example.interactions.SafeSubmitGuard()

    fun sendChatMessage(conversationId: String, text: String) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                chatSendGuard.execute {
                    repository.sendChatMessage(conversationId, text)
                        .onFailure { err ->
                            showToast(err.message ?: "تعذر إرسال الرسالة، يرجى المحاولة مرة أخرى")
                        }
                }
            }
        }
    }

    fun toggleBlockConversation(conversationId: String) {
        viewModelScope.launch {
            repository.toggleBlockConversation(conversationId)
                .onSuccess { nowBlocked ->
                    showToast(if (nowBlocked) "تم حظر المحادثة بنجاح 🔒" else "تم إلغاء حظر المحادثة ✓")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث حالة الحظر في قاعدة البيانات")
                }
        }
    }

    fun reportTarget(targetId: String, reason: String) {
        viewModelScope.launch {
            repository.reportConversationOrProfile(targetId, reason)
                .onSuccess {
                    showToast("تم إرسال البلاغ للإدارة للمراجعة الفورية ✓")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر إرسال البلاغ، يرجى المحاولة مرة أخرى")
                }
        }
    }

    suspend fun uploadPickedPhotoResult(uri: Uri): Result<String> {
        val cat = if (isAdminLoggedIn.value || currentMatchmaker.value != null) "admin_profile" else "profile"
        return repository.uploadMediaUriToStorage(uri, category = cat)
            .map { it.downloadUrl }
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر رفع الصورة إلى Supabase Storage")
            }
    }

    suspend fun uploadStoryPhotoResult(uri: Uri): Result<String> {
        return repository.uploadMediaUriToStorage(uri, category = "story")
            .map { it.downloadUrl }
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر رفع صورة الحالة إلى Supabase Storage")
            }
    }

    suspend fun compressPickedPhoto(uri: Uri): String? {
        return uploadPickedPhotoResult(uri).getOrNull()
    }

    suspend fun uploadStoryPhoto(uri: Uri): String? {
        return uploadStoryPhotoResult(uri).getOrNull()
    }

    suspend fun uploadChatPhoto(uri: Uri, conversationId: String): String? {
        return repository.uploadMediaUriToStorage(uri, category = "chat", conversationId = conversationId)
            .onFailure { err ->
                showToast(err.localizedMessage ?: "تعذر رفع صورة المحادثة إلى Supabase Storage")
            }
            .getOrNull()
            ?.downloadUrl
    }

    private val profilePublishGuard = com.example.interactions.SafeSubmitGuard()
    val profilePublishState = profilePublishGuard.state

    fun publishOrUpdateProfile(
        existingId: String?,
        name: String,
        age: Int,
        height: Int,
        weight: Int,
        gender: String,
        marriageType: String,
        maritalStatus: String,
        country: String,
        region: String,
        bio: String,
        photoBase64: String,
        photoPrivacy: String,
        whatsappCode: String,
        whatsappNumber: String,
        chatOnly: Boolean,
        asMatchmaker: MatchmakerAccount? = currentMatchmaker.value
    ) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                profilePublishGuard.execute {
                    val existingProfile = existingId?.let { idVal -> profiles.value.firstOrNull { it.id == idVal } }
                    val id = existingId?.takeIf { it.isNotBlank() } ?: generateSixDigitProfileId()
                    val isFemale = gender.equals("female", ignoreCase = true)
                    val now = currentIsoTimestamp()
                    val member = currentMember.value
                    val ownerUid = member?.id ?: repository.currentAuthenticatedUserIdOrNull() ?: ""

                    val effectivePrivacy = if (asMatchmaker != null && photoBase64.isNotBlank() && existingProfile == null) {
                        "public"
                    } else if (photoPrivacy == "hidden") {
                        "hidden"
                    } else {
                        "public"
                    }

                    val isAdminEdit = isAdminLoggedIn.value && existingProfile != null
                    val profile = MarriageProfile(
                        id = id,
                        name = name.trim().ifBlank {
                            if (asMatchmaker != null) "طلب موثق — ${asMatchmaker.displayName}"
                            else if (isFemale) "عروس تطلب عريس #$id" else "عريس يطلب عروس #$id"
                        },
                        age = age.coerceIn(18, 90),
                        height = height.coerceIn(130, 220),
                        weight = weight.coerceIn(35, 180),
                        marriageType = marriageType.ifBlank { "زواج مسيار شرعي" },
                        country = country.ifBlank { "السعودية" },
                        region = region.ifBlank { "الرياض" },
                        city = region.ifBlank { "الرياض" },
                        maritalStatus = maritalStatus.ifBlank {
                            if (isFemale) "مطلق / مطلقة" else "أعزب / عزباء"
                        },
                        bio = bio.trim(),
                        photoUrl = photoBase64,
                        photoVisible = effectivePrivacy != "hidden",
                        photoPrivacy = effectivePrivacy,
                        gender = if (isFemale) "female" else "male",
                        isFemale = isFemale,
                        isVerified = true,
                        role = if (isAdminEdit) existingProfile!!.role else if (asMatchmaker != null) "matchmaker" else if (isAdminLoggedIn.value) "admin" else "user",
                        status = "approved",
                        publisherType = if (isAdminEdit) existingProfile!!.publisherType else if (asMatchmaker != null) "matchmaker" else "member",
                        ownerId = if (isAdminEdit) existingProfile!!.ownerId.ifBlank { ownerUid } else ownerUid,
                        ownerEmail = if (isAdminEdit) existingProfile!!.ownerEmail else (member?.email?.lowercase() ?: ""),
                        whatsappCode = whatsappCode.ifBlank { getCountryDialCode(country) },
                        whatsappNumber = if (chatOnly) "" else whatsappNumber.trim(),
                        chatOnly = chatOnly,
                        matchmakerName = if (isAdminEdit) existingProfile!!.matchmakerName else (asMatchmaker?.displayName ?: ""),
                        matchmakerUsername = if (isAdminEdit) existingProfile!!.matchmakerUsername else (asMatchmaker?.cleanId ?: ""),
                        matchmakerPhone = if (isAdminEdit) existingProfile!!.matchmakerPhone else (asMatchmaker?.phone ?: ""),
                        createdAt = existingProfile?.createdAt?.ifBlank { now } ?: now,
                        approvedAt = existingProfile?.approvedAt?.ifBlank { now } ?: now,
                        publishedAt = existingProfile?.publishedAt?.ifBlank { now } ?: now,
                        updatedAt = now
                    )

                    val saveRes = repository.saveOrUpdateProfile(profile)
                    saveRes.onSuccess { savedProfile ->
                        _showAddRequestModal.value = false
                        _editingProfile.value = null
                        if (_selectedProfileForSpotlight.value?.id == savedProfile.id) {
                            _selectedProfileForSpotlight.value = savedProfile
                        }
                        showToast("تم نشر وحفظ الطلب رقم #${savedProfile.id} ومزامنته لحظياً مع الموقع ✨")
                    }.onFailure { err ->
                        showToast(err.message ?: "تعذر نشر الطلب الآن، يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى")
                    }
                }
            }
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            val ownerId = repository.currentAuthenticatedUserIdOrNull() ?: "admin"
            repository.deleteProfile(profileId, ownerId)
                .onSuccess {
                    if (_selectedProfileForSpotlight.value?.id == profileId) {
                        _selectedProfileForSpotlight.value = null
                    }
                    showToast("تم حذف الطلب رقم #$profileId نهائياً ✓")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر حذف الطلب رقم #$profileId من قاعدة البيانات")
                }
        }
    }

    fun toggleProfileVerification(profile: MarriageProfile) {
        viewModelScope.launch {
            val updated = profile.copy(
                isVerified = !profile.isVerified,
                status = "approved",
                updatedAt = currentIsoTimestamp()
            )
            repository.saveOrUpdateProfile(updated)
                .onSuccess { saved ->
                    if (_selectedProfileForSpotlight.value?.id == saved.id) {
                        _selectedProfileForSpotlight.value = saved
                    }
                    showToast("تم تحديث توثيق الطلب #${profile.id} ✓")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث توثيق الطلب #${profile.id}")
                }
        }
    }

    fun approveAllProfilesBulk() {
        viewModelScope.launch {
            val all = profiles.value
            var failedCount = 0
            var firstError: String? = null
            for (p in all) {
                if (!p.isVerified || p.status != "approved") {
                    repository.saveOrUpdateProfile(
                        p.copy(isVerified = true, status = "approved", updatedAt = currentIsoTimestamp())
                    ).onFailure { err ->
                        failedCount++
                        if (firstError == null) firstError = err.message
                    }
                }
            }
            if (failedCount == 0) {
                showToast("تم اعتماد وتوثيق جميع الطلبات بنجاح ✓")
            } else {
                showToast("تعذر تحديث $failedCount طلبات: ${firstError ?: "خطأ في الاتصال"}")
            }
        }
    }

    fun toggleProfilePhotoPrivacy(profile: MarriageProfile) {
        viewModelScope.launch {
            val nextPrivacy = if (profile.photoPrivacy == "hidden") "public" else "hidden"
            val updated = profile.copy(
                photoPrivacy = nextPrivacy,
                photoVisible = nextPrivacy == "public",
                updatedAt = currentIsoTimestamp()
            )
            repository.saveOrUpdateProfile(updated)
                .onSuccess { saved ->
                    if (_selectedProfileForSpotlight.value?.id == saved.id) {
                        _selectedProfileForSpotlight.value = saved
                    }
                    showToast(if (nextPrivacy == "public") "تم إظهار صورة الطلب #${profile.id}" else "تم إخفاء/تمويه صورة الطلب #${profile.id}")
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث خصوصية الصورة")
                }
        }
    }

    fun toggleProfileChatOnly(profile: MarriageProfile) {
        viewModelScope.launch {
            val nextChatOnly = !profile.chatOnly
            val updated = profile.copy(
                chatOnly = nextChatOnly,
                updatedAt = currentIsoTimestamp()
            )
            repository.saveOrUpdateProfile(updated)
                .onSuccess { saved ->
                    if (_selectedProfileForSpotlight.value?.id == saved.id) {
                        _selectedProfileForSpotlight.value = saved
                    }
                    showToast(
                        if (nextChatOnly) "تم قصر التواصل للطلب #${profile.id} على المحادثة الداخلية فقط 🔒"
                        else "تم السماح بالتواصل عبر المحادثة والواتساب للطلب #${profile.id} ✓"
                    )
                }
                .onFailure { err ->
                    showToast(err.message ?: "تعذر تحديث خيار التواصل")
                }
        }
    }

    private val adminLoginGuard = com.example.interactions.SafeSubmitGuard()

    fun loginAdmin(email: String, password: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            adminLoginGuard.execute {
                val res = repository.loginAdmin(email, password)
                res.onSuccess {
                    showToast("تم الدخول إلى لوحة الإدارة الشاملة بنجاح 🛡️")
                    onSuccess()
                }.onFailure { err ->
                    showToast(err.message ?: "بيانات دخول الإدارة غير صحيحة أو الحساب غير مصرح له")
                }
            }
        }
    }

    fun openAdminDashboard() {
        _selectedProfileForSpotlight.value = null
        _requestedPortalTab.value = "admin"
        _activeBottomTab.value = BottomNavTab.ACCOUNT
    }

    fun refreshAdminData() {
        viewModelScope.launch {
            repository.refreshAllNow(isUserInitiated = true)
            repository.fetchReportsFromSupabase()
            repository.fetchPlatformSettingsFromSupabase()
            repository.fetchChatStateFromServer()
            showToast("تم تحديث جميع بيانات لوحة الإدارة الحية ✓")
        }
    }

    fun setAllPhotosPrivacyBulk(hideAll: Boolean) {
        viewModelScope.launch {
            val nextPrivacy = if (hideAll) "hidden" else "public"
            val all = profiles.value
            var failedCount = 0
            var firstError: String? = null
            for (p in all) {
                if (p.photoPrivacy != nextPrivacy) {
                    repository.saveOrUpdateProfile(
                        p.copy(
                            photoPrivacy = nextPrivacy,
                            photoVisible = !hideAll,
                            updatedAt = currentIsoTimestamp()
                        )
                    ).onFailure { err ->
                        failedCount++
                        if (firstError == null) firstError = err.message
                    }
                }
            }
            if (failedCount == 0) {
                showToast(if (hideAll) "تم إخفاء/تمويه صور جميع العروض 🔒" else "تم إظهار صور جميع العروض 🖼️")
            } else {
                showToast("تعذر تحديث $failedCount عروض: ${firstError ?: "خطأ في الاتصال"}")
            }
        }
    }

    fun deleteMatchmaker(matchmakerId: String) {
        viewModelScope.launch {
            repository.deleteMatchmaker(matchmakerId)
                .onSuccess { showToast("تم حذف حساب الخطابة @$matchmakerId نهائياً ✓") }
                .onFailure { showToast(it.message ?: "تعذر حذف حساب الخطابة") }
        }
    }

    fun toggleMatchmakerArchive(matchmaker: MatchmakerAccount) {
        viewModelScope.launch {
            val updated = matchmaker.copy(isArchived = !matchmaker.isArchived, updatedAt = currentIsoTimestamp())
            repository.saveOrUpdateMatchmaker(updated)
                .onSuccess {
                    showToast(
                        if (updated.isArchived) "تم إيقاف/أرشفة حساب الخطابة ${updated.displayName}"
                        else "تم تفعيل وتوثيق حساب الخطابة ${updated.displayName} ✓"
                    )
                }
                .onFailure { showToast(it.message ?: "تعذر تحديث حالة الخطابة") }
        }
    }

    fun deleteConversationAdmin(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_activeConversationId.value == conversationId) {
                        _activeConversationId.value = null
                    }
                    showToast("تم حذف المحادثة ورسائلها نهائياً ✓")
                }
                .onFailure { showToast(it.message ?: "تعذر حذف المحادثة") }
        }
    }

    fun openAdminConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        _activeBottomTab.value = BottomNavTab.MESSAGES
        viewModelScope.launch {
            repository.fetchChatStateFromServer()
        }
    }

    fun updateReportStatus(reportId: String, status: String) {
        viewModelScope.launch {
            repository.updateReportStatus(reportId, status)
                .onSuccess { showToast("تم تحديث حالة البلاغ إلى ($status) ✓") }
                .onFailure { showToast(it.message ?: "تعذر تحديث البلاغ") }
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteReport(reportId)
                .onSuccess { showToast("تم حذف البلاغ نهائياً ✓") }
                .onFailure { showToast(it.message ?: "تعذر حذف البلاغ") }
        }
    }

    fun savePlatformSettings(settings: AdminPlatformSettings) {
        viewModelScope.launch {
            repository.savePlatformSettingsToSupabase(settings)
                .onSuccess { showToast("تم حفظ وتطبيق إعدادات المنصة الحية بنجاح ✨") }
                .onFailure { showToast(it.message ?: "تعذر حفظ إعدادات المنصة") }
        }
    }

    fun updateAdminPassword(currentPassword: String, newPassword: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.updateAdminPassword(currentPassword, newPassword)
                .onSuccess {
                    showToast("تم تحديث كلمة مرور الإدارة بنجاح 🔐")
                    onSuccess()
                }
                .onFailure { showToast(it.message ?: "تعذر تحديث كلمة المرور") }
        }
    }
}



