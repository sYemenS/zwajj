package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageUtils
import com.example.data.KhatabaRepository
import com.example.data.LiveChatRepository
import com.example.model.AdminPlatformSettings
import com.example.model.AdminReportItem
import com.example.model.AppNotificationItem
import com.example.model.ChatConversation
import com.example.model.ChatMessage
import com.example.model.LIVE_CHAT_LINK_FORBIDDEN_MESSAGE
import com.example.model.LiveChatMessage
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.model.MemberAccount
import com.example.model.QuickGuestSession
import com.example.model.StoryItem
import com.example.model.compareProfilesByTrendAndPhoto
import com.example.model.containsForbiddenLiveChatLink
import com.example.model.currentIsoTimestamp
import com.example.model.generateSixDigitProfileId
import com.example.model.getCountryDialCode
import com.example.model.parseIsoToMillis
import com.example.notifications.KhatabaNotificationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BottomNavTab {
    OFFERS,
    MATCHMAKERS,
    LIVE_CHAT,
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
    val liveChatRepository = LiveChatRepository(application.applicationContext)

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

    // حالة الدردشة المباشرة والدخول السريع
    val quickGuestSession: StateFlow<QuickGuestSession?> = liveChatRepository.quickGuestSession
    val isLiveChatLoading: StateFlow<Boolean> = liveChatRepository.isLoading
    val liveChatError: StateFlow<String?> = liveChatRepository.lastError
    val quickBannerDismissed: StateFlow<Boolean> = liveChatRepository.quickBannerDismissed

    private val _showQuickLoginDialog = MutableStateFlow(false)
    val showQuickLoginDialog: StateFlow<Boolean> = _showQuickLoginDialog.asStateFlow()

    private val _isQuickLoginSubmitting = MutableStateFlow(false)
    val isQuickLoginSubmitting: StateFlow<Boolean> = _isQuickLoginSubmitting.asStateFlow()

    private val _isLiveChatSending = MutableStateFlow(false)
    val isLiveChatSending: StateFlow<Boolean> = _isLiveChatSending.asStateFlow()

    private val _liveChatSnackbarMessage = MutableStateFlow<String?>(null)
    val liveChatSnackbarMessage: StateFlow<String?> = _liveChatSnackbarMessage.asStateFlow()

    private var pendingPrivateChatTarget: LiveChatMessage? = null

    companion object {
        const val OFFERS_PAGE_SIZE = KhatabaRepository.PROFILES_PAGE_SIZE
    }

    val isLoadingMoreProfiles: StateFlow<Boolean> = repository.isLoadingMoreProfiles
    val hasMoreRemoteProfiles: StateFlow<Boolean> = repository.hasMoreProfiles

    private val _visibleProfilesLimit = MutableStateFlow(OFFERS_PAGE_SIZE)

    val liveChatMessages: StateFlow<List<LiveChatMessage>> = combine(
        liveChatRepository.messages,
        liveChatRepository.blockedUserIds
    ) { allMessages, blockedIds ->
        if (blockedIds.isEmpty()) allMessages
        else allMessages.filterNot { it.senderId.isNotBlank() && it.senderId in blockedIds }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isAppInForeground = MutableStateFlow(true)
    private var lastObservedPrivateUserId: String = ""
    private var privateSessionStartMs: Long = System.currentTimeMillis()
    private var hasPrivateMessagesBaseline: Boolean = false
    private val seenPrivateMessageKeys = mutableSetOf<String>()
    private val publicSessionStartMs: Long = System.currentTimeMillis()
    private var hasPublicChatBaseline: Boolean = false
    private val seenPublicMessageKeys = mutableSetOf<String>()
    private var pendingNotificationConversationId: String? = null

    init {
        KhatabaNotificationManager.createNotificationChannels(application.applicationContext)
        liveChatRepository.reloadQuickGuestSession()
        repository.ensureInitialSupabaseSyncStarted()
        startSystemNotificationWatchers()
    }

    private fun startSystemNotificationWatchers() {
        // 1. مراقبة الرسائل الخاصة لإرسال إشعارات نظام حقيقية على قناة الرسائل الخاصة (IMPORTANCE_HIGH)
        viewModelScope.launch {
            conversations.collect { convList ->
                processPrivateMessageNotifications(convList)
                val pendingConvId = pendingNotificationConversationId
                if (!pendingConvId.isNullOrBlank() && repository.hasChatIdentity()) {
                    val matched = convList.firstOrNull {
                        it.id == pendingConvId || pendingConvId in it.allKnownConvIds()
                    }
                    if (matched != null) {
                        pendingNotificationConversationId = null
                        _selectedProfileForSpotlight.value = null
                        _activeBottomTab.value = BottomNavTab.MESSAGES
                        _activeConversationId.value = matched.id
                        KhatabaNotificationManager.cancelPrivateConversationNotification(
                            getApplication(),
                            matched.id
                        )
                        viewModelScope.launch {
                            repository.markConversationRead(matched.id)
                        }
                    }
                }
            }
        }

        // 2. مراقبة رسائل الدردشة العامة لإرسال إشعارات نظام مستقلة على قناة الدردشة العامة (IMPORTANCE_DEFAULT)
        viewModelScope.launch {
            combine(
                liveChatRepository.messages,
                liveChatRepository.blockedUserIds
            ) { allMessages, blockedIds ->
                if (blockedIds.isEmpty()) allMessages
                else allMessages.filterNot { it.senderId.isNotBlank() && it.senderId in blockedIds }
            }.collect { publicMsgs ->
                processPublicChatNotifications(publicMsgs)
            }
        }

        // 3. دورة مزامنة خفيفة للرسائل الخاصة والدردشة العامة حتى تصدر إشعارات النظام الفورية عند وصول رسائل جديدة
        viewModelScope.launch {
            liveChatRepository.fetchPublicChatMessages(limit = 30, silent = true)
            while (true) {
                val intervalMs = if (_isAppInForeground.value) 8_000L else 20_000L
                delay(intervalMs)
                if (repository.hasChatIdentity()) {
                    repository.fetchChatStateFromServer()
                }
                liveChatRepository.fetchPublicChatMessages(limit = 30, silent = true)
            }
        }
    }

    private fun processPrivateMessageNotifications(convList: List<ChatConversation>) {
        val ctx = getApplication<Application>().applicationContext
        val currentUid = repository.currentChatUserIdOrNull().orEmpty()
        if (currentUid != lastObservedPrivateUserId) {
            lastObservedPrivateUserId = currentUid
            privateSessionStartMs = System.currentTimeMillis()
            hasPrivateMessagesBaseline = false
            seenPrivateMessageKeys.clear()
        }
        if (currentUid.isBlank()) return

        if (!hasPrivateMessagesBaseline) {
            if (convList.isEmpty()) return
            hasPrivateMessagesBaseline = true
            val baselineKeys = mutableListOf<String>()
            val activeConvId = _activeConversationId.value
            val isForegroundOnMessages = _isAppInForeground.value && _activeBottomTab.value == BottomNavTab.MESSAGES

            for (conv in convList) {
                val isViewingThisConversation = isForegroundOnMessages &&
                    !activeConvId.isNullOrBlank() &&
                    (activeConvId == conv.id || activeConvId in conv.allKnownConvIds())

                if (conv.messages.isNotEmpty()) {
                    var freshIncomingToNotify: ChatMessage? = null
                    for (msg in conv.messages) {
                        val key = buildPrivateMessageKey(conv.id, msg)
                        seenPrivateMessageKeys.add(key)
                        baselineKeys.add(key)
                        val msgTimeMs = parseIsoToMillis(msg.createdAt)
                        if (!conv.isBlocked &&
                            msgTimeMs > privateSessionStartMs &&
                            !isMessageFromCurrentUser(msg) &&
                            !isViewingThisConversation &&
                            !KhatabaNotificationManager.isPrivateMessageNotified(ctx, key)
                        ) {
                            freshIncomingToNotify = msg
                        }
                    }
                    if (freshIncomingToNotify != null) {
                        val senderName = resolvePrivateSenderName(conv, freshIncomingToNotify)
                        val msgTimeMs = parseIsoToMillis(freshIncomingToNotify.createdAt)
                            .takeIf { it > 0L } ?: System.currentTimeMillis()
                        KhatabaNotificationManager.showPrivateMessageNotification(
                            context = ctx,
                            conversationId = conv.id,
                            senderName = senderName,
                            rawMessageText = freshIncomingToNotify.text,
                            timestampMs = msgTimeMs
                        )
                    }
                } else if (conv.lastMessage.isNotBlank()) {
                    val fallbackKey = buildConversationFallbackKey(conv)
                    seenPrivateMessageKeys.add(fallbackKey)
                    baselineKeys.add(fallbackKey)
                }
            }
            KhatabaNotificationManager.markPrivateMessagesNotified(ctx, baselineKeys)
            return
        }

        val activeConvId = _activeConversationId.value
        val isForegroundOnMessages = _isAppInForeground.value && _activeBottomTab.value == BottomNavTab.MESSAGES
        val newlyHandledKeys = mutableListOf<String>()

        for (conv in convList) {
            if (conv.isBlocked) continue
            val isViewingThisConversation = isForegroundOnMessages &&
                !activeConvId.isNullOrBlank() &&
                (activeConvId == conv.id || activeConvId in conv.allKnownConvIds())

            if (conv.messages.isNotEmpty()) {
                val unseenIncoming = mutableListOf<ChatMessage>()
                for (msg in conv.messages) {
                    val key = buildPrivateMessageKey(conv.id, msg)
                    if (key in seenPrivateMessageKeys) continue
                    seenPrivateMessageKeys.add(key)
                    newlyHandledKeys.add(key)

                    if (isMessageFromCurrentUser(msg)) continue
                    if (KhatabaNotificationManager.isPrivateMessageNotified(ctx, key)) continue
                    if (isViewingThisConversation) continue

                    unseenIncoming.add(msg)
                }

                val latestIncoming = unseenIncoming.lastOrNull()
                if (latestIncoming != null) {
                    val senderName = resolvePrivateSenderName(conv, latestIncoming)
                    val msgTimeMs = parseIsoToMillis(latestIncoming.createdAt)
                        .takeIf { it > 0L } ?: System.currentTimeMillis()
                    KhatabaNotificationManager.showPrivateMessageNotification(
                        context = ctx,
                        conversationId = conv.id,
                        senderName = senderName,
                        rawMessageText = latestIncoming.text,
                        timestampMs = msgTimeMs
                    )
                }
            } else if (conv.lastMessage.isNotBlank() && conv.unreadCount > 0) {
                val fallbackKey = buildConversationFallbackKey(conv)
                if (fallbackKey !in seenPrivateMessageKeys) {
                    seenPrivateMessageKeys.add(fallbackKey)
                    newlyHandledKeys.add(fallbackKey)
                    val isSelfLast = repository.isCurrentUserIdentifier(conv.lastSenderId)
                    if (!isSelfLast &&
                        !isViewingThisConversation &&
                        !KhatabaNotificationManager.isPrivateMessageNotified(ctx, fallbackKey)
                    ) {
                        val senderName = resolveOtherParticipantName(conv)
                        val msgTimeMs = parseIsoToMillis(conv.lastTimestamp)
                            .takeIf { it > 0L } ?: System.currentTimeMillis()
                        KhatabaNotificationManager.showPrivateMessageNotification(
                            context = ctx,
                            conversationId = conv.id,
                            senderName = senderName,
                            rawMessageText = conv.lastMessage,
                            timestampMs = msgTimeMs
                        )
                    }
                }
            }
        }

        if (newlyHandledKeys.isNotEmpty()) {
            KhatabaNotificationManager.markPrivateMessagesNotified(ctx, newlyHandledKeys)
        }
    }

    private fun processPublicChatNotifications(messages: List<LiveChatMessage>) {
        if (messages.isEmpty()) return
        val ctx = getApplication<Application>().applicationContext

        if (!hasPublicChatBaseline) {
            hasPublicChatBaseline = true
            val (myLiveSenderId, _, _) = resolveLiveChatSenderIdentity()
            val isViewingPublicChat = _isAppInForeground.value && _activeBottomTab.value == BottomNavTab.LIVE_CHAT
            val baselineKeys = mutableListOf<String>()
            var freshNotifiable: LiveChatMessage? = null
            for (msg in messages) {
                if (msg.isPending || msg.id.isBlank()) continue
                seenPublicMessageKeys.add(msg.id)
                baselineKeys.add(msg.id)
                val msgTimeMs = parseIsoToMillis(msg.createdAt)
                val isSelf = (myLiveSenderId.isNotBlank() && msg.senderId.equals(myLiveSenderId, ignoreCase = true)) ||
                    repository.isCurrentUserIdentifier(msg.senderId)
                if (msgTimeMs > publicSessionStartMs &&
                    !isSelf &&
                    !isViewingPublicChat &&
                    !KhatabaNotificationManager.isPublicMessageNotified(ctx, msg.id)
                ) {
                    freshNotifiable = msg
                }
            }
            if (freshNotifiable != null) {
                val msgTimeMs = parseIsoToMillis(freshNotifiable.createdAt)
                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                KhatabaNotificationManager.showPublicChatNotification(
                    context = ctx,
                    senderName = freshNotifiable.senderName,
                    rawMessageText = freshNotifiable.content,
                    hasImage = freshNotifiable.hasImage,
                    timestampMs = msgTimeMs
                )
            }
            KhatabaNotificationManager.markPublicMessagesNotified(ctx, baselineKeys)
            return
        }

        val (myLiveSenderId, _, _) = resolveLiveChatSenderIdentity()
        val isViewingPublicChat = _isAppInForeground.value && _activeBottomTab.value == BottomNavTab.LIVE_CHAT
        val newlyHandledKeys = mutableListOf<String>()
        var latestNotifiable: LiveChatMessage? = null

        for (msg in messages) {
            if (msg.isPending || msg.id.isBlank()) continue
            if (msg.id in seenPublicMessageKeys) continue
            seenPublicMessageKeys.add(msg.id)
            newlyHandledKeys.add(msg.id)

            val isSelf = (myLiveSenderId.isNotBlank() && msg.senderId.equals(myLiveSenderId, ignoreCase = true)) ||
                repository.isCurrentUserIdentifier(msg.senderId)
            if (isSelf) continue
            if (KhatabaNotificationManager.isPublicMessageNotified(ctx, msg.id)) continue
            if (isViewingPublicChat) continue

            latestNotifiable = msg
        }

        if (latestNotifiable != null) {
            val msgTimeMs = parseIsoToMillis(latestNotifiable.createdAt)
                .takeIf { it > 0L } ?: System.currentTimeMillis()
            KhatabaNotificationManager.showPublicChatNotification(
                context = ctx,
                senderName = latestNotifiable.senderName,
                rawMessageText = latestNotifiable.content,
                hasImage = latestNotifiable.hasImage,
                timestampMs = msgTimeMs
            )
        }

        if (newlyHandledKeys.isNotEmpty()) {
            KhatabaNotificationManager.markPublicMessagesNotified(ctx, newlyHandledKeys)
        }
    }

    private fun isMessageFromCurrentUser(msg: ChatMessage): Boolean {
        return repository.isCurrentUserIdentifier(msg.senderId) ||
            repository.isCurrentUserIdentifier(msg.senderEmail) ||
            repository.isCurrentUserIdentifier(msg.senderName)
    }

    private fun resolvePrivateSenderName(conv: ChatConversation, msg: ChatMessage): String {
        val direct = msg.senderName.trim()
        if (direct.isNotBlank() && !repository.isCurrentUserIdentifier(direct)) {
            return direct
        }
        val mapped = conv.resolvedParticipantNamesMap()[msg.senderId]?.trim().orEmpty()
        if (mapped.isNotBlank() && !repository.isCurrentUserIdentifier(mapped)) {
            return mapped
        }
        return resolveOtherParticipantName(conv)
    }

    private fun resolveOtherParticipantName(conv: ChatConversation): String {
        val aIsMine = repository.isCurrentUserIdentifier(conv.participantAId) ||
            repository.isCurrentUserIdentifier(conv.participantAEmail) ||
            repository.isCurrentUserIdentifier(conv.participantAName)
        val candidate = if (aIsMine) conv.participantBName else conv.participantAName
        return candidate.trim().ifBlank {
            conv.listingTitle.trim().ifBlank { "عضو" }
        }
    }

    private fun buildPrivateMessageKey(conversationId: String, msg: ChatMessage): String {
        return msg.id.trim().ifBlank {
            "${conversationId}_${msg.senderId}_${msg.createdAt}_${msg.text.hashCode()}"
        }
    }

    private fun buildConversationFallbackKey(conv: ChatConversation): String {
        return "conv_${conv.id}_${conv.lastTimestamp}_${conv.lastMessage.hashCode()}"
    }

    /**
     * توجيه المستخدم مباشرة عند الضغط على إشعار النظام الخارجي:
     * - إشعار الرسالة الخاصة يفتح المحادثة الخاصة مع المرسل مباشرة.
     * - إشعار الدردشة العامة يفتح شاشة الدردشة العامة مباشرة.
     */
    fun handleNotificationTap(notificationType: String?, conversationId: String?) {
        val ctx = getApplication<Application>().applicationContext
        when (notificationType) {
            KhatabaNotificationManager.TYPE_PUBLIC_CHAT -> {
                pendingNotificationConversationId = null
                _selectedProfileForSpotlight.value = null
                _activeConversationId.value = null
                _activeBottomTab.value = BottomNavTab.LIVE_CHAT
                KhatabaNotificationManager.cancelPublicChatNotification(ctx)
                refreshLiveChatMessages(silent = false)
            }
            KhatabaNotificationManager.TYPE_PRIVATE_MESSAGE -> {
                _selectedProfileForSpotlight.value = null
                if (repository.hasChatIdentity()) {
                    _activeBottomTab.value = BottomNavTab.MESSAGES
                    if (!conversationId.isNullOrBlank()) {
                        _activeConversationId.value = conversationId
                        KhatabaNotificationManager.cancelPrivateConversationNotification(ctx, conversationId)
                        viewModelScope.launch {
                            repository.markConversationRead(conversationId)
                            repository.fetchChatStateFromServer()
                        }
                    } else {
                        repository.triggerImmediateChatSync()
                    }
                } else {
                    pendingNotificationConversationId = conversationId
                    _showAuthGateModal.value = true
                }
            }
        }
    }

    fun refreshAllNow() {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        repository.refreshAllNow(isUserInitiated = true)
    }

    fun loadMoreProfiles() {
        val currentLimit = _visibleProfilesLimit.value
        val currentFilteredSize = filteredProfiles.value.size
        if (currentFilteredSize > currentLimit) {
            _visibleProfilesLimit.value = currentLimit + OFFERS_PAGE_SIZE
            return
        }
        if (hasMoreRemoteProfiles.value && !isLoadingMoreProfiles.value) {
            _visibleProfilesLimit.value = currentLimit + OFFERS_PAGE_SIZE
            viewModelScope.launch {
                repository.loadNextProfilesPage()
            }
        }
    }

    fun onAppResumed() {
        _isAppInForeground.value = true
        repository.onAppResumed()
        if (_activeBottomTab.value == BottomNavTab.LIVE_CHAT) {
            KhatabaNotificationManager.cancelPublicChatNotification(getApplication())
        } else if (_activeBottomTab.value == BottomNavTab.MESSAGES && !_activeConversationId.value.isNullOrBlank()) {
            KhatabaNotificationManager.cancelPrivateConversationNotification(
                getApplication(),
                _activeConversationId.value!!
            )
        }
    }

    fun onAppBackgrounded() {
        _isAppInForeground.value = false
        repository.flushPendingLocalSavesNow()
    }

    private val _isMigratingToSupabase = MutableStateFlow(false)
    val isMigratingToSupabase: StateFlow<Boolean> = _isMigratingToSupabase.asStateFlow()

    private val _migrationResultDialogMessage = MutableStateFlow<String?>(null)
    val migrationResultDialogMessage: StateFlow<String?> = _migrationResultDialogMessage.asStateFlow()

    fun dismissMigrationDialog() {
        _migrationResultDialogMessage.value = null
    }

    fun migrateFirestoreDataToSupabase() {
        if (!isAdminLoggedIn.value) {
            showToast("أداة الترحيل متاحة داخل لوحة الإدارة فقط 🔒")
            return
        }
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

    private val _updatingPhotoProfileId = MutableStateFlow<String?>(null)
    val updatingPhotoProfileId: StateFlow<String?> = _updatingPhotoProfileId.asStateFlow()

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
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.profiles.value)

    val paginatedProfiles: StateFlow<List<MarriageProfile>> = combine(
        filteredProfiles,
        _visibleProfilesLimit
    ) { list, limit ->
        if (list.size <= limit) list else list.take(limit)
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hasMoreProfilesToShow: StateFlow<Boolean> = combine(
        filteredProfiles,
        _visibleProfilesLimit,
        hasMoreRemoteProfiles
    ) { list, limit, hasRemote ->
        list.size > limit || hasRemote
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val totalUnreadMessagesCount: StateFlow<Int> = conversations
        .map { list -> list.sumOf { it.unreadCount } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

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
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    /**
     * يتحقق من وجود هوية دردشة (حساب مسجّل أو اسم «دخول سريع» محفوظ).
     * يُستخدم لقسم المراسلات الخاصة حتى يتمكن مستخدمو الدخول السريع أيضاً من استقبال وإرسال الرسائل الخاصة.
     */
    fun requireChatIdentityThen(onAuthorized: () -> Unit) {
        if (repository.hasChatIdentity()) {
            onAuthorized()
        } else {
            _showQuickLoginDialog.value = true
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
            if (repository.hasChatIdentity()) {
                _selectedProfileForSpotlight.value = null
                _activeBottomTab.value = BottomNavTab.MESSAGES
                repository.triggerImmediateChatSync()
            } else {
                _showAuthGateModal.value = true
            }
            return
        }
        if (tab == BottomNavTab.LIVE_CHAT) {
            _activeConversationId.value = null
            _selectedProfileForSpotlight.value = null
            _activeBottomTab.value = BottomNavTab.LIVE_CHAT
            KhatabaNotificationManager.cancelPublicChatNotification(getApplication())
            if (!hasLiveChatIdentity()) {
                _showQuickLoginDialog.value = true
            }
            refreshLiveChatMessages(silent = false)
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
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        if (tab == HeaderQuickTab.MATCHMAKERS_DIRECTORY) {
            _activeBottomTab.value = BottomNavTab.MATCHMAKERS
        } else {
            _activeBottomTab.value = BottomNavTab.OFFERS
        }
    }

    fun setSearchQuery(q: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _searchQuery.value = q
    }

    fun setGenderFilter(g: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _genderFilter.value = g
    }

    fun setCountryFilter(country: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _selectedCountry.value = country
        _selectedCity.value = "all"
    }

    fun setCityFilter(city: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _selectedCity.value = city
    }

    fun setMaritalStatusFilter(status: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _maritalStatusFilter.value = status
    }

    fun setMarriageTypeFilter(type: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _marriageTypeFilter.value = type
    }

    fun setAgeRangeFilter(range: String) {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
        _ageRangeFilter.value = range
    }

    fun resetAllFilters() {
        _visibleProfilesLimit.value = OFFERS_PAGE_SIZE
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
                        showToast("تم نشر القصة بنجاح وظهرت الآن لجميع الزوار والأعضاء ✨")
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
        requireChatIdentityThen {
            _activeConversationId.value = conversationId
            KhatabaNotificationManager.cancelPrivateConversationNotification(getApplication(), conversationId)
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
        requireChatIdentityThen {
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
                        showToast(
                            if (existingProfile != null) "تم حفظ تعديلات الطلب #${savedProfile.id} في Supabase بنجاح ✓"
                            else "تم حفظ ونشر الطلب #${savedProfile.id} للجميع بنجاح ✨"
                        )
                    }.onFailure { err ->
                        showToast(err.message ?: "تعذر نشر الطلب الآن، يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى")
                    }
                }
            }
        }
    }

    /**
     * تغيير صورة أي طلب مباشرة (للإدارة أو لصاحب الطلب) ورفعها إلى Supabase Storage وتحديث السجل في Supabase فوراً.
     */
    fun replaceProfilePhotoDirect(profile: MarriageProfile, imageUri: Uri) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                _updatingPhotoProfileId.value = profile.id
                try {
                    val uploadRes = repository.uploadMediaUriToStorage(imageUri, category = "profile")
                    val uploaded = uploadRes.getOrElse { err ->
                        showToast("فشل رفع الصورة الجديدة: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}")
                        return@launch
                    }
                    val updatedProfile = profile.copy(
                        photoUrl = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        photoMimeType = uploaded.mimeType,
                        photoSizeBytes = uploaded.sizeBytes,
                        avatar = uploaded.downloadUrl,
                        photoPrivacy = "public",
                        photoVisible = true,
                        updatedAt = currentIsoTimestamp()
                    )
                    repository.saveOrUpdateProfile(updatedProfile)
                        .onSuccess { saved ->
                            if (_selectedProfileForSpotlight.value?.id == saved.id) {
                                _selectedProfileForSpotlight.value = saved
                            }
                            showToast("تم تغيير وحفظ صورة الطلب #${saved.id} بنجاح 📸✓")
                        }
                        .onFailure { err ->
                            showToast(err.message ?: "تعذر حفظ الصورة الجديدة في Supabase")
                        }
                } finally {
                    if (_updatingPhotoProfileId.value == profile.id) {
                        _updatingPhotoProfileId.value = null
                    }
                }
            }
        }
    }

    /**
     * إزالة صورة أي طلب نهائياً من Supabase (للإدارة أو لصاحب الطلب).
     */
    fun removeProfilePhotoDirect(profile: MarriageProfile) {
        requireVerifiedAuthThen {
            viewModelScope.launch {
                _updatingPhotoProfileId.value = profile.id
                try {
                    val updatedProfile = profile.copy(
                        photoUrl = "",
                        storagePath = "",
                        avatar = "",
                        photoPrivacy = "public",
                        photoVisible = false,
                        updatedAt = currentIsoTimestamp()
                    )
                    repository.saveOrUpdateProfile(updatedProfile)
                        .onSuccess { saved ->
                            if (_selectedProfileForSpotlight.value?.id == saved.id) {
                                _selectedProfileForSpotlight.value = saved
                            }
                            showToast("تمت إزالة صورة الطلب #${saved.id} وحفظ التعديل ✓")
                        }
                        .onFailure { err ->
                            showToast(err.message ?: "تعذر إزالة الصورة من Supabase")
                        }
                } finally {
                    if (_updatingPhotoProfileId.value == profile.id) {
                        _updatingPhotoProfileId.value = null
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

    // =========================================================================
    // قسم الدردشة المباشرة (public_chat_messages) والدخول السريع (users)
    // =========================================================================

    fun hasLiveChatIdentity(): Boolean {
        return currentMember.value != null ||
            currentMatchmaker.value != null ||
            isAdminLoggedIn.value ||
            liveChatRepository.hasSavedQuickGuestSession()
    }

    fun isUsingQuickGuestOnly(): Boolean {
        return currentMember.value == null &&
            currentMatchmaker.value == null &&
            !isAdminLoggedIn.value &&
            liveChatRepository.hasSavedQuickGuestSession()
    }

    fun resolveLiveChatSenderIdentity(): Triple<String, String, String> {
        val member = currentMember.value
        val matchmaker = currentMatchmaker.value
        val quick = quickGuestSession.value ?: liveChatRepository.reloadQuickGuestSession()
        return when {
            isAdminLoggedIn.value -> Triple(
                repository.currentAuthenticatedUserIdOrNull() ?: "admin_official",
                "إدارة المنصة",
                "admin"
            )
            matchmaker != null -> Triple(
                "mm_${matchmaker.cleanId}",
                matchmaker.displayName.ifBlank { matchmaker.cleanId },
                "matchmaker"
            )
            member != null -> Triple(
                member.id,
                member.name.ifBlank { "عضو" },
                "member"
            )
            quick != null -> Triple(
                quick.userId,
                quick.displayName,
                "member"
            )
            else -> Triple("", "", "member")
        }
    }

    fun clearLiveChatSnackbar() {
        _liveChatSnackbarMessage.value = null
    }

    fun showLiveChatSnackbar(message: String) {
        _liveChatSnackbarMessage.value = message
    }

    fun openQuickLoginDialog() {
        if (!hasLiveChatIdentity()) {
            _showQuickLoginDialog.value = true
        }
    }

    fun dismissQuickLoginDialog() {
        _showQuickLoginDialog.value = false
        pendingPrivateChatTarget = null
    }

    fun submitQuickLogin(displayName: String) {
        if (_isQuickLoginSubmitting.value) return
        viewModelScope.launch {
            _isQuickLoginSubmitting.value = true
            try {
                liveChatRepository.registerQuickGuest(displayName)
                    .onSuccess { session ->
                        _showQuickLoginDialog.value = false
                        showToast("أهلاً بك ${session.displayName} في الدردشة المباشرة ✨")
                        liveChatRepository.syncBlockedUsersFromSupabase(session.userId)
                        repository.mergeConversationsAndMessages(persistToPrefs = false)
                        repository.fetchChatStateFromServer()
                        val pendingTarget = pendingPrivateChatTarget
                        pendingPrivateChatTarget = null
                        if (pendingTarget != null) {
                            startPrivateChatFromLiveChat(pendingTarget)
                        }
                    }
                    .onFailure { err ->
                        showLiveChatSnackbar(err.message ?: "يرجى كتابة اسم مستعار من حرفين على الأقل")
                    }
            } finally {
                _isQuickLoginSubmitting.value = false
            }
        }
    }

    /**
     * فتح أو إنشاء محادثة خاصة فورية مع أي مشارك من الدردشة المباشرة داخل قسم «المراسلات»
     * وحفظها فعلياً في جدول `conversations` في Supabase.
     * إذا لم يكن للمستخدم الحالي هوية بعد، تُفتح نافذة «دخول سريع» أولاً ثم تُكمل الفتح تلقائياً.
     */
    fun startPrivateChatFromLiveChat(message: LiveChatMessage) {
        if (!hasLiveChatIdentity()) {
            pendingPrivateChatTarget = message
            _showQuickLoginDialog.value = true
            return
        }
        viewModelScope.launch {
            repository.startOrGetDirectPrivateConversation(
                otherUserId = message.senderId,
                otherUserName = message.senderName,
                otherUserRole = message.normalizedRole,
                otherUserAvatar = message.senderAvatar
            ).onSuccess { conv ->
                _selectedProfileForSpotlight.value = null
                _activeConversationId.value = conv.id
                _activeBottomTab.value = BottomNavTab.MESSAGES
                repository.fetchChatStateFromServer()
            }.onFailure { err ->
                showLiveChatSnackbar(err.message ?: "تعذر فتح المحادثة الخاصة، يرجى المحاولة مرة أخرى")
            }
        }
    }

    fun refreshLiveChatMessages(silent: Boolean = false) {
        viewModelScope.launch {
            val (senderId, _, _) = resolveLiveChatSenderIdentity()
            if (senderId.isNotBlank() && !silent) {
                liveChatRepository.syncBlockedUsersFromSupabase(senderId)
            }
            liveChatRepository.fetchPublicChatMessages(limit = 50, silent = silent)
        }
    }

    fun sendLiveChatMessage(
        content: String,
        replyTo: LiveChatMessage?,
        onSent: () -> Unit
    ) {
        if (!hasLiveChatIdentity()) {
            _showQuickLoginDialog.value = true
            return
        }
        if (_isLiveChatSending.value) return

        val cleanText = content.trim()
        if (cleanText.isBlank()) return

        if (containsForbiddenLiveChatLink(cleanText)) {
            showLiveChatSnackbar(LIVE_CHAT_LINK_FORBIDDEN_MESSAGE)
            return
        }

        viewModelScope.launch {
            _isLiveChatSending.value = true
            try {
                val (senderId, senderName, senderRole) = resolveLiveChatSenderIdentity()
                val member = currentMember.value
                val matchmaker = currentMatchmaker.value
                val senderAvatar = member?.avatarUrl.orEmpty()
                val senderGender = member?.gender.orEmpty().ifBlank {
                    if (matchmaker != null) "female" else ""
                }
                val senderCountry = member?.country.orEmpty()

                liveChatRepository.sendMessage(
                    senderId = senderId,
                    senderName = senderName,
                    senderRole = senderRole,
                    senderAvatar = senderAvatar,
                    senderGender = senderGender,
                    senderCountry = senderCountry,
                    text = cleanText,
                    replyTo = replyTo
                ).onSuccess {
                    onSent()
                }.onFailure { err ->
                    showLiveChatSnackbar(err.message ?: "تعذر إرسال الرسالة، يرجى التحقق من الإنترنت")
                }
            } finally {
                _isLiveChatSending.value = false
            }
        }
    }

    fun reportLiveChatMessage(message: LiveChatMessage, reason: String) {
        viewModelScope.launch {
            val (reporterId, reporterName, _) = resolveLiveChatSenderIdentity()
            liveChatRepository.submitBlockOrReport(
                reporterId = reporterId,
                reporterName = reporterName,
                targetMessage = message,
                actionType = "report",
                reason = reason
            ).onSuccess {
                showLiveChatSnackbar("تم إرسال البلاغ بنجاح وحفظه للمراجعة ✓")
            }.onFailure { err ->
                showLiveChatSnackbar(err.message ?: "تعذر حفظ البلاغ، يرجى المحاولة مرة أخرى")
            }
        }
    }

    fun blockLiveChatUser(message: LiveChatMessage) {
        viewModelScope.launch {
            val (reporterId, reporterName, _) = resolveLiveChatSenderIdentity()
            liveChatRepository.submitBlockOrReport(
                reporterId = reporterId,
                reporterName = reporterName,
                targetMessage = message,
                actionType = "block",
                reason = "حظر مستخدم من الدردشة المباشرة"
            ).onSuccess {
                showLiveChatSnackbar("تم حظر ${message.senderName} وإخفاء جميع رسائله 🚫")
            }.onFailure { err ->
                showLiveChatSnackbar("تم إخفاء رسائل ${message.senderName} محلياً (${err.message ?: "تحقق من الشبكة"})")
            }
        }
    }

    fun deleteLiveChatMessageAdmin(messageId: String) {
        if (!isAdminLoggedIn.value) return
        viewModelScope.launch {
            liveChatRepository.deleteMessageAdmin(messageId)
                .onSuccess { showLiveChatSnackbar("تم حذف الرسالة من الدردشة المباشرة ✓") }
                .onFailure { err -> showLiveChatSnackbar(err.message ?: "تعذر حذف الرسالة") }
        }
    }

    fun dismissQuickLoginBanner() {
        liveChatRepository.dismissQuickBanner()
    }

    fun goToAccountFromLiveChat() {
        _requestedPortalTab.value = "member"
        _activeBottomTab.value = BottomNavTab.ACCOUNT
    }
}



