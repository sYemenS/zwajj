package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.net.Uri
import com.example.R
import com.example.auth.AdminAuthSecurity
import com.example.media.LegacyMediaMigrationManager
import com.example.media.MediaManager
import com.example.supabase.SupabaseClient
import com.example.media.UploadedMedia
import com.example.model.AdminPlatformSettings
import com.example.model.AdminReportItem
import com.example.model.ChatConversation
import com.example.model.ChatMessage
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.model.MemberAccount
import com.example.model.StoryItem
import com.example.model.compareProfilesByTrendAndPhoto
import com.example.model.currentIsoTimestamp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class EmailNotVerifiedException(val email: String) : Exception(
    "⚠️ لم يتم تفعيل حسابك بعد! لقد أرسلنا رابط التأكيد إلى بريدك الإلكتروني (يرجى فحص صندوق الوارد أو البريد المهمل Spam/Junk والضغط على الرابط لتفعيل الحساب)."
)

class KhatabaRepository(private val context: Context) {

    companion object {
        private const val TAG = "KhatabaRepository"
        const val NAMED_DATABASE_ID = "ai-studio-khatabamisyar-f77330c6-9c65-4a98-9af0-263a0d7a12c0"
        const val TWNEW_WEB_CLIENT_ID = "626163557448-otg9vklnv5dhr38m9hqevjc7b3cs4ar7.apps.googleusercontent.com"

        // المفاتيح الدائمة الإجبارية لحفظ المحادثات والرسائل وجلسة الدخول في الهاتف
        const val PREF_CHAT_CONVS = "khataba_chat_convs_v1"
        const val PREF_CHAT_MSGS = "khataba_chat_msgs_v1"
        const val PREF_MEMBER_SESSION = "khataba_member_session"

        // حجم الدفعة للتحميل التدريجي من Supabase (30 عنصراً في كل دفعة)
        const val PROFILES_PAGE_SIZE = 30
        private const val MAX_PAGINATED_PROFILES_CAP = 450

        // أعلام تجميع الحفظ المحلي دفعة واحدة (Batch) لمنع تكرار الكتابة على القرص ومنع ANR
        private const val DIRTY_CHAT_STATE = 1 shl 0
        private const val DIRTY_LOCAL_PROFILES = 1 shl 1
        private const val DIRTY_REMOTE_PROFILES = 1 shl 2
        private const val DIRTY_LOCAL_STORIES = 1 shl 3
        private const val DIRTY_REMOTE_STORIES = 1 shl 4
        private const val DIRTY_MATCHMAKERS = 1 shl 5

        const val PRODUCTION_SERVER_URL = "https://khataba-misyar.ai.studio"

        val SERVER_ENDPOINTS = listOf(
            PRODUCTION_SERVER_URL
        )

        @Synchronized
        fun ensureDefaultFirebaseApp(context: Context): FirebaseApp? {
            return try {
                val appCtx = context.applicationContext ?: context
                if (FirebaseApp.getApps(appCtx).isEmpty()) {
                    FirebaseApp.initializeApp(appCtx)
                }
                FirebaseApp.getInstance()
            } catch (e: Exception) {
                Log.w(TAG, "ensureDefaultFirebaseApp warning: ${e.message}")
                null
            }
        }
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("khataba_native_prefs", Context.MODE_PRIVATE)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val customFirebaseApp: FirebaseApp?
        get() = ensureDefaultFirebaseApp(context)

    private val firestore: FirebaseFirestore? by lazy {
        initCustomFirestore()
    }

    private val firebaseAuth: FirebaseAuth?
        get() = try {
            val app = ensureDefaultFirebaseApp(context)
            if (app != null) FirebaseAuth.getInstance(app) else FirebaseAuth.getInstance()
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth init warning: ${e.message}")
            null
        }

    private var profilesListener: ListenerRegistration? = null
    private var matchmakersListener: ListenerRegistration? = null
    private var conversationsListener: ListenerRegistration? = null
    private var sentMessagesListener: ListenerRegistration? = null
    private var receivedMessagesListener: ListenerRegistration? = null
    private var storiesListener: ListenerRegistration? = null

    private val apiProfilesMap = mutableMapOf<String, MarriageProfile>()
    private val firestoreProfilesMap = mutableMapOf<String, MarriageProfile>()
    private val localProfilesMap = mutableMapOf<String, MarriageProfile>()
    private val deletedProfileIds = mutableSetOf<String>()

    private val firestoreMatchmakersMap = linkedMapOf<String, MatchmakerAccount>()
    private val autoRecoveryRunning = AtomicBoolean(false)
    @Volatile
    private var lastFirestoreQuotaBlockedMillis: Long = 0L

    private val localStoriesMap = linkedMapOf<String, StoryItem>()
    private val apiStoriesMap = linkedMapOf<String, StoryItem>()
    private val firestoreStoriesMap = linkedMapOf<String, StoryItem>()
    private val deletedStoryIds = mutableSetOf<String>()

    // خرائط المحادثات والرسائل الدائمة من المصادر الثلاثة: (التخزين المحلي + السيرفر + Firestore)
    private val localConversationsMap = linkedMapOf<String, ChatConversation>()
    private val apiConversationsMap = linkedMapOf<String, ChatConversation>()
    private val firestoreConversationsMap = linkedMapOf<String, ChatConversation>()

    private val localMessagesMap = linkedMapOf<String, ChatMessage>()
    private val apiMessagesMap = linkedMapOf<String, ChatMessage>()
    private val firestoreMessagesMap = linkedMapOf<String, ChatMessage>()

    private val _profiles = MutableStateFlow<List<MarriageProfile>>(emptyList())
    val profiles: StateFlow<List<MarriageProfile>> = _profiles.asStateFlow()

    private val _matchmakers = MutableStateFlow<List<MatchmakerAccount>>(emptyList())
    val matchmakers: StateFlow<List<MatchmakerAccount>> = _matchmakers.asStateFlow()

    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _stories = MutableStateFlow<List<StoryItem>>(emptyList())
    val stories: StateFlow<List<StoryItem>> = _stories.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _followedMatchmakers = MutableStateFlow<Set<String>>(emptySet())
    val followedMatchmakers: StateFlow<Set<String>> = _followedMatchmakers.asStateFlow()

    private val _isDarkMode = MutableStateFlow(true)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _currentMember = MutableStateFlow<MemberAccount?>(null)
    val currentMember: StateFlow<MemberAccount?> = _currentMember.asStateFlow()

    private val _currentMatchmaker = MutableStateFlow<MatchmakerAccount?>(null)
    val currentMatchmaker: StateFlow<MatchmakerAccount?> = _currentMatchmaker.asStateFlow()

    private val _isAdminLoggedIn = MutableStateFlow(false)
    val isAdminLoggedIn: StateFlow<Boolean> = _isAdminLoggedIn.asStateFlow()

    private val _adminSessionEmail = MutableStateFlow("")
    val adminSessionEmail: StateFlow<String> = _adminSessionEmail.asStateFlow()
    private val _adminSessionUid = MutableStateFlow("")

    private val _reports = MutableStateFlow<List<AdminReportItem>>(emptyList())
    val reports: StateFlow<List<AdminReportItem>> = _reports.asStateFlow()

    private val _platformSettings = MutableStateFlow(AdminPlatformSettings())
    val platformSettings: StateFlow<AdminPlatformSettings> = _platformSettings.asStateFlow()

    private val _pendingVerificationEmail = MutableStateFlow<String?>(null)
    val pendingVerificationEmail: StateFlow<String?> = _pendingVerificationEmail.asStateFlow()

    private val _shouldShowStoreReviewPrompt = MutableStateFlow(false)
    val shouldShowStoreReviewPrompt: StateFlow<Boolean> = _shouldShowStoreReviewPrompt.asStateFlow()

    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _isLoadingMoreProfiles = MutableStateFlow(false)
    val isLoadingMoreProfiles: StateFlow<Boolean> = _isLoadingMoreProfiles.asStateFlow()

    private val _hasMoreProfiles = MutableStateFlow(true)
    val hasMoreProfiles: StateFlow<Boolean> = _hasMoreProfiles.asStateFlow()

    @Volatile
    private var nextProfilesOffset: Int = 0

    @Volatile
    private var profilesUseIdOrder: Boolean = true

    private val pendingPrefsDirtyFlags = AtomicInteger(0)
    private val prefsBatchMutex = Mutex()
    private val prefsBatchScheduleLock = Any()
    private var prefsBatchJob: Job? = null

    @Volatile
    private var lastSuccessfulSyncMillis: Long = 0L

    private val initialSupabaseSyncStarted = AtomicBoolean(false)

    @Volatile
    private var lastProfilesFetchError: String? = null

    @Volatile
    private var lastMatchmakersFetchError: String? = null

    @Volatile
    private var lastStoriesFetchError: String? = null

    private var pendingRegistrationDraft: MemberAccount? = null

    private fun buildCombinedSyncError(): String? {
        val parts = mutableListOf<String>()
        lastProfilesFetchError?.takeIf { it.isNotBlank() }?.let { parts.add("العروض (profiles): $it") }
        lastMatchmakersFetchError?.takeIf { it.isNotBlank() }?.let { parts.add("الخطابات (matchmakers): $it") }
        lastStoriesFetchError?.takeIf { it.isNotBlank() }?.let { parts.add("القصص (stories): $it") }
        return if (parts.isEmpty()) null else parts.joinToString("\n")
    }

    private val isSyncInProgress = AtomicBoolean(false)
    private val profilesFetchMutex = Mutex()
    @Volatile
    private var lastProfilesFetchSuccessMillis: Long = 0L

    fun ensureInitialSupabaseSyncStarted() {
        if (initialSupabaseSyncStarted.compareAndSet(false, true)) {
            repoScope.launch {
                syncAllFromServer(withRetry = true)
            }
        }
    }

    fun triggerStoreReviewPromptIfFirstTime() {
        val alreadySeen = prefs.getBoolean("has_seen_store_review_prompt", false)
        if (!alreadySeen) {
            prefs.edit().putBoolean("has_seen_store_review_prompt", true).apply()
            _shouldShowStoreReviewPrompt.value = true
        }
    }

    fun markStoreReviewPromptSeen() {
        prefs.edit().putBoolean("has_seen_store_review_prompt", true).apply()
        _shouldShowStoreReviewPrompt.value = false
    }

    init {
        // 0. تهيئة FirebaseApp للمصادقة فقط
        ensureDefaultFirebaseApp(context)

        // 1. تحميل الإعدادات الخفيفة وجلسة الدخول فوراً دون أي حظر للخيط الرئيسي
        loadLightweightSessionPreferences()

        // 2. تحميل البيانات المخزنة محلياً (JSON) في خيط خلفي IO لمنع التهنيق (ANR) عند فتح التطبيق ثم بدء المزامنة الحية
        repoScope.launch {
            loadHeavyCachedDataOnIo()
            rebuildMergedProfiles()
            rebuildMergedStories()
            mergeConversationsAndMessages(persistToPrefs = false)

            if (_profiles.value.isNotEmpty()) {
                _isInitialLoading.value = false
            }

            // 3. الجلب الفوري والمباشر لأول دفعة (30 عنصراً) من العروض والخطابات والقصص من Supabase
            ensureInitialSupabaseSyncStarted()

            // 4. التحقق من جلسة Firebase Auth في مسار خلفي مستقل دون تعطيل تحميل البيانات من Supabase
            verifyExistingFirebaseSessionOnLaunch()
            if (hasChatIdentity()) {
                fetchChatStateFromServer()
            }
            if (isAuthenticatedAndVerified()) {
                fetchUserInteractionsFromSupabase()
            }
            runLegacyMediaMigrationAndCleanup()
        }
    }

    /**
     * رفع صورة تم اختيارها من المعرض إلى Firebase Storage عبر MediaManager وإرجاع UploadedMedia (رابط HTTPS + storagePath).
     */
    suspend fun uploadMediaUriToStorage(
        uri: Uri,
        category: String = "profile",
        conversationId: String = ""
    ): Result<UploadedMedia> = withContext(Dispatchers.IO) {
        val fbUid = firebaseAuth?.currentUser?.uid?.trim().orEmpty()
        val effectiveUid = fbUid.ifBlank { currentAuthenticatedUserIdOrNull().orEmpty() }.ifBlank { "user_guest" }
        val isAdminOrMatchmaker = _isAdminLoggedIn.value || _currentMatchmaker.value != null
        when (category.lowercase(Locale.ROOT)) {
            "story", "stories" -> MediaManager.uploadStoryMedia(context, uri, effectiveUid)
            "chat", "message", "messages" -> MediaManager.uploadChatMedia(
                context = context,
                uri = uri,
                conversationId = conversationId.ifBlank { "conv_general" },
                uid = effectiveUid
            )
            "admin" -> MediaManager.uploadAdminMedia(context, uri, effectiveUid)
            else -> MediaManager.uploadProfilePhoto(context, uri, effectiveUid)
        }
    }

    /**
     * جمع جميع مسارات التخزين السحابي المستخدمة حالياً لمنع حذف ملف لا يزال مرتبطاً بسجل آخر.
     */
    fun collectReferencedStoragePaths(
        excludingProfileId: String? = null,
        excludingStoryId: String? = null,
        excludingMemberId: String? = null,
        excludingMessageId: String? = null
    ): Set<String> {
        val paths = mutableSetOf<String>()
        for (p in _profiles.value) {
            if (p.id != excludingProfileId) {
                val sp = p.resolvedStoragePath()
                if (sp.isNotBlank()) paths.add(sp)
            }
        }
        for (s in _stories.value) {
            if (s.id != excludingStoryId) {
                val sp = s.resolvedStoragePath()
                if (sp.isNotBlank()) paths.add(sp)
            }
        }
        val member = _currentMember.value
        if (member != null && member.id != excludingMemberId) {
            val sp = member.resolvedAvatarStoragePath()
            if (sp.isNotBlank()) paths.add(sp)
        }
        for (c in _conversations.value) {
            for (m in c.messages) {
                if (m.id != excludingMessageId) {
                    val sp = m.resolvedStoragePath()
                    if (sp.isNotBlank()) paths.add(sp)
                }
            }
        }
        return paths
    }

    /**
     * معالجة وترحيل أي سجلات قديمة تحتوي على Base64 بشكل آمن وتدريجي مع إعادة محاولة عمليات الحذف المعلقة.
     */
    suspend fun runLegacyMediaMigrationAndCleanup() = withContext(Dispatchers.IO) {
        try {
            MediaManager.retryPendingDeletions(context, collectReferencedStoragePaths())
            val uid = firebaseAuth?.currentUser?.uid?.trim().orEmpty()
                .ifBlank { currentAuthenticatedUserIdOrNull().orEmpty() }
            if (uid.isBlank()) return@withContext

            val allMessages = _conversations.value.flatMap { it.messages }
            var profilesChanged = false
            var storiesChanged = false
            var messagesChanged = false

            LegacyMediaMigrationManager.migrateBatchSafely(
                context = context,
                profiles = _profiles.value,
                stories = _stories.value,
                messages = allMessages,
                currentMember = _currentMember.value,
                firestore = firestore,
                onProfileMigrated = { migratedProfile ->
                    profilesChanged = true
                    synchronized(localProfilesMap) {
                        if (localProfilesMap.containsKey(migratedProfile.id)) {
                            localProfilesMap[migratedProfile.id] = migratedProfile
                        }
                    }
                    synchronized(firestoreProfilesMap) {
                        firestoreProfilesMap[migratedProfile.id] = migratedProfile
                    }
                },
                onStoryMigrated = { migratedStory ->
                    storiesChanged = true
                    synchronized(localStoriesMap) {
                        if (localStoriesMap.containsKey(migratedStory.id)) {
                            localStoriesMap[migratedStory.id] = migratedStory
                        }
                    }
                    synchronized(firestoreStoriesMap) {
                        firestoreStoriesMap[migratedStory.id] = migratedStory
                    }
                },
                onMessageMigrated = { migratedMsg ->
                    messagesChanged = true
                    synchronized(localMessagesMap) {
                        if (localMessagesMap.containsKey(migratedMsg.id)) {
                            localMessagesMap[migratedMsg.id] = migratedMsg
                        }
                    }
                    synchronized(firestoreMessagesMap) {
                        firestoreMessagesMap[migratedMsg.id] = migratedMsg
                    }
                },
                onMemberMigrated = { migratedMember ->
                    if (_currentMember.value?.id == migratedMember.id) {
                        _currentMember.value = migratedMember
                        saveAuthSessionsToPrefs()
                    }
                }
            )
            if (profilesChanged) {
                rebuildMergedProfiles()
                saveLocalProfilesToPrefs()
                saveCachedRemoteProfilesToPrefs()
            }
            if (storiesChanged) {
                rebuildMergedStories()
                saveLocalStoriesToPrefs()
                saveCachedRemoteStoriesToPrefs()
            }
            if (messagesChanged) {
                mergeConversationsAndMessages(persistToPrefs = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "runLegacyMediaMigrationAndCleanup notice: ${e.message}")
        }
    }

    private fun initCustomFirestore(): FirebaseFirestore? {
        return try {
            val app = ensureDefaultFirebaseApp(context) ?: return null
            val dbId = try {
                context.getString(R.string.firestore_database_id).ifBlank { NAMED_DATABASE_ID }
            } catch (_: Exception) {
                NAMED_DATABASE_ID
            }
            FirebaseFirestore.getInstance(app, dbId)
        } catch (e: Exception) {
            Log.w(TAG, "Custom Firestore init warning: ${e.message}")
            null
        }
    }

    private suspend fun verifyExistingFirebaseSessionOnLaunch() {
        val auth = firebaseAuth ?: return
        val fbUser = auth.currentUser
        if (fbUser != null) {
            try {
                fbUser.reload().await()
                try {
                    fbUser.getIdToken(true).await()
                } catch (_: Exception) {}
                val isVerifiedAdmin = checkIfFirebaseUserHasAdminRole(fbUser)
                if (isVerifiedAdmin && prefs.getBoolean("last_active_mode_is_admin", false)) {
                    _adminSessionUid.value = fbUser.uid
                    _adminSessionEmail.value = fbUser.email?.lowercase(Locale.ROOT).orEmpty()
                    _isAdminLoggedIn.value = true
                    fetchReportsFromSupabase()
                    fetchChatStateFromServer()
                    return
                }
                val currentMemberVal = _currentMember.value
                if (currentMemberVal != null && !currentMemberVal.emailVerified) {
                    _currentMember.value = currentMemberVal.copy(emailVerified = true)
                    saveAuthSessionsToPrefs()
                }
            } catch (_: Exception) {
                // في حال انقطاع الشبكة عند الفتح نحافظ على جلسة العضو المحفوظة في الهاتف
            }
        } else {
            val savedAdminMode = prefs.getBoolean("last_active_mode_is_admin", false)
            val savedAdminEmail = prefs.getString("admin_session_email", "").orEmpty()
            if (savedAdminMode && AdminAuthSecurity.isPrimaryAdminEmail(savedAdminEmail)) {
                _adminSessionEmail.value = AdminAuthSecurity.PRIMARY_ADMIN_EMAIL
                _adminSessionUid.value = prefs.getString("admin_session_uid", "admin").orEmpty().ifBlank { "admin" }
                _isAdminLoggedIn.value = true
                fetchReportsFromSupabase()
                fetchChatStateFromServer()
            } else {
                _isAdminLoggedIn.value = false
                _adminSessionUid.value = ""
                _adminSessionEmail.value = ""
            }
        }
    }

    private suspend fun checkIfFirebaseUserHasAdminRole(fbUser: com.google.firebase.auth.FirebaseUser): Boolean {
        if (AdminAuthSecurity.isPrimaryAdminEmail(fbUser.email)) return true
        return try {
            val tokenResult = fbUser.getIdToken(true).await()
            val claims = tokenResult.claims
            (claims["admin"] as? Boolean) == true ||
                (claims["role"] as? String)?.equals("admin", ignoreCase = true) == true
        } catch (_: Exception) {
            false
        }
    }

    fun triggerImmediateChatSync() {
        repoScope.launch {
            fetchChatStateFromServer()
        }
    }

    /**
     * التحقق مما إذا كان المستخدم مسجلاً الدخول (عضو مسجل، أو خطابة معتمدة، أو إدارة).
     */
    fun isAuthenticatedAndVerified(): Boolean {
        if (_currentMember.value != null) return true
        if (_currentMatchmaker.value != null) return true
        if (_isAdminLoggedIn.value) return true
        return false
    }

    fun currentAuthenticatedUserIdOrNull(): String? {
        _currentMember.value?.let { return it.id }
        _currentMatchmaker.value?.let { return "mm_${it.cleanId}" }
        if (_isAdminLoggedIn.value) {
            return _adminSessionUid.value.ifBlank {
                firebaseAuth?.currentUser?.uid ?: "admin"
            }
        }
        return null
    }

    fun currentActiveUserName(): String {
        _currentMember.value?.let { return it.name }
        _currentMatchmaker.value?.let { return it.displayName }
        if (_isAdminLoggedIn.value) return "الإدارة العامة"
        return ""
    }

    fun currentActiveUserEmail(): String {
        _currentMember.value?.let { return it.email.lowercase(Locale.ROOT) }
        if (_isAdminLoggedIn.value) {
            return _adminSessionEmail.value.ifBlank {
                firebaseAuth?.currentUser?.email?.lowercase(Locale.ROOT).orEmpty()
            }
        }
        return ""
    }

    fun getSavedQuickGuestIdAndName(): Pair<String, String>? {
        val quickPrefs = context.getSharedPreferences("khataba_live_chat_prefs_v1", Context.MODE_PRIVATE)
        val qId = quickPrefs.getString("quick_user_id", null)?.trim().orEmpty()
        val qName = quickPrefs.getString("quick_user_name", null)?.trim().orEmpty()
            .ifBlank { quickPrefs.getString("quick_display_name", null)?.trim().orEmpty() }
        return if (qId.isNotBlank() && qName.length >= 2) qId to qName else null
    }

    /**
     * يتحقق مما إذا كان المستخدم يملك هوية مراسلة صالحة (حساب مسجّل، خطابة، إدارة، أو دخول سريع محفوظ).
     */
    fun hasChatIdentity(): Boolean {
        return isAuthenticatedAndVerified() || getSavedQuickGuestIdAndName() != null
    }

    fun currentChatUserIdOrNull(): String? {
        return currentAuthenticatedUserIdOrNull() ?: getSavedQuickGuestIdAndName()?.first
    }

    fun currentChatUserName(): String {
        return currentActiveUserName().ifBlank { getSavedQuickGuestIdAndName()?.second.orEmpty() }
    }

    /**
     * جميع المعرّفات المرتبطة بالمستخدم الحالي في الويب والتطبيق لتوحيد المحادثات والرسائل بنسبة 100%
     */
    fun getCurrentUserAliases(): Set<String> {
        val aliases = linkedSetOf<String>()
        val mem = _currentMember.value
        if (mem != null) {
            if (mem.id.isNotBlank()) aliases.add(mem.id.trim().lowercase(Locale.ROOT))
            if (mem.serverId.isNotBlank()) aliases.add(mem.serverId.trim().lowercase(Locale.ROOT))
            if (mem.email.isNotBlank()) {
                val em = mem.email.trim().lowercase(Locale.ROOT)
                aliases.add(em)
                aliases.add("member_$em")
                aliases.add("user_$em")
            }
            if (mem.name.isNotBlank()) aliases.add(mem.name.trim().lowercase(Locale.ROOT))

            // إضافة معرّفات الطلبات التي يملكها هذا العضو على الويب أو التطبيق (بالمعرّف أو الإيميل فقط)
            for (p in _profiles.value) {
                val ownsByEmail = mem.email.isNotBlank() && p.ownerEmail.equals(mem.email, ignoreCase = true)
                val ownsById = mem.id.isNotBlank() && (p.ownerId.equals(mem.id, ignoreCase = true) || p.ownerId.equals(mem.serverId, ignoreCase = true))
                if (ownsByEmail || ownsById) {
                    if (p.ownerId.isNotBlank()) aliases.add(p.ownerId.trim().lowercase(Locale.ROOT))
                    aliases.add("profile_owner_${p.id}".lowercase(Locale.ROOT))
                    aliases.add("owner_${p.id}".lowercase(Locale.ROOT))
                }
            }
        }

        val mm = _currentMatchmaker.value
        if (mm != null) {
            val clean = mm.cleanId.lowercase(Locale.ROOT)
            aliases.add(clean)
            aliases.add("mm_$clean")
            aliases.add("matchmaker_$clean")
            if (mm.displayName.isNotBlank()) aliases.add(mm.displayName.trim().lowercase(Locale.ROOT))

            for (p in _profiles.value) {
                if (p.matchmakerUsername.equals(clean, ignoreCase = true) ||
                    p.matchmakerName.equals(mm.displayName, ignoreCase = true)
                ) {
                    if (p.ownerId.isNotBlank()) aliases.add(p.ownerId.trim().lowercase(Locale.ROOT))
                    aliases.add("profile_owner_${p.id}".lowercase(Locale.ROOT))
                    aliases.add("owner_${p.id}".lowercase(Locale.ROOT))
                }
            }
        }

        if (_isAdminLoggedIn.value) {
            aliases.add("admin")
            aliases.add("الإدارة العامة")
            val adminUid = _adminSessionUid.value.ifBlank { firebaseAuth?.currentUser?.uid.orEmpty() }
            if (adminUid.isNotBlank()) aliases.add(adminUid.lowercase(Locale.ROOT))
            val adminEm = _adminSessionEmail.value.ifBlank { firebaseAuth?.currentUser?.email.orEmpty() }
            if (adminEm.isNotBlank()) aliases.add(adminEm.lowercase(Locale.ROOT))
        }

        // دعم مستخدم الدخول السريع (quick_user_id) في المراسلات الخاصة
        getSavedQuickGuestIdAndName()?.let { (qId, qName) ->
            aliases.add(qId.trim().lowercase(Locale.ROOT))
            if (mem == null && mm == null && !_isAdminLoggedIn.value) {
                aliases.add(qName.trim().lowercase(Locale.ROOT))
            }
        }

        return aliases
    }

    fun isCurrentUserIdentifier(idOrEmailOrName: String?): Boolean {
        if (idOrEmailOrName.isNullOrBlank()) return false
        val normalized = idOrEmailOrName.trim().lowercase(Locale.ROOT)
        return normalized in getCurrentUserAliases()
    }

    private fun startFirestoreListeners() {
        // تم إيقاف مستمعي Firestore بالكامل أثناء التشغيل العادي — التطبيق يعتمد مباشرة على Supabase فقط
        return
        val db = firestore ?: return
        try {
            // 1. الاستماع اللحظي لمجموعة /profiles مباشرة مع فلترة المحذوف والمؤرشف داخل الكود للحفاظ على جميع العروض القديمة والجديدة
            profilesListener?.remove()
            profilesListener = db.collection("profiles")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore /profiles listener error: ${error.message}")
                        repoScope.launch { fetchProfilesFromServer() }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        synchronized(firestoreProfilesMap) {
                            firestoreProfilesMap.clear()
                            for (doc in snapshot.documents) {
                                parseProfileFromDocument(doc)?.let { profile ->
                                    if (profile.id !in deletedProfileIds &&
                                        profile.status !in listOf("rejected", "archived", "deleted")
                                    ) {
                                        firestoreProfilesMap[profile.id] = profile
                                    }
                                }
                            }
                        }
                        rebuildMergedProfiles()
                        saveCachedRemoteProfilesToPrefs()
                        if (_profiles.value.isNotEmpty() || snapshot.documents.isNotEmpty()) {
                            lastSuccessfulSyncMillis = System.currentTimeMillis()
                            _lastSyncError.value = null
                            _isInitialLoading.value = false
                        }
                        mergeConversationsAndMessages(persistToPrefs = true)
                    }
                }

            // 2. الاستماع اللحظي لمجموعة /Matchmakers مباشرة مع فلترة المؤرشف داخل الكود (mergeMatchmakers)
            matchmakersListener?.remove()
            matchmakersListener = db.collection("Matchmakers")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore /Matchmakers listener error: ${error.message}")
                        repoScope.launch { fetchMatchmakersFromServer() }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val fromDb = snapshot.documents.mapNotNull { doc ->
                            parseMatchmakerFromDocument(doc)
                        }
                        mergeMatchmakers(fromDb)
                        saveCachedMatchmakersToPrefs()
                    }
                }

            // 3. الاستماع اللحظي لمجموعة /conversations في Firestore مفلترة بمعرّف المستخدم الحالي
            val activeUid = currentAuthenticatedUserIdOrNull()
            if (activeUid != null && !_isAdminLoggedIn.value) {
                conversationsListener?.remove()
                conversationsListener = db.collection("conversations")
                    .whereArrayContains("participants", activeUid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Firestore /conversations listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            synchronized(firestoreConversationsMap) {
                                for (doc in snapshot.documents) {
                                    parseConversationFromDocument(doc)?.let { conv ->
                                        firestoreConversationsMap[conv.id] = conv
                                    }
                                }
                            }
                            mergeConversationsAndMessages(persistToPrefs = true)
                        }
                    }
            } else if (_isAdminLoggedIn.value) {
                conversationsListener?.remove()
                conversationsListener = db.collection("conversations")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Firestore /conversations listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            synchronized(firestoreConversationsMap) {
                                for (doc in snapshot.documents) {
                                    parseConversationFromDocument(doc)?.let { conv ->
                                        firestoreConversationsMap[conv.id] = conv
                                    }
                                }
                            }
                            mergeConversationsAndMessages(persistToPrefs = true)
                        }
                    }
            }

            // 4. الاستماع اللحظي لمجموعة /messages في Firestore مفلترة بمعرّف المستخدم الحالي (senderId / receiverId) لتتوافق مع firestore.rules وتوفر البطارية
            sentMessagesListener?.remove()
            receivedMessagesListener?.remove()
            if (activeUid != null && !_isAdminLoggedIn.value) {
                sentMessagesListener = db.collection("messages")
                    .whereEqualTo("senderId", activeUid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Firestore /messages(sent) listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            synchronized(firestoreMessagesMap) {
                                for (doc in snapshot.documents) {
                                    parseMessageFromDocument(doc)?.let { msg ->
                                        firestoreMessagesMap[msg.id] = msg
                                    }
                                }
                            }
                            mergeConversationsAndMessages(persistToPrefs = true)
                        }
                    }

                receivedMessagesListener = db.collection("messages")
                    .whereEqualTo("receiverId", activeUid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Firestore /messages(received) listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            synchronized(firestoreMessagesMap) {
                                for (doc in snapshot.documents) {
                                    parseMessageFromDocument(doc)?.let { msg ->
                                        firestoreMessagesMap[msg.id] = msg
                                    }
                                }
                            }
                            mergeConversationsAndMessages(persistToPrefs = true)
                        }
                    }
            } else if (_isAdminLoggedIn.value) {
                sentMessagesListener = db.collection("messages")
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "Firestore /messages(admin) listener notice: ${error.message}")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            synchronized(firestoreMessagesMap) {
                                for (doc in snapshot.documents) {
                                    parseMessageFromDocument(doc)?.let { msg ->
                                        firestoreMessagesMap[msg.id] = msg
                                    }
                                }
                            }
                            mergeConversationsAndMessages(persistToPrefs = true)
                        }
                    }
            }

            // 5. الاستماع اللحظي لمجموعة /stories مباشرة وفلترة المنتهي بعد 24 ساعة والمحذوف داخل الكود
            storiesListener?.remove()
            storiesListener = db.collection("stories")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore /stories listener error: ${error.message}")
                        repoScope.launch { fetchStoriesFromServer() }
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        synchronized(firestoreStoriesMap) {
                            firestoreStoriesMap.clear()
                            for (doc in snapshot.documents) {
                                parseStoryFromDocument(doc)?.let { story ->
                                    if (!story.isExpired() && story.id !in deletedStoryIds) {
                                        firestoreStoriesMap[story.id] = story
                                    }
                                }
                            }
                        }
                        rebuildMergedStories()
                        saveCachedRemoteStoriesToPrefs()
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach Firestore listeners: ${e.message}")
        }
    }

    private fun extractListingCodeFromText(vararg candidates: String): String {
        val sixDigitRegex = Regex("(\\d{5,7})")
        for (raw in candidates) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.all { it.isDigit() } && trimmed.length in 4..8) return trimmed
            val match = sixDigitRegex.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return ""
    }

    private fun parseAnyTimestampToIso(vararg rawValues: Any?): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        for (v in rawValues) {
            when (v) {
                is com.google.firebase.Timestamp -> {
                    return sdf.format(v.toDate())
                }
                is java.util.Date -> {
                    return sdf.format(v)
                }
                is Number -> {
                    val millis = if (v.toLong() in 1_000_000_000L..9_999_999_999L) v.toLong() * 1000L else v.toLong()
                    if (millis > 0L) return sdf.format(java.util.Date(millis))
                }
                is String -> {
                    val trimmed = v.trim()
                    val asLong = trimmed.toLongOrNull()
                    if (asLong != null && asLong > 1_000_000_000L) {
                        val millis = if (asLong <= 9_999_999_999L) asLong * 1000L else asLong
                        return sdf.format(java.util.Date(millis))
                    }
                    if (trimmed.isNotBlank()) return trimmed
                }
            }
        }
        return ""
    }

    private fun parseConversationFromDocument(doc: DocumentSnapshot): ChatConversation? {
        val data = doc.data ?: return null
        return parseConversationFromMap(data, fallbackId = doc.id)
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseConversationFromMap(data: Map<String, Any?>, fallbackId: String = ""): ChatConversation? {
        val id = firstNonBlankString(data, "id", "conversation_id", "conversationId").ifBlank { fallbackId }.trim()
        if (id.isBlank()) return null

        val rawListingId = firstNonBlankString(data, "listing_id", "listingId", "profile_id", "profileId")
        val rawListingCode = firstNonBlankString(data, "listing_code", "listingCode").ifBlank { rawListingId }
        val rawTitle = firstNonBlankString(data, "listing_title", "listingTitle", "profile_title", "profileTitle")
        val extractedCode = extractListingCodeFromText(rawListingCode, rawListingId, rawTitle, id)
        val listingId = rawListingId.ifBlank { extractedCode }
        val listingCode = rawListingCode.ifBlank { extractedCode }
        val listingTitle = rawTitle.ifBlank { if (listingCode.isNotBlank()) "طلب #$listingCode" else "محادثة طلب زواج" }

        val participantsList = mutableListOf<String>()
        val rawParticipants = data["participants"] ?: data["participant_ids"]
        when (rawParticipants) {
            is List<*> -> {
                for (item in rawParticipants) {
                    val uid = (item as? String)?.trim().orEmpty()
                    if (uid.isNotBlank() && uid !in participantsList) participantsList.add(uid)
                }
            }
            is JSONArray -> {
                for (i in 0 until rawParticipants.length()) {
                    val uid = rawParticipants.optString(i).trim()
                    if (uid.isNotBlank() && uid !in participantsList) participantsList.add(uid)
                }
            }
            is String -> {
                val trimmed = rawParticipants.trim()
                if (trimmed.startsWith("[")) {
                    runCatching {
                        val arr = JSONArray(trimmed)
                        for (i in 0 until arr.length()) {
                            val uid = arr.optString(i).trim()
                            if (uid.isNotBlank() && uid !in participantsList) participantsList.add(uid)
                        }
                    }
                } else if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                    trimmed.removePrefix("{").removeSuffix("}").split(",").forEach { raw ->
                        val uid = raw.trim().removeSurrounding("\"")
                        if (uid.isNotBlank() && uid !in participantsList) participantsList.add(uid)
                    }
                }
            }
        }

        val participantNamesMap = linkedMapOf<String, String>()
        val rawParticipantNames = data["participantNames"] ?: data["participant_names"]
        when (rawParticipantNames) {
            is Map<*, *> -> {
                for ((k, v) in rawParticipantNames) {
                    val uid = (k as? String)?.trim().orEmpty()
                    val nm = (v as? String)?.trim().orEmpty()
                    if (uid.isNotBlank() && nm.isNotBlank()) participantNamesMap[uid] = nm
                }
            }
            is JSONObject -> {
                val keys = rawParticipantNames.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    val nm = rawParticipantNames.optString(k).trim()
                    if (k.isNotBlank() && nm.isNotBlank()) participantNamesMap[k] = nm
                }
            }
            is String -> {
                val trimmed = rawParticipantNames.trim()
                if (trimmed.startsWith("{")) {
                    runCatching {
                        val obj = JSONObject(trimmed)
                        val keys = obj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim()
                            val nm = obj.optString(k).trim()
                            if (k.isNotBlank() && nm.isNotBlank()) participantNamesMap[k] = nm
                        }
                    }
                }
            }
        }

        val participantAId = firstNonBlankString(
            data,
            "participant_a_id", "participantAId", "participant1_id",
            "initiator_id", "initiatorId", "sender_id", "senderId"
        ).ifBlank { participantsList.getOrNull(0).orEmpty() }
        val participantAName = firstNonBlankString(
            data,
            "participant_a_name", "participantAName", "participant1_name", "initiator_name", "initiatorName"
        ).ifBlank { participantNamesMap[participantAId] ?: "عضو مسجل" }
        val participantAEmail = firstNonBlankString(
            data,
            "participant_a_email", "participantAEmail", "initiator_email", "initiatorEmail"
        ).lowercase(Locale.ROOT)
        val participantARole = firstNonBlankString(data, "participant_a_role", "participantARole").ifBlank { "member" }
        val participantAPhoto = firstNonBlankString(data, "participant_a_photo", "participantAPhoto")

        val fallbackBFromList = participantsList.firstOrNull { it != participantAId } ?: participantsList.getOrNull(1) ?: ""
        val participantBId = firstNonBlankString(
            data,
            "participant_b_id", "participantBId", "participant2_id",
            "target_user_id", "targetUserId", "receiver_id", "receiverId",
            "recipient_id", "owner_id", "ownerId"
        ).ifBlank { fallbackBFromList }
        val participantBName = firstNonBlankString(
            data,
            "participant_b_name", "participantBName", "participant2_name", "target_user_name", "targetUserName"
        ).ifBlank { participantNamesMap[participantBId] ?: "الطرف الآخر" }
        val participantBEmail = firstNonBlankString(
            data,
            "participant_b_email", "participantBEmail", "target_user_email", "targetUserEmail",
            "owner_email", "ownerEmail"
        ).lowercase(Locale.ROOT)
        val participantBRole = firstNonBlankString(data, "participant_b_role", "participantBRole").ifBlank { "member" }
        val participantBPhoto = firstNonBlankString(data, "participant_b_photo", "participantBPhoto")

        if (participantAId.isNotBlank() && participantAId !in participantsList) participantsList.add(participantAId)
        if (participantBId.isNotBlank() && participantBId !in participantsList) participantsList.add(participantBId)
        if (participantAId.isNotBlank() && participantAName.isNotBlank() && !participantNamesMap.containsKey(participantAId)) {
            participantNamesMap[participantAId] = participantAName
        }
        if (participantBId.isNotBlank() && participantBName.isNotBlank() && !participantNamesMap.containsKey(participantBId)) {
            participantNamesMap[participantBId] = participantBName
        }

        val createdAt = parseAnyTimestampToIso(data["created_at"], data["createdAt"], data["createdAtIso"])
        val lastMessageAt = parseAnyTimestampToIso(
            data["last_message_time"],
            data["last_message_at"],
            data["lastMessageAt"],
            data["lastMessageAtIso"],
            data["updated_at"],
            data["updatedAt"],
            data["lastTimestamp"],
            createdAt
        )
        val updatedAt = parseAnyTimestampToIso(
            data["updated_at"],
            data["updatedAt"],
            data["last_message_time"],
            data["lastTimestamp"],
            lastMessageAt,
            createdAt
        )
        val lastMessage = firstNonBlankString(data, "last_message", "lastMessage")
        val lastSenderId = firstNonBlankString(data, "last_sender_id", "lastSenderId")
        val isBlocked = firstBoolean(data, "is_blocked", "isBlocked") ?: false
        val blockedBy = firstNonBlankString(data, "blocked_by", "blockedBy")

        val unreadMap = linkedMapOf<String, Int>()
        var fallbackScalarUnread = 0
        val rawUnread = data["unread_count"] ?: data["unreadCount"]
        when (rawUnread) {
            is Map<*, *> -> {
                for ((k, v) in rawUnread) {
                    val uid = (k as? String)?.trim().orEmpty()
                    val count = (v as? Number)?.toInt() ?: (v?.toString()?.toIntOrNull() ?: 0)
                    if (uid.isNotBlank()) unreadMap[uid] = count.coerceAtLeast(0)
                }
            }
            is JSONObject -> {
                val keys = rawUnread.keys()
                while (keys.hasNext()) {
                    val uid = keys.next().trim()
                    val count = rawUnread.optInt(uid, 0).coerceAtLeast(0)
                    if (uid.isNotBlank()) unreadMap[uid] = count
                }
            }
            is Number -> {
                fallbackScalarUnread = rawUnread.toInt().coerceAtLeast(0)
            }
        }

        // في حال احتوى مستند المحادثة على مصفوفة رسائل مضمّنة (embedded messages)
        val embeddedMsgs = mutableListOf<ChatMessage>()
        val rawMsgs = data["messages"]
        if (rawMsgs is List<*>) {
            for ((idx, item) in rawMsgs.withIndex()) {
                if (item is Map<*, *>) {
                    val mMap = item as Map<String, Any?>
                    parseMessageFromMap(mMap, fallbackConvId = id, fallbackId = "msg_${id}_$idx", fallbackListingId = listingId)?.let {
                        embeddedMsgs.add(it)
                    }
                }
            }
        }

        return ChatConversation(
            id = id,
            mergedIds = setOf(id),
            listingId = listingId,
            listingCode = listingCode,
            listingTitle = listingTitle,
            participants = participantsList,
            participantNames = participantNamesMap,
            participantAId = participantAId,
            participantAName = participantAName,
            participantAEmail = participantAEmail,
            participantARole = participantARole,
            participantAPhoto = participantAPhoto,
            participantBId = participantBId,
            participantBName = participantBName,
            participantBEmail = participantBEmail,
            participantBRole = participantBRole,
            participantBPhoto = participantBPhoto,
            lastMessage = lastMessage,
            lastMessageAt = lastMessageAt,
            lastSenderId = lastSenderId,
            unreadCountMap = unreadMap,
            updatedAt = updatedAt,
            createdAt = createdAt,
            unreadCount = fallbackScalarUnread,
            isBlocked = isBlocked,
            blockedBy = blockedBy,
            messages = embeddedMsgs
        )
    }

    private fun parseMessageFromDocument(doc: DocumentSnapshot): ChatMessage? {
        val data = doc.data ?: return null
        return parseMessageFromMap(data, fallbackId = doc.id)
    }

    private fun parseMessageFromMap(
        data: Map<String, Any?>,
        fallbackConvId: String = "",
        fallbackId: String = "",
        fallbackListingId: String = ""
    ): ChatMessage? {
        val convId = firstNonBlankString(data, "conversation_id", "conversationId", "conv_id", "convId")
            .ifBlank { fallbackConvId }.trim()
        val rawText = firstNonBlankString(data, "text", "message", "content")
        val rawMediaUrl = firstNonBlankString(data, "media_url", "mediaUrl", "photo_url", "photoUrl", "image_url", "imageUrl")
        val resolvedMediaUrl = when {
            MediaManager.isValidHttpsMediaUrl(rawMediaUrl) || MediaManager.isLegacyBase64DataUri(rawMediaUrl) -> rawMediaUrl
            MediaManager.isValidHttpsMediaUrl(rawText) || MediaManager.isLegacyBase64DataUri(rawText) -> rawText
            else -> ""
        }
        val text = if (rawText.isNotBlank()) rawText else resolvedMediaUrl
        if (convId.isBlank() && fallbackListingId.isBlank()) return null
        if (text.isBlank() && resolvedMediaUrl.isBlank()) return null

        val senderId = firstNonBlankString(data, "sender_id", "senderId", "from_id", "fromId", "author_id", "authorId")
        val createdAt = parseAnyTimestampToIso(
            data["created_at"],
            data["createdAt"],
            data["createdAtIso"],
            data["timestamp"],
            data["sent_at"],
            data["sentAt"]
        )
        val id = firstNonBlankString(data, "id").ifBlank { fallbackId }.trim().ifBlank {
            "msg_${convId}_${senderId}_${java.util.UUID.randomUUID().toString().take(8)}"
        }
        val rawListing = firstNonBlankString(data, "listing_id", "listingId", "profile_id", "profileId", "listing_code", "listingCode")
            .ifBlank { fallbackListingId }
        val listingId = rawListing.ifBlank { extractListingCodeFromText(convId) }
        val rawStatus = firstNonBlankString(data, "status")
        val isReadBool = firstBoolean(data, "is_read", "isRead") ?: (rawStatus == "read")
        val finalStatus = when {
            isReadBool -> "read"
            rawStatus.isNotBlank() -> rawStatus
            else -> "delivered"
        }
        val rawType = firstNonBlankString(data, "type")
        val msgType = when {
            rawType == "image" || resolvedMediaUrl.isNotBlank() -> "image"
            rawType.isNotBlank() -> rawType
            else -> "text"
        }
        val storagePath = firstNonBlankString(data, "storage_path", "storagePath").ifBlank {
            if (MediaManager.isValidHttpsMediaUrl(resolvedMediaUrl)) {
                MediaManager.extractStoragePathFromUrl(resolvedMediaUrl).orEmpty()
            } else ""
        }

        return ChatMessage(
            id = id,
            conversationId = convId.ifBlank { "conv_$listingId" },
            listingId = listingId,
            senderId = senderId,
            senderName = firstNonBlankString(data, "sender_name", "senderName", "from_name", "fromName").ifBlank { "عضو مسجل" },
            senderEmail = firstNonBlankString(data, "sender_email", "senderEmail").lowercase(Locale.ROOT),
            receiverId = firstNonBlankString(data, "recipient_id", "receiver_id", "receiverId", "to_id", "toId"),
            receiverName = firstNonBlankString(data, "recipient_name", "receiver_name", "receiverName", "to_name", "toName"),
            text = text,
            type = msgType,
            mediaUrl = resolvedMediaUrl,
            storagePath = storagePath,
            mimeType = firstNonBlankString(data, "mime_type", "mimeType"),
            sizeBytes = firstNumber(data, "size_bytes", "sizeBytes")?.toLong() ?: 0L,
            isRead = isReadBool,
            status = finalStatus,
            createdAt = createdAt
        )
    }

    private fun parseConversationFromJsonObject(obj: JSONObject): ChatConversation? {
        val map = mutableMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                if (k == "messages" && v is JSONArray) {
                    val list = mutableListOf<Map<String, Any?>>()
                    for (i in 0 until v.length()) {
                        val mObj = v.optJSONObject(i) ?: continue
                        list.add(jsonObjectToMap(mObj))
                    }
                    map[k] = list
                } else {
                    map[k] = v
                }
            }
        }
        return parseConversationFromMap(map)
    }

    private fun parseMessageFromJsonObject(obj: JSONObject, fallbackConvId: String = ""): ChatMessage? {
        return parseMessageFromMap(jsonObjectToMap(obj), fallbackConvId = fallbackConvId)
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                map[k] = v
            }
        }
        return map
    }

    /**
     * الدالة الموحدة الذكية لدمج المحادثات والرسائل (Safe Message Merging):
     * تجمع كل المحادثات والرسائل من:
     * 1) التخزين المحلي الدائم في الهاتف (SharedPreferences)
     * 2) سيرفر موقع الويب (GET /api/chat/state)
     * 3) قاعدة بيانات Firestore (مجموعتي conversations و messages)
     * وتوحد معرّفات المحادثة والـ userId وترتب الرسائل زمنياً من الأقدم إلى الأحدث دون مسح أي رسالة!
     */
    fun mergeConversationsAndMessages(persistToPrefs: Boolean = true) {
        val myAliases = getCurrentUserAliases()
        val myPrimaryId = currentChatUserIdOrNull()
        val profilesById = _profiles.value.associateBy { it.id }

        // 1. جمع كل الرسائل من المصادر الثلاثة + الرسائل المضمّنة داخل المحادثات
        val allMessagesPool = linkedMapOf<String, ChatMessage>()

        fun addMessageToPool(msg: ChatMessage) {
            if (msg.text.isBlank()) return
            val existing = allMessagesPool[msg.id]
            val isIncomingRead = msg.isRead || msg.status == "read"
            val isExistingRead = existing?.isRead == true || existing?.status == "read"
            if (existing == null ||
                (isIncomingRead && !isExistingRead) ||
                (existing.createdAt.isBlank() && msg.createdAt.isNotBlank())
            ) {
                allMessagesPool[msg.id] = if (isIncomingRead) msg.copy(isRead = true, status = "read") else msg
            }
            // الاحتفاظ بنسخة في الذاكرة المحلية لضمان عدم ضياعها أبداً
            synchronized(localMessagesMap) {
                localMessagesMap[msg.id] = allMessagesPool[msg.id] ?: msg
            }
        }

        synchronized(localMessagesMap) {
            for (m in localMessagesMap.values) addMessageToPool(m)
        }
        synchronized(apiMessagesMap) {
            for (m in apiMessagesMap.values) addMessageToPool(m)
        }
        synchronized(firestoreMessagesMap) {
            for (m in firestoreMessagesMap.values) addMessageToPool(m)
        }

        // 2. جمع كل المحادثات الخام من المصادر الثلاثة
        val rawConversations = mutableListOf<ChatConversation>()
        synchronized(localConversationsMap) { rawConversations.addAll(localConversationsMap.values) }
        synchronized(apiConversationsMap) { rawConversations.addAll(apiConversationsMap.values) }
        synchronized(firestoreConversationsMap) { rawConversations.addAll(firestoreConversationsMap.values) }

        for (c in rawConversations) {
            for (m in c.messages) {
                addMessageToPool(m)
            }
        }

        // 3. إنشاء محادثات تلقائية لأي رسائل يتيمة (وصلت من الويب أو Firestore قبل وثيقة المحادثة)
        val knownConvIds = rawConversations.flatMap { it.allKnownConvIds() }.toMutableSet()
        val messagesByConvId = allMessagesPool.values.groupBy { it.conversationId }
        for ((convId, msgs) in messagesByConvId) {
            if (convId.isNotBlank() && convId !in knownConvIds && msgs.isNotEmpty()) {
                val first = msgs.first()
                val last = msgs.maxByOrNull { it.createdAt } ?: first
                val extractedListing = first.listingId.ifBlank { extractListingCodeFromText(convId) }
                val sName = first.senderName.ifBlank { "عضو مسجل" }
                val rName = first.receiverName.ifBlank { "صاحب الطلب" }
                val pList = listOf(first.senderId, first.receiverId).filter { it.isNotBlank() }.distinct()
                val pNames = linkedMapOf<String, String>().apply {
                    if (first.senderId.isNotBlank()) put(first.senderId, sName)
                    if (first.receiverId.isNotBlank()) put(first.receiverId, rName)
                }
                val synthesized = ChatConversation(
                    id = convId,
                    mergedIds = setOf(convId),
                    listingId = extractedListing,
                    listingCode = extractedListing,
                    listingTitle = if (extractedListing.isNotBlank()) "طلب #$extractedListing" else "محادثة طلب زواج",
                    participants = pList,
                    participantNames = pNames,
                    participantAId = first.senderId,
                    participantAName = sName,
                    participantAEmail = first.senderEmail,
                    participantBId = first.receiverId,
                    participantBName = rName,
                    createdAt = first.createdAt,
                    updatedAt = last.createdAt,
                    lastMessage = last.text,
                    lastMessageAt = last.createdAt,
                    lastSenderId = last.senderId
                )
                rawConversations.add(synthesized)
                knownConvIds.add(convId)
            }
        }

        // 4. توحيد المحادثات التي تخص نفس الطلب (listingId) ونفس الطرفين بين الويب والتطبيق
        val unifiedConversations = mutableListOf<ChatConversation>()

        fun normalizeParticipantKey(id: String, email: String, name: String): String {
            val idLow = id.trim().lowercase(Locale.ROOT)
            val emLow = email.trim().lowercase(Locale.ROOT)
            val nmLow = name.trim().lowercase(Locale.ROOT)
            if ((idLow.isNotBlank() && idLow in myAliases) ||
                (emLow.isNotBlank() && emLow in myAliases) ||
                (nmLow.isNotBlank() && nmLow in myAliases)
            ) {
                return "__CURRENT_USER__"
            }
            return idLow.ifBlank { emLow.ifBlank { nmLow } }
        }

        fun areSameConversation(a: ChatConversation, b: ChatConversation): Boolean {
            if (a.id == b.id) return true
            if (a.allKnownConvIds().intersect(b.allKnownConvIds()).isNotEmpty()) return true

            val codeA = a.listingId.ifBlank { a.listingCode }.ifBlank { extractListingCodeFromText(a.id, a.listingTitle) }
            val codeB = b.listingId.ifBlank { b.listingCode }.ifBlank { extractListingCodeFromText(b.id, b.listingTitle) }

            val aPartA = normalizeParticipantKey(a.participantAId, a.participantAEmail, a.participantAName)
            val aPartB = normalizeParticipantKey(a.participantBId, a.participantBEmail, a.participantBName)
            val bPartA = normalizeParticipantKey(b.participantAId, b.participantAEmail, b.participantAName)
            val bPartB = normalizeParticipantKey(b.participantBId, b.participantBEmail, b.participantBName)

            val setA = setOf(aPartA, aPartB).filter { it.isNotBlank() }.toSet()
            val setB = setOf(bPartA, bPartB).filter { it.isNotBlank() }.toSet()

            if (codeA.isNotBlank() && codeA == codeB) {
                if (setA.isNotEmpty() && setA == setB) return true

                // إذا كان المستخدم الحالي هو الطرف المبادر في المحادثتين على نفس رقم الطلب
                if ("__CURRENT_USER__" in setA && "__CURRENT_USER__" in setB) {
                    val otherA = (setA - "__CURRENT_USER__").firstOrNull() ?: ""
                    val otherB = (setB - "__CURRENT_USER__").firstOrNull() ?: ""
                    if (otherA.isNotBlank() && otherA == otherB) {
                        return true
                    }
                }
            } else if (codeA.isBlank() && codeB.isBlank() && setA.size == 2 && setA == setB) {
                return true
            }
            return false
        }

        for (candidate in rawConversations) {
            val matchIndex = unifiedConversations.indexOfFirst { existing -> areSameConversation(existing, candidate) }
            if (matchIndex == -1) {
                unifiedConversations.add(candidate.copy(mergedIds = candidate.allKnownConvIds()))
            } else {
                val existing = unifiedConversations[matchIndex]
                val combinedIds = existing.allKnownConvIds() + candidate.allKnownConvIds()
                val preferredId = if (!candidate.id.startsWith("conv_") && existing.id.startsWith("conv_")) candidate.id else existing.id
                val bestCode = existing.listingCode.ifBlank { candidate.listingCode }.ifBlank {
                    extractListingCodeFromText(existing.listingId, candidate.listingId, existing.id, candidate.id)
                }
                val bestAName = if (existing.participantAName.isBlank() || existing.participantAName == "مستخدم" || existing.participantAName == "عضو مسجل") {
                    candidate.participantAName.ifBlank { existing.participantAName }
                } else existing.participantAName
                val bestBName = if (existing.participantBName.isBlank() || existing.participantBName == "صاحب الطلب" || existing.participantBName == "الطرف الآخر") {
                    candidate.participantBName.ifBlank { existing.participantBName }
                } else existing.participantBName

                val mergedParticipants = (existing.resolvedParticipantsList() + candidate.resolvedParticipantsList()).distinct()
                val mergedNames = LinkedHashMap<String, String>().apply {
                    putAll(existing.resolvedParticipantNamesMap())
                    putAll(candidate.resolvedParticipantNamesMap())
                }
                val mergedUnreadMap = LinkedHashMap<String, Int>().apply {
                    putAll(existing.unreadCountMap)
                    for ((uid, cnt) in candidate.unreadCountMap) {
                        put(uid, maxOf(get(uid) ?: 0, cnt))
                    }
                }
                val candidateIsNewer = candidate.lastTimestamp >= existing.lastTimestamp

                unifiedConversations[matchIndex] = existing.copy(
                    id = preferredId,
                    mergedIds = combinedIds,
                    listingId = existing.listingId.ifBlank { candidate.listingId }.ifBlank { bestCode },
                    listingCode = bestCode,
                    listingTitle = if (existing.listingTitle.startsWith("طلب #") && candidate.listingTitle.length > existing.listingTitle.length) candidate.listingTitle else existing.listingTitle,
                    participants = mergedParticipants,
                    participantNames = mergedNames,
                    participantAId = existing.participantAId.ifBlank { candidate.participantAId },
                    participantAName = bestAName,
                    participantAEmail = existing.participantAEmail.ifBlank { candidate.participantAEmail },
                    participantAPhoto = existing.participantAPhoto.ifBlank { candidate.participantAPhoto },
                    participantBId = existing.participantBId.ifBlank { candidate.participantBId },
                    participantBName = bestBName,
                    participantBEmail = existing.participantBEmail.ifBlank { candidate.participantBEmail },
                    participantBPhoto = existing.participantBPhoto.ifBlank { candidate.participantBPhoto },
                    createdAt = existing.createdAt.ifBlank { candidate.createdAt },
                    updatedAt = maxOf(existing.updatedAt, candidate.updatedAt),
                    lastMessage = if (candidateIsNewer && candidate.lastMessage.isNotBlank()) candidate.lastMessage else existing.lastMessage,
                    lastMessageAt = maxOf(existing.lastMessageAt, candidate.lastMessageAt),
                    lastSenderId = if (candidateIsNewer && candidate.lastSenderId.isNotBlank()) candidate.lastSenderId else existing.lastSenderId,
                    unreadCountMap = mergedUnreadMap,
                    isBlocked = existing.isBlocked || candidate.isBlocked,
                    blockedBy = existing.blockedBy.ifBlank { candidate.blockedBy }
                )
            }
        }

        // 5. ربط ودمج الرسائل لكل محادثة وترتيبها زمنياً وإثراء بيانات الهيدر من الطلب المرتبط
        val enrichedList = unifiedConversations.map { conv ->
            val allConvIds = conv.allKnownConvIds()
            val listingCode = conv.listingCode.ifBlank { conv.listingId }.ifBlank {
                extractListingCodeFromText(conv.id, conv.listingTitle)
            }
            val linkedProfile = profilesById[listingCode]

            // جلب كل الرسائل المطابقة لمعرّفات المحادثة أو لرقم الطلب بين نفس الطرفين
            val convParticipantsNormalized = setOf(
                normalizeParticipantKey(conv.participantAId, conv.participantAEmail, conv.participantAName),
                normalizeParticipantKey(conv.participantBId, conv.participantBEmail, conv.participantBName)
            ).filter { it.isNotBlank() }.toSet()

            val matchedMessages = allMessagesPool.values.filter { msg ->
                if (msg.conversationId in allConvIds) {
                    true
                } else {
                    val msgListing = msg.listingId.ifBlank { extractListingCodeFromText(msg.conversationId) }
                    if (listingCode.isNotBlank() && msgListing == listingCode) {
                        val sNorm = normalizeParticipantKey(msg.senderId, msg.senderEmail, msg.senderName)
                        val rNorm = normalizeParticipantKey(msg.receiverId, "", msg.receiverName)
                        (sNorm in convParticipantsNormalized) || (rNorm in convParticipantsNormalized)
                    } else {
                        false
                    }
                }
            }

            // إزالة التكرار بمعرّف الرسالة مع الحفاظ على جميع الرسائل مرتبة من الأقدم للأحدث
            val fallbackTime = currentIsoTimestamp()
            val sortedMessages = matchedMessages
                .distinctBy { it.id }
                .sortedBy { it.createdAt.ifBlank { fallbackTime } }
            val latestMsg = sortedMessages.lastOrNull()

            // إثراء اسم الطرف الآخر وصورته الحقيقية وصفته (عضو مسجل / خطابة معتمدة) من بيانات الطلب
            val enrichedListingTitle = when {
                linkedProfile != null -> "الطلب #${linkedProfile.id} — ${linkedProfile.name}"
                conv.listingTitle.isNotBlank() -> conv.listingTitle
                listingCode.isNotBlank() -> "الطلب #$listingCode"
                else -> "محادثة طلب زواج"
            }

            val isAMe = isCurrentUserIdentifier(conv.participantAId) || isCurrentUserIdentifier(conv.participantAEmail)
            val resolvedBName = when {
                conv.participantBName.isNotBlank() &&
                    conv.participantBName !in listOf("صاحب الطلب", "الطرف الآخر", "عضو مسجل", "مستخدم") ->
                    conv.participantBName
                isAMe && linkedProfile != null && linkedProfile.isMatchmakerSupervised && linkedProfile.matchmakerName.isNotBlank() ->
                    linkedProfile.matchmakerName
                isAMe && linkedProfile != null && linkedProfile.name.isNotBlank() ->
                    linkedProfile.name
                else -> sortedMessages.firstOrNull { it.senderId == conv.participantBId }?.senderName
                    ?.takeIf { it.isNotBlank() && it !in listOf("عضو مسجل", "مستخدم", "زائر المنصة") }
                    ?: "عضو مسجل"
            }

            val resolvedBRole = when {
                linkedProfile?.isMatchmakerSupervised == true || conv.participantBId.startsWith("mm_") || conv.participantBRole == "matchmaker" ->
                    "matchmaker"
                else -> "member"
            }

            val resolvedBPhoto = conv.participantBPhoto.ifBlank {
                linkedProfile?.getSafeAvatarUrl() ?: ""
            }

            val resolvedAName = if (isCurrentUserIdentifier(conv.participantAId) || isCurrentUserIdentifier(conv.participantAEmail)) {
                currentChatUserName().ifBlank { conv.participantAName }
            } else {
                conv.participantAName.takeIf { it.isNotBlank() && it != "زائر المنصة" }
                    ?: sortedMessages.firstOrNull { !isCurrentUserIdentifier(it.senderId) }?.senderName
                    ?: "عضو مسجل"
            }

            val resolvedARole = if (conv.participantAId.startsWith("mm_") || conv.participantARole == "matchmaker") {
                "matchmaker"
            } else {
                "member"
            }

            val resolvedAPhoto = if (isCurrentUserIdentifier(conv.participantAId)) {
                _currentMember.value?.avatarUrl ?: conv.participantAPhoto
            } else {
                conv.participantAPhoto
            }

            val unreadFromMessages = if (myAliases.isNotEmpty()) {
                sortedMessages.count { msg ->
                    !isCurrentUserIdentifier(msg.senderId) &&
                        !isCurrentUserIdentifier(msg.senderEmail) &&
                        !msg.isRead &&
                        msg.status != "read"
                }
            } else 0

            val unreadFromMap = if (myAliases.isNotEmpty()) {
                conv.unreadCountMap.entries
                    .firstOrNull { (k, _) -> isCurrentUserIdentifier(k) }
                    ?.value ?: 0
            } else 0

            val unread = if (sortedMessages.isNotEmpty()) {
                unreadFromMessages
            } else if (conv.lastSenderId.isNotBlank() && isCurrentUserIdentifier(conv.lastSenderId)) {
                0
            } else {
                maxOf(unreadFromMap, conv.unreadCount)
            }

            val updatedParticipants = listOf(conv.participantAId, conv.participantBId)
                .filter { it.isNotBlank() }
                .distinct()
                .ifEmpty { conv.participants }

            val updatedParticipantNames = LinkedHashMap<String, String>().apply {
                putAll(conv.participantNames)
                if (conv.participantAId.isNotBlank() && resolvedAName.isNotBlank()) {
                    put(conv.participantAId, resolvedAName)
                }
                if (conv.participantBId.isNotBlank() && resolvedBName.isNotBlank()) {
                    put(conv.participantBId, resolvedBName)
                }
            }

            val updatedUnreadMap = LinkedHashMap<String, Int>().apply {
                for (uid in updatedParticipants) put(uid, 0)
                putAll(conv.unreadCountMap)
                if (myPrimaryId != null) {
                    put(myPrimaryId, unread)
                }
            }

            val effectiveLastAt = latestMsg?.createdAt?.ifBlank { null }
                ?: conv.lastMessageAt.ifBlank { conv.updatedAt }

            val updatedConv = conv.copy(
                listingId = listingCode.ifBlank { conv.listingId },
                listingCode = listingCode.ifBlank { conv.listingCode },
                listingTitle = enrichedListingTitle,
                participants = updatedParticipants,
                participantNames = updatedParticipantNames,
                participantAName = resolvedAName,
                participantARole = resolvedARole,
                participantAPhoto = resolvedAPhoto,
                participantBName = resolvedBName,
                participantBRole = resolvedBRole,
                participantBPhoto = resolvedBPhoto,
                messages = sortedMessages,
                lastMessage = latestMsg?.text ?: conv.lastMessage,
                lastMessageAt = effectiveLastAt,
                lastSenderId = latestMsg?.senderId ?: conv.lastSenderId,
                unreadCountMap = updatedUnreadMap,
                updatedAt = effectiveLastAt,
                unreadCount = unread
            )

            synchronized(localConversationsMap) {
                localConversationsMap[updatedConv.id] = updatedConv
            }
            updatedConv
        }

        // 6. تصفية المحادثات الخاصة بالمستخدم المسجل الحالي (أو كل المحادثات للإدارة)
        val visibleConversations = if (_isAdminLoggedIn.value) {
            enrichedList
        } else if (myAliases.isNotEmpty() || myPrimaryId != null) {
            enrichedList.filter { conv ->
                val partInArray = conv.participants.any { isCurrentUserIdentifier(it) }
                val partAMine = isCurrentUserIdentifier(conv.participantAId) ||
                    isCurrentUserIdentifier(conv.participantAEmail) ||
                    isCurrentUserIdentifier(conv.participantAName)
                val partBMine = isCurrentUserIdentifier(conv.participantBId) ||
                    isCurrentUserIdentifier(conv.participantBEmail) ||
                    isCurrentUserIdentifier(conv.participantBName)
                val msgMine = conv.messages.any {
                    isCurrentUserIdentifier(it.senderId) ||
                        isCurrentUserIdentifier(it.senderEmail) ||
                        isCurrentUserIdentifier(it.receiverId) ||
                        isCurrentUserIdentifier(it.senderName)
                }
                val ownsLinkedProfile = conv.listingCode.isNotBlank() &&
                    ("profile_owner_${conv.listingCode}".lowercase(Locale.ROOT) in myAliases)

                partInArray || partAMine || partBMine || msgMine || ownsLinkedProfile
            }
        } else {
            emptyList()
        }

        _conversations.value = visibleConversations.sortedByDescending { it.lastTimestamp }

        if (persistToPrefs) {
            saveChatStateToPrefs()
        }
    }

    private fun parseProfileFromDocument(doc: DocumentSnapshot): MarriageProfile? {
        val data = doc.data ?: return null
        return parseProfileFromMap(data, fallbackId = doc.id)
    }

    private fun firstNonBlankString(data: Map<String, Any?>, vararg keys: String): String {
        for (key in keys) {
            val raw = data[key] ?: continue
            if (raw == JSONObject.NULL) continue
            val str = when (raw) {
                is String -> raw.trim()
                is Number -> raw.toString().trim()
                else -> ""
            }
            if (str.isNotBlank() && !str.equals("null", ignoreCase = true)) {
                return str
            }
        }
        return ""
    }

    private fun firstBoolean(data: Map<String, Any?>, vararg keys: String): Boolean? {
        for (key in keys) {
            val raw = data[key] ?: continue
            if (raw == JSONObject.NULL) continue
            when (raw) {
                is Boolean -> return raw
                is String -> {
                    val trimmed = raw.trim().lowercase(Locale.ROOT)
                    if (trimmed == "true" || trimmed == "1") return true
                    if (trimmed == "false" || trimmed == "0") return false
                }
                is Number -> return raw.toInt() != 0
            }
        }
        return null
    }

    private fun firstNumber(data: Map<String, Any?>, vararg keys: String): Number? {
        for (key in keys) {
            val raw = data[key] ?: continue
            if (raw == JSONObject.NULL) continue
            when (raw) {
                is Number -> return raw
                is String -> {
                    val trimmed = raw.trim()
                    trimmed.toLongOrNull()?.let { return it }
                    trimmed.toDoubleOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseProfileFromMap(data: Map<String, Any?>, fallbackId: String = ""): MarriageProfile? {
        val id = firstNonBlankString(data, "id", "profile_id", "profileId").ifBlank { fallbackId }.trim()
        if (id.isBlank()) return null

        val genderRaw = firstNonBlankString(data, "gender").lowercase(Locale.ROOT)
        val rawMaritalStatus = firstNonBlankString(data, "marital_status", "maritalStatus")
        val inferredGenderFromMarital = when {
            rawMaritalStatus.contains("عزباء") ||
                rawMaritalStatus.contains("مطلقة") ||
                rawMaritalStatus.contains("أرملة") ||
                rawMaritalStatus.contains("متزوجة") -> "female"
            rawMaritalStatus.contains("أعزب") ||
                rawMaritalStatus.contains("مطلق") ||
                rawMaritalStatus.contains("أرمل") ||
                rawMaritalStatus.contains("متزوج") -> "male"
            else -> ""
        }
        val isFemaleBool = firstBoolean(data, "is_female", "isFemale")
            ?: when {
                genderRaw == "male" -> false
                genderRaw == "female" -> true
                inferredGenderFromMarital == "male" -> false
                inferredGenderFromMarital == "female" -> true
                else -> true
            }
        val effectiveGender = if (genderRaw == "male" || genderRaw == "female") {
            genderRaw
        } else if (isFemaleBool) {
            "female"
        } else {
            "male"
        }

        val regionVal = firstNonBlankString(data, "region", "city").ifBlank { "الرياض" }
        val cityVal = firstNonBlankString(data, "city", "region").ifBlank { regionVal }

        val rawVisible = firstBoolean(data, "photo_visible", "photoVisible")
        val rawPrivacy = firstNonBlankString(data, "photo_privacy", "photoPrivacy").lowercase(Locale.ROOT)
        val effectivePrivacy = when {
            rawPrivacy == "hidden" || rawVisible == false -> "hidden"
            rawPrivacy == "public" -> "public"
            else -> "public"
        }
        val effectiveVisible = effectivePrivacy != "hidden"

        val rawStoragePath = firstNonBlankString(data, "storage_path", "storagePath")
        val rawPhotoCandidate = firstNonBlankString(
            data,
            "photo_url", "photoUrl", "avatar_url", "avatar", "image_url", "imageUrl", "image", "photo"
        )
        val resolvedPhotoUrl = when {
            rawPhotoCandidate.startsWith("https://", ignoreCase = true) ||
                rawPhotoCandidate.startsWith("http://", ignoreCase = true) ||
                rawPhotoCandidate.startsWith("data:image/", ignoreCase = true) -> rawPhotoCandidate
            rawPhotoCandidate.startsWith("/9j/") -> "data:image/jpeg;base64,$rawPhotoCandidate"
            rawPhotoCandidate.startsWith("iVBOR") -> "data:image/png;base64,$rawPhotoCandidate"
            rawPhotoCandidate.startsWith("UklGR") -> "data:image/webp;base64,$rawPhotoCandidate"
            rawPhotoCandidate.contains("/") -> MediaManager.buildPublicUrlFromStoragePath(rawPhotoCandidate)
            rawStoragePath.isNotBlank() -> MediaManager.buildPublicUrlFromStoragePath(rawStoragePath)
            else -> rawPhotoCandidate
        }
        val resolvedRole = firstNonBlankString(data, "role").ifBlank { "user" }
        val resolvedOwnerId = firstNonBlankString(data, "owner_id", "ownerId", "user_id", "userId")
        val resolvedPublisherType = firstNonBlankString(data, "publisher_type", "publisherType").ifBlank {
            if (resolvedRole.equals("matchmaker", ignoreCase = true)) "matchmaker" else "member"
        }
        val explicitMmUsername = firstNonBlankString(data, "matchmaker_username", "matchmakerUsername")
            .lowercase(Locale.ROOT)
            .removePrefix("@")
        val resolvedMmUsername = if (explicitMmUsername.isNotBlank()) {
            explicitMmUsername
        } else if (resolvedRole.equals("matchmaker", ignoreCase = true) && resolvedOwnerId.isNotBlank()) {
            resolvedOwnerId.lowercase(Locale.ROOT).removePrefix("@")
        } else {
            ""
        }
        val knownMatchmaker = if (resolvedMmUsername.isNotBlank()) {
            _matchmakers.value.firstOrNull { it.cleanId == resolvedMmUsername }
        } else {
            null
        }
        val resolvedMmName = firstNonBlankString(data, "matchmaker_name", "matchmakerName")
            .ifBlank { knownMatchmaker?.displayName.orEmpty() }
            .ifBlank { if (resolvedMmUsername.isNotBlank()) "الخطابة $resolvedMmUsername" else "" }
        val resolvedMmPhone = firstNonBlankString(data, "matchmaker_phone", "matchmakerPhone")
            .ifBlank { knownMatchmaker?.phone.orEmpty() }
        val resolvedCreatedAt = parseAnyTimestampToIso(data["created_at"], data["createdAt"])
        val resolvedUpdatedAt = parseAnyTimestampToIso(data["updated_at"], data["updatedAt"], data["created_at"], data["createdAt"])

        return MarriageProfile(
            id = id,
            name = firstNonBlankString(data, "name", "display_name", "displayName").ifBlank { "طلب زواج #$id" },
            age = firstNumber(data, "age")?.toInt()?.coerceIn(18, 90) ?: 28,
            height = firstNumber(data, "height")?.toInt()?.coerceIn(130, 220) ?: 165,
            weight = firstNumber(data, "weight")?.toInt()?.coerceIn(35, 180) ?: 65,
            marriageType = firstNonBlankString(data, "marriage_type", "marriageType").ifBlank { "زواج مسيار شرعي" },
            country = firstNonBlankString(data, "country").ifBlank { "السعودية" },
            region = regionVal,
            city = cityVal,
            maritalStatus = rawMaritalStatus.ifBlank {
                if (effectiveGender == "female") "مطلقة" else "أعزب"
            },
            bio = firstNonBlankString(data, "description", "bio", "about"),
            photoUrl = resolvedPhotoUrl,
            storagePath = firstNonBlankString(data, "storage_path", "storagePath"),
            photoMimeType = firstNonBlankString(data, "photo_mime_type", "photoMimeType", "mime_type", "mimeType").ifBlank { "image/webp" },
            photoSizeBytes = firstNumber(data, "photo_size_bytes", "photoSizeBytes", "size_bytes", "sizeBytes")?.toLong() ?: 0L,
            photoVisible = effectiveVisible,
            photoPrivacy = effectivePrivacy,
            gender = effectiveGender,
            isFemale = effectiveGender == "female",
            isVerified = firstBoolean(data, "is_verified", "isVerified") ?: true,
            role = resolvedRole,
            status = firstNonBlankString(data, "status").ifBlank { "approved" },
            publisherType = resolvedPublisherType,
            ownerId = resolvedOwnerId,
            ownerEmail = firstNonBlankString(data, "owner_email", "ownerEmail").lowercase(Locale.ROOT),
            whatsappCode = firstNonBlankString(data, "whatsapp_code", "whatsappCode").ifBlank { "+966" },
            whatsappNumber = firstNonBlankString(data, "whatsapp_number", "whatsappNumber", "whatsapp", "phone"),
            chatOnly = firstBoolean(data, "chat_only", "chatOnly") ?: false,
            matchmakerName = resolvedMmName,
            matchmakerUsername = resolvedMmUsername,
            matchmakerPhone = resolvedMmPhone,
            createdAt = resolvedCreatedAt,
            approvedAt = parseAnyTimestampToIso(data["approved_at"], data["approvedAt"]),
            publishedAt = parseAnyTimestampToIso(data["published_at"], data["publishedAt"]),
            updatedAt = resolvedUpdatedAt,
            image = firstNonBlankString(data, "image"),
            imageUrl = firstNonBlankString(data, "image_url", "imageUrl"),
            photo = firstNonBlankString(data, "photo"),
            avatar = firstNonBlankString(data, "avatar", "avatar_url", "photo_url", "photoUrl")
        )
    }

    private fun parseMatchmakerFromMap(data: Map<String, Any?>, fallbackId: String = ""): MatchmakerAccount? {
        val username = firstNonBlankString(data, "username", "id", "user_id", "userId")
            .ifBlank { fallbackId }
            .trim()
            .lowercase(Locale.ROOT)
            .removePrefix("@")
        if (username.isBlank()) return null
        val displayName = firstNonBlankString(data, "display_name", "displayName", "name")
            .ifBlank { "الخطابة $username" }
        val phone = firstNonBlankString(data, "phone", "whatsapp").ifBlank { "966556164209" }
        val isVerifiedCol = firstBoolean(data, "is_verified", "isVerified")
        val isArchived = firstBoolean(data, "is_archived", "isArchived") ?: (isVerifiedCol == false)
        val createdAt = parseAnyTimestampToIso(data["created_at"], data["createdAt"]).ifBlank { "2026-01-01T00:00:00.000Z" }
        val updatedAt = parseAnyTimestampToIso(data["updated_at"], data["updatedAt"], data["created_at"], data["createdAt"]).ifBlank { createdAt }
        return MatchmakerAccount(
            username = username,
            password = "",
            phone = phone,
            displayName = displayName,
            isArchived = isArchived,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun parseMatchmakerFromJsonObject(item: JSONObject): MatchmakerAccount? {
        return parseMatchmakerFromMap(jsonObjectToMap(item))
    }

    private fun parseMatchmakerFromDocument(doc: DocumentSnapshot): MatchmakerAccount? {
        val data = doc.data ?: return null
        return parseMatchmakerFromMap(data, fallbackId = doc.id)
    }

    private fun mergeMatchmakers(incoming: List<MatchmakerAccount>, replaceExisting: Boolean = false) {
        val mergedMap = linkedMapOf<String, MatchmakerAccount>()
        if (!replaceExisting) {
            for (m in _matchmakers.value) {
                mergedMap[m.cleanId] = m.copy(password = "")
            }
        }
        synchronized(firestoreMatchmakersMap) {
            for (m in firestoreMatchmakersMap.values) {
                mergedMap[m.cleanId] = m.copy(password = "")
            }
        }
        for (m in incoming) {
            mergedMap[m.cleanId] = m.copy(password = "")
        }
        _matchmakers.value = mergedMap.values.filter { !it.isArchived }
    }

    private fun rebuildMergedProfiles() {
        val combined = linkedMapOf<String, MarriageProfile>()
        val hiddenStatuses = listOf("rejected", "archived", "deleted")
        synchronized(apiProfilesMap) {
            for ((id, p) in apiProfilesMap) {
                if (id !in deletedProfileIds && p.status !in hiddenStatuses) {
                    combined[id] = p
                }
            }
        }
        synchronized(firestoreProfilesMap) {
            for ((id, p) in firestoreProfilesMap) {
                if (id !in deletedProfileIds && p.status !in hiddenStatuses && !combined.containsKey(id)) {
                    combined[id] = p
                }
            }
        }
        synchronized(localProfilesMap) {
            for ((id, p) in localProfilesMap) {
                if (id !in deletedProfileIds && p.status !in hiddenStatuses) {
                    val existing = combined[id]
                    val localTime = p.updatedAt.ifBlank { p.createdAt }
                    val remoteTime = existing?.updatedAt?.ifBlank { existing.createdAt } ?: ""
                    if (existing == null || localTime >= remoteTime) {
                        combined[id] = p
                    }
                }
            }
        }
        val mmLookup = _matchmakers.value.associateBy { it.cleanId }
        val enriched = combined.values.map { p ->
            if (p.matchmakerUsername.isNotBlank()) {
                val mm = mmLookup[p.matchmakerUsername.lowercase(Locale.ROOT)]
                if (mm != null && (p.matchmakerName.isBlank() || p.matchmakerName == "الخطابة ${mm.cleanId}")) {
                    p.copy(
                        matchmakerName = mm.displayName.ifBlank { p.matchmakerName },
                        matchmakerPhone = p.matchmakerPhone.ifBlank { mm.phone }
                    )
                } else {
                    p
                }
            } else {
                p
            }
        }
        _profiles.value = enriched.sortedWith(compareProfilesByTrendAndPhoto)
    }

    /**
     * تحديث فوري ومباشر لجميع العروض والخطابات والقصص من Supabase مع منع التزامن المكرر.
     */
    fun refreshAllNow(isUserInitiated: Boolean = true) {
        if (!isUserInitiated && !isSyncInProgress.compareAndSet(false, true)) {
            return
        }
        if (isUserInitiated) {
            isSyncInProgress.set(true)
        }
        repoScope.launch {
            try {
                if (isUserInitiated) {
                    _isRefreshing.value = true
                    lastProfilesFetchError = null
                    lastMatchmakersFetchError = null
                    lastStoriesFetchError = null
                    _lastSyncError.value = null
                } else if (_profiles.value.isEmpty()) {
                    _isInitialLoading.value = true
                }
                coroutineScope {
                    val profilesJob = async { fetchProfilesFromServer(force = isUserInitiated) }
                    val matchmakersJob = async { fetchMatchmakersFromServer() }
                    val storiesJob = async { fetchStoriesFromServer() }
                    val settingsJob = async { fetchPlatformSettingsFromSupabase() }
                    profilesJob.await()
                    matchmakersJob.await()
                    storiesJob.await()
                    settingsJob.await()
                }
                rebuildMergedProfiles()
                if (hasChatIdentity()) {
                    fetchChatStateFromServer()
                }
                if (isAuthenticatedAndVerified()) {
                    fetchUserInteractionsFromSupabase()
                }
                if (_isAdminLoggedIn.value) {
                    fetchReportsFromSupabase()
                }
                val nowMs = System.currentTimeMillis()
                val cooldownMs = if (isUserInitiated) 30_000L else 5L * 60L * 1000L
                val quotaCooldownActive = (nowMs - lastFirestoreQuotaBlockedMillis) < cooldownMs
                val needsAutoRecovery = !quotaCooldownActive && (
                    _profiles.value.isEmpty() ||
                        _matchmakers.value.isEmpty() ||
                        !prefs.getBoolean("has_auto_synced_firestore_to_supabase_v3", false)
                    )
                if (needsAutoRecovery) {
                    recoverAndAutoMigrateFromFirestoreIfNeeded()
                }
            } finally {
                _isRefreshing.value = false
                _isInitialLoading.value = false
                _lastSyncError.value = buildCombinedSyncError()
                isSyncInProgress.set(false)
            }
        }
    }

    /**
     * تُستدعى تلقائياً عند عودة التطبيق للواجهة (onResume) أو استعادة اتصال الشبكة.
     */
    fun onAppResumed() {
        if (isSyncInProgress.get()) return
        val now = System.currentTimeMillis()
        val needsSync = _profiles.value.isEmpty() ||
            _stories.value.isEmpty() ||
            _matchmakers.value.isEmpty() ||
            _lastSyncError.value != null ||
            (now - lastSuccessfulSyncMillis) > 12_000L
        if (needsSync) {
            refreshAllNow(isUserInitiated = false)
        }
    }

    suspend fun syncAllFromServer(withRetry: Boolean = true) = withContext(Dispatchers.IO) {
        if (!isSyncInProgress.compareAndSet(false, true)) {
            return@withContext
        }
        try {
            if (_profiles.value.isEmpty()) {
                _isInitialLoading.value = true
            }

            var profilesOk = false
            var matchmakersOk = false
            var storiesOk = false

            coroutineScope {
                val pDeferred = async { fetchProfilesFromServer(force = false) }
                val mDeferred = async { fetchMatchmakersFromServer() }
                val sDeferred = async { fetchStoriesFromServer() }
                val cfgDeferred = async { fetchPlatformSettingsFromSupabase() }
                profilesOk = pDeferred.await()
                matchmakersOk = mDeferred.await()
                storiesOk = sDeferred.await()
                cfgDeferred.await()
            }

            if (hasChatIdentity()) {
                fetchChatStateFromServer()
            }
            if (isAuthenticatedAndVerified()) {
                fetchUserInteractionsFromSupabase()
            }
            if (_isAdminLoggedIn.value) {
                fetchReportsFromSupabase()
            }

            // تحديث الواجهة فوراً بعد أول محاولة مباشرة من Supabase (سواء بالبيانات أو برسالة الخطأ الحقيقية)
            _isInitialLoading.value = false
            _lastSyncError.value = buildCombinedSyncError()

            // استرجاع ومزامنة تلقائية للبيانات القديمة من Firestore إذا كانت جداول Supabase فارغة أو لم يكتمل ترحيلها بعد
            val nowMs = System.currentTimeMillis()
            val quotaCooldownActive = (nowMs - lastFirestoreQuotaBlockedMillis) < 5L * 60L * 1000L
            val needsAutoRecovery = !quotaCooldownActive && (
                _profiles.value.isEmpty() ||
                    _matchmakers.value.isEmpty() ||
                    !prefs.getBoolean("has_auto_synced_firestore_to_supabase_v3", false)
                )
            if (needsAutoRecovery) {
                repoScope.launch {
                    recoverAndAutoMigrateFromFirestoreIfNeeded()
                }
            }

            if (profilesOk && matchmakersOk && storiesOk) {
                lastSuccessfulSyncMillis = System.currentTimeMillis()
                return@withContext
            }

            if (!withRetry) {
                return@withContext
            }

            // إعادة محاولة سريعة في الخلفية فقط للجداول التي فشل جلبها مع إبقاء رسالة الخطأ الحقيقية ظاهرة حتى النجاح
            val backoffDelaysMs = listOf(2_500L, 6_000L)
            for (delayMs in backoffDelaysMs) {
                delay(delayMs)
                coroutineScope {
                    val pDeferred = if (!profilesOk) async { fetchProfilesFromServer(force = true) } else null
                    val mDeferred = if (!matchmakersOk) async { fetchMatchmakersFromServer() } else null
                    val sDeferred = if (!storiesOk) async { fetchStoriesFromServer() } else null
                    if (pDeferred != null) profilesOk = pDeferred.await()
                    if (mDeferred != null) matchmakersOk = mDeferred.await()
                    if (sDeferred != null) storiesOk = sDeferred.await()
                }
                _lastSyncError.value = buildCombinedSyncError()
                if (profilesOk && matchmakersOk && storiesOk) {
                    lastSuccessfulSyncMillis = System.currentTimeMillis()
                    return@withContext
                }
            }
        } finally {
            _isInitialLoading.value = false
            isSyncInProgress.set(false)
        }
    }

    /**
     * جلب أول دفعة من العروض (30 عنصراً) من Supabase بنظام التحميل التدريجي (Pagination)
     * مع منع تداخل الطلبات (Single-Flight Mutex) لتقليل استهلاك البيانات (Egress) وتسريع فتح الشاشة الرئيسية.
     */
    suspend fun fetchProfilesFromServer(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        profilesFetchMutex.withLock {
            val nowMs = System.currentTimeMillis()
            if (!force &&
                apiProfilesMap.isNotEmpty() &&
                (nowMs - lastProfilesFetchSuccessMillis) < 4_000L
            ) {
                lastProfilesFetchError = null
                _lastSyncError.value = buildCombinedSyncError()
                _isInitialLoading.value = false
                return@withLock true
            }

            val pageSize = PROFILES_PAGE_SIZE
            var useIdOrder = true
            val query = "select=*&order=id.desc&limit=$pageSize&offset=0"

            var result = SupabaseClient.executeRest(
                method = "GET",
                table = "profiles",
                query = query
            )

            // إذا تسبب الفرز ببطء أو مهلة 57014 ننتقل فوراً لاستعلام أخف بدون ORDER BY
            if (result.isFailure) {
                val errText = result.exceptionOrNull()?.message.orEmpty()
                val isTimeoutOrOrderErr = errText.contains("57014") ||
                    errText.contains("statement timeout", ignoreCase = true) ||
                    errText.contains("42703")

                if (isTimeoutOrOrderErr) {
                    useIdOrder = false
                    result = SupabaseClient.executeRest(
                        method = "GET",
                        table = "profiles",
                        query = "select=*&limit=$pageSize&offset=0"
                    )
                }
            }

            if (result.isFailure) {
                val errMsg = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
                    ?: "تعذر جلب العروض من Supabase"
                Log.e(TAG, "Failed fetching first profiles page from Supabase: $errMsg")
                lastProfilesFetchError = errMsg
                _lastSyncError.value = buildCombinedSyncError()
                _isInitialLoading.value = false
                return@withLock false
            }

            val freshMap = linkedMapOf<String, MarriageProfile>()
            val responseStr = result.getOrNull().orEmpty().trim()
            val pageCount = try {
                if (responseStr.isEmpty()) {
                    0
                } else {
                    val array = JSONArray(responseStr)
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        parseProfileFromJsonObject(item)?.let { p ->
                            if (p.id !in deletedProfileIds && p.status !in listOf("rejected", "archived", "deleted")) {
                                freshMap[p.id] = p
                            }
                        }
                    }
                    array.length()
                }
            } catch (e: Exception) {
                val errMsg = "خطأ في قراءة بيانات العروض: ${e.message ?: e.javaClass.simpleName}"
                Log.e(TAG, errMsg, e)
                lastProfilesFetchError = errMsg
                _lastSyncError.value = buildCombinedSyncError()
                _isInitialLoading.value = false
                return@withLock false
            }

            profilesUseIdOrder = useIdOrder
            nextProfilesOffset = pageCount
            _hasMoreProfiles.value = pageCount >= pageSize && nextProfilesOffset < MAX_PAGINATED_PROFILES_CAP

            synchronized(apiProfilesMap) {
                apiProfilesMap.clear()
                apiProfilesMap.putAll(freshMap)
            }
            rebuildMergedProfiles()
            saveCachedRemoteProfilesToPrefs()
            val doneMs = System.currentTimeMillis()
            lastSuccessfulSyncMillis = doneMs
            lastProfilesFetchSuccessMillis = doneMs
            lastProfilesFetchError = null
            _lastSyncError.value = buildCombinedSyncError()
            _isInitialLoading.value = false
            true
        }
    }

    /**
     * تحميل الدفعة التالية (30 عنصراً) من العروض تدريجياً عند التمرير في الشاشة الرئيسية.
     */
    suspend fun loadNextProfilesPage(): Boolean = withContext(Dispatchers.IO) {
        if (!_hasMoreProfiles.value || nextProfilesOffset >= MAX_PAGINATED_PROFILES_CAP) {
            return@withContext false
        }
        profilesFetchMutex.withLock {
            if (!_hasMoreProfiles.value || nextProfilesOffset >= MAX_PAGINATED_PROFILES_CAP) {
                return@withLock false
            }
            _isLoadingMoreProfiles.value = true
            try {
                val pageSize = PROFILES_PAGE_SIZE
                val offset = nextProfilesOffset
                var useIdOrder = profilesUseIdOrder
                val query = if (useIdOrder) {
                    "select=*&order=id.desc&limit=$pageSize&offset=$offset"
                } else {
                    "select=*&limit=$pageSize&offset=$offset"
                }

                var result = SupabaseClient.executeRest(
                    method = "GET",
                    table = "profiles",
                    query = query
                )

                if (result.isFailure && useIdOrder) {
                    val errText = result.exceptionOrNull()?.message.orEmpty()
                    val isTimeoutOrOrderErr = errText.contains("57014") ||
                        errText.contains("statement timeout", ignoreCase = true) ||
                        errText.contains("42703")
                    if (isTimeoutOrOrderErr) {
                        useIdOrder = false
                        profilesUseIdOrder = false
                        result = SupabaseClient.executeRest(
                            method = "GET",
                            table = "profiles",
                            query = "select=*&limit=$pageSize&offset=$offset"
                        )
                    }
                }

                if (result.isFailure) {
                    val errMsg = result.exceptionOrNull()?.message ?: "خطأ في تحميل الدفعة التالية"
                    Log.w(TAG, "loadNextProfilesPage failed at offset=$offset: $errMsg")
                    return@withLock false
                }

                val responseStr = result.getOrNull().orEmpty().trim()
                val batchMap = linkedMapOf<String, MarriageProfile>()
                val pageCount = try {
                    if (responseStr.isEmpty()) {
                        0
                    } else {
                        val array = JSONArray(responseStr)
                        for (i in 0 until array.length()) {
                            val item = array.optJSONObject(i) ?: continue
                            parseProfileFromJsonObject(item)?.let { p ->
                                if (p.id !in deletedProfileIds && p.status !in listOf("rejected", "archived", "deleted")) {
                                    batchMap[p.id] = p
                                }
                            }
                        }
                        array.length()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "loadNextProfilesPage parse error: ${e.message}")
                    return@withLock false
                }

                nextProfilesOffset = offset + pageCount
                _hasMoreProfiles.value = pageCount >= pageSize && nextProfilesOffset < MAX_PAGINATED_PROFILES_CAP

                if (batchMap.isNotEmpty()) {
                    synchronized(apiProfilesMap) {
                        apiProfilesMap.putAll(batchMap)
                    }
                    rebuildMergedProfiles()
                    saveCachedRemoteProfilesToPrefs()
                }
                pageCount > 0
            } finally {
                _isLoadingMoreProfiles.value = false
            }
        }
    }

    suspend fun fetchMatchmakersFromServer(): Boolean = withContext(Dispatchers.IO) {
        val result = SupabaseClient.executeRest(
            method = "GET",
            table = "matchmakers",
            query = "select=*&limit=100"
        )
        if (result.isFailure) {
            val errMsg = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
                ?: "خطأ غير معروف في جلب الخطابات من Supabase"
            Log.e(TAG, "Failed fetching matchmakers from Supabase: $errMsg")
            lastMatchmakersFetchError = errMsg
            _lastSyncError.value = buildCombinedSyncError()
            return@withContext false
        }

        return@withContext try {
            val responseStr = result.getOrThrow().trim()
            val list = mutableListOf<MatchmakerAccount>()
            if (responseStr.isNotEmpty()) {
                val array = JSONArray(responseStr)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    parseMatchmakerFromJsonObject(item)?.let { mm ->
                        list.add(mm)
                    }
                }
            }
            mergeMatchmakers(list, replaceExisting = true)
            saveCachedMatchmakersToPrefs()
            lastMatchmakersFetchError = null
            _lastSyncError.value = buildCombinedSyncError()
            true
        } catch (e: Exception) {
            val errMsg = "خطأ في قراءة بيانات الخطابات: ${e.message ?: e.javaClass.simpleName}"
            Log.e(TAG, errMsg, e)
            lastMatchmakersFetchError = errMsg
            _lastSyncError.value = buildCombinedSyncError()
            false
        }
    }

    suspend fun fetchStoriesFromServer(): Boolean = withContext(Dispatchers.IO) {
        val result = SupabaseClient.executeRest(
            method = "GET",
            table = "stories",
            query = "select=*&order=created_at.desc&limit=60"
        )
        if (result.isFailure) {
            val errMsg = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
                ?: "خطأ غير معروف في جلب القصص من Supabase"
            Log.e(TAG, "Failed fetching stories from Supabase: $errMsg")
            lastStoriesFetchError = errMsg
            _lastSyncError.value = buildCombinedSyncError()
            return@withContext false
        }

        return@withContext try {
            val responseStr = result.getOrThrow().trim()
            val freshStories = linkedMapOf<String, StoryItem>()
            if (responseStr.isNotEmpty()) {
                val array = JSONArray(responseStr)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    parseStoryFromJsonObject(item)?.let { s ->
                        if (!s.isExpired() && s.id !in deletedStoryIds) {
                            freshStories[s.id] = s
                        }
                    }
                }
            }
            synchronized(apiStoriesMap) {
                apiStoriesMap.clear()
                apiStoriesMap.putAll(freshStories)
            }
            rebuildMergedStories()
            saveCachedRemoteStoriesToPrefs()
            lastStoriesFetchError = null
            _lastSyncError.value = buildCombinedSyncError()
            true
        } catch (e: Exception) {
            val errMsg = "خطأ في قراءة بيانات القصص: ${e.message ?: e.javaClass.simpleName}"
            Log.e(TAG, errMsg, e)
            lastStoriesFetchError = errMsg
            _lastSyncError.value = buildCombinedSyncError()
            false
        }
    }

    suspend fun fetchChatStateFromServer(): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val convsResult = SupabaseClient.executeRest(
                method = "GET",
                table = "conversations",
                query = "select=*&order=created_at.desc"
            )
            val msgsResult = SupabaseClient.executeRest(
                method = "GET",
                table = "messages",
                query = "select=*&order=created_at.desc"
            )
            val convsRes = convsResult.getOrNull()?.trim()
            val msgsRes = msgsResult.getOrNull()?.trim()
            val payloadObj = JSONObject().apply {
                put("conversations", if (!convsRes.isNullOrBlank()) JSONArray(convsRes) else JSONArray())
                put("messages", if (!msgsRes.isNullOrBlank()) JSONArray(msgsRes) else JSONArray())
            }
            parseAndStoreChatStatePayload(payloadObj.toString())
            mergeConversationsAndMessages(persistToPrefs = true)
            convsResult.isSuccess || msgsResult.isSuccess
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching chat state from Supabase: ${e.message}")
            false
        }
    }

    /**
     * استرجاع تلقائي ذكي للعروض والخطابات والقصص المنشورة سابقاً في Firestore عند فراغ Supabase أو قبل اكتمال الترحيل:
     * 1) يعرض البيانات القديمة والصور فوراً داخل التطبيق حتى لا يختفي أي عرض أو خطابة.
     * 2) ينسخ السجلات تلقائياً إلى Supabase في الخلفية عبر on_conflict=id مع المعالجة الذاتية للأعمدة.
     */
    private suspend fun recoverAndAutoMigrateFromFirestoreIfNeeded() = withContext(Dispatchers.IO) {
        if (!autoRecoveryRunning.compareAndSet(false, true)) return@withContext
        try {
            val app = ensureDefaultFirebaseApp(context) ?: return@withContext
            val namedDb = firestore ?: FirebaseFirestore.getInstance(app, NAMED_DATABASE_ID)
            val defaultDb = FirebaseFirestore.getInstance(app)
            var firestoreReadFailed = false

            suspend fun readCollection(collectionName: String): List<Pair<String, Map<String, Any?>>> {
                val out = mutableListOf<Pair<String, Map<String, Any?>>>()
                val namedRes = runCatching { namedDb.collection(collectionName).get().await() }
                namedRes.onSuccess { snapNamed ->
                    for (doc in snapNamed.documents) {
                        doc.data?.let { out.add(doc.id to it) }
                    }
                }.onFailure { err ->
                    firestoreReadFailed = true
                    val msg = err.message.orEmpty()
                    if (msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) || msg.contains("Quota", ignoreCase = true)) {
                        lastFirestoreQuotaBlockedMillis = System.currentTimeMillis()
                    }
                    Log.w(TAG, "Auto-recovery namedDb($collectionName) failed: $msg")
                }
                if (out.isEmpty() && !firestoreReadFailed) {
                    val defRes = runCatching { defaultDb.collection(collectionName).get().await() }
                    defRes.onSuccess { snapDefault ->
                        for (doc in snapDefault.documents) {
                            doc.data?.let { out.add(doc.id to it) }
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "Auto-recovery defaultDb($collectionName) notice: ${err.message}")
                    }
                }
                return out
            }

            val profileDocs = readCollection("profiles")
            val mmDocs = if (!firestoreReadFailed) {
                readCollection("Matchmakers").ifEmpty { readCollection("matchmakers") }
            } else {
                emptyList()
            }
            val storyDocs = if (!firestoreReadFailed) {
                readCollection("stories")
            } else {
                emptyList()
            }

            // 1. عرض كل ما وُجد في الواجهة فوراً حتى يرى المستخدم جميع العروض والخطابات والصور دون تأخير
            var anyUiUpdated = false
            val parsedProfiles = mutableListOf<MarriageProfile>()
            for ((docId, raw) in profileDocs) {
                parseProfileFromMap(raw, fallbackId = docId)?.let { p ->
                    if (p.id !in deletedProfileIds && p.status !in listOf("rejected", "archived", "deleted")) {
                        parsedProfiles.add(p)
                    }
                }
            }
            if (parsedProfiles.isNotEmpty()) {
                synchronized(firestoreProfilesMap) {
                    for (p in parsedProfiles) {
                        firestoreProfilesMap[p.id] = p
                    }
                }
                rebuildMergedProfiles()
                saveCachedRemoteProfilesToPrefs()
                anyUiUpdated = true
            }

            val parsedMatchmakers = mutableListOf<MatchmakerAccount>()
            for ((docId, raw) in mmDocs) {
                parseMatchmakerFromMap(raw, fallbackId = docId)?.let { mm ->
                    if (!mm.isArchived) parsedMatchmakers.add(mm)
                }
            }
            if (parsedMatchmakers.isNotEmpty()) {
                synchronized(firestoreMatchmakersMap) {
                    for (mm in parsedMatchmakers) {
                        firestoreMatchmakersMap[mm.cleanId] = mm
                    }
                }
                mergeMatchmakers(parsedMatchmakers, replaceExisting = false)
                saveCachedMatchmakersToPrefs()
                anyUiUpdated = true
            }

            val parsedStories = mutableListOf<StoryItem>()
            for ((docId, raw) in storyDocs) {
                val obj = JSONObject()
                for ((k, v) in raw) {
                    if (v != null) obj.put(k, v)
                }
                if (!obj.has("id")) obj.put("id", docId)
                parseStoryFromJsonObject(obj)?.let { s ->
                    if (!s.isExpired() && s.id !in deletedStoryIds) {
                        parsedStories.add(s)
                    }
                }
            }
            if (parsedStories.isNotEmpty()) {
                synchronized(firestoreStoriesMap) {
                    for (s in parsedStories) {
                        firestoreStoriesMap[s.id] = s
                    }
                }
                rebuildMergedStories()
                saveCachedRemoteStoriesToPrefs()
                anyUiUpdated = true
            }

            if (anyUiUpdated) {
                _isInitialLoading.value = false
            }

            // 2. نسخ السجلات المفقودة إلى Supabase تلقائياً في الخلفية
            val existingSupaProfileIds = synchronized(apiProfilesMap) { apiProfilesMap.keys.toSet() }
            val nowIso = currentIsoTimestamp()
            var allSyncedOk = !firestoreReadFailed

            for (p in parsedProfiles) {
                if (p.id in existingSupaProfileIds) continue
                val cleanJson = buildProfileSupabaseJson(p, nowIso)
                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "profiles",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    synchronized(apiProfilesMap) { apiProfilesMap[p.id] = p }
                } else {
                    allSyncedOk = false
                }
            }

            for (mm in parsedMatchmakers) {
                val cleanMmJson = JSONObject()
                    .put("id", mm.cleanId)
                    .put("user_id", mm.cleanId)
                    .put("name", mm.displayName.ifBlank { mm.cleanId })
                    .put("phone", mm.phone)
                    .put("whatsapp", mm.phone)
                    .put("is_verified", !mm.isArchived)
                    .put("created_at", mm.createdAt.ifBlank { nowIso })
                    .put("updated_at", mm.updatedAt.ifBlank { nowIso })
                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "matchmakers",
                    query = "on_conflict=id",
                    jsonBody = cleanMmJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isFailure) {
                    allSyncedOk = false
                }
            }

            val existingSupaStoryIds = synchronized(apiStoriesMap) { apiStoriesMap.keys.toSet() }
            val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            val defaultExpiresIso = isoFormat.format(java.util.Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            for (s in parsedStories) {
                if (s.id in existingSupaStoryIds) continue
                val expiresIso = if (s.expiresAtMillis > 0L) isoFormat.format(java.util.Date(s.expiresAtMillis)) else defaultExpiresIso
                val cleanStoryJson = JSONObject()
                    .put("id", s.id)
                    .put("owner_id", s.authorId.ifBlank { "story_owner_${s.id}" })
                    .put("user_name", s.authorName.ifBlank { "عضو موثق" })
                    .put("user_avatar", s.authorAvatar)
                    .put("country", s.country.ifBlank { "السعودية" })
                    .put("city", "")
                    .put("content", s.text)
                    .put("photo_url", s.resolvedPhotoUrl())
                    .put("storage_path", s.resolvedStoragePath())
                    .put("expires_at", expiresIso)
                    .put("views_count", s.viewsCount.coerceAtLeast(1))
                    .put("viewers", JSONArray(s.viewers))
                    .put("created_at", s.createdAt.ifBlank { nowIso })
                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "stories",
                    query = "on_conflict=id",
                    jsonBody = cleanStoryJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    synchronized(apiStoriesMap) { apiStoriesMap[s.id] = s }
                } else {
                    allSyncedOk = false
                }
            }

            // لا نضع علامة اكتمال الترحيل التلقائي أبداً إذا فشلت القراءة من Firestore (مثل انتهاء حصة القراءة اليومية 429)
            if (allSyncedOk && !firestoreReadFailed && (parsedProfiles.isNotEmpty() || parsedMatchmakers.isNotEmpty())) {
                prefs.edit().putBoolean("has_auto_synced_firestore_to_supabase_v3", true).apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-recovery from Firestore notice: ${e.message}")
        } finally {
            autoRecoveryRunning.set(false)
        }
    }

    private fun normalizeMaritalStatusForGender(rawMarital: String, isFemale: Boolean): String {
        val clean = rawMarital.trim()
        return when {
            clean.isBlank() -> if (isFemale) "مطلقة" else "أعزب"
            clean.contains("أعزب") || clean.contains("عزباء") -> if (isFemale) "عزباء" else "أعزب"
            clean.contains("مطلق") -> if (isFemale) "مطلقة" else "مطلق"
            clean.contains("أرمل") -> if (isFemale) "أرملة" else "أرمل"
            clean.contains("متزوج") -> if (isFemale) "متزوجة" else "متزوج"
            else -> clean
        }
    }

    /**
     * يبني حمولة JSON مطابقة 100% لأعمدة جدول public.profiles الفعلي في Supabase (21 عموداً فقط)
     * لضمان الحفظ الفوري في طلب HTTP واحد دون أي أخطاء PGRST204.
     */
    private fun buildProfileSupabaseJson(p: MarriageProfile, nowIso: String = currentIsoTimestamp()): JSONObject {
        val effCity = p.region.ifBlank { p.city.ifBlank { "الرياض" } }
        val effPhoto = p.getSafeAvatarUrl()
        val effPrivacy = if (p.photoPrivacy == "hidden" || !p.photoVisible) "hidden" else "public"
        val isMm = p.isMatchmakerSupervised || p.role.equals("matchmaker", ignoreCase = true)
        val effRole = if (isMm) "matchmaker" else "member"
        val effOwnerId = when {
            isMm && p.matchmakerUsername.isNotBlank() -> p.matchmakerUsername.lowercase(Locale.ROOT).removePrefix("@")
            p.ownerId.isNotBlank() -> p.ownerId
            else -> "owner_${p.id}"
        }
        val effMarital = normalizeMaritalStatusForGender(p.maritalStatus, p.effectiveFemale)
        val effWhatsapp = if (p.chatOnly) {
            ""
        } else {
            val rawNum = p.whatsappNumber.trim()
            when {
                rawNum.isBlank() -> ""
                rawNum.startsWith("+") -> rawNum
                else -> {
                    val codeDigits = p.whatsappCode.filter { it.isDigit() }
                    val numDigits = rawNum.filter { it.isDigit() }
                    when {
                        numDigits.isBlank() -> ""
                        codeDigits.isNotBlank() && numDigits.startsWith(codeDigits) -> "+$numDigits"
                        codeDigits.isNotBlank() -> "+$codeDigits${numDigits.trimStart('0')}"
                        else -> rawNum
                    }
                }
            }
        }
        return JSONObject()
            .put("id", p.id)
            .put("owner_id", effOwnerId)
            .put("name", p.name.ifBlank { "عضو #${p.id}" })
            .put("age", p.age.coerceIn(18, 90))
            .put("country", p.country.ifBlank { "السعودية" })
            .put("city", effCity)
            .put("marital_status", effMarital)
            .put("marriage_type", p.marriageType.ifBlank { "زواج مسيار شرعي" })
            .put("description", p.bio)
            .put("phone", effWhatsapp)
            .put("whatsapp", effWhatsapp)
            .put("photo_url", effPhoto)
            .put("storage_path", p.resolvedStoragePath())
            .put("photo_privacy", effPrivacy)
            .put("chat_only", p.chatOnly)
            .put("photo_visible", effPrivacy != "hidden")
            .put("role", effRole)
            .put("status", p.status.ifBlank { "approved" })
            .put("views_count", 0)
            .put("created_at", p.createdAt.ifBlank { nowIso })
            .put("updated_at", p.updatedAt.ifBlank { nowIso })
    }

    suspend fun migrateFirestoreDataToSupabase(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val app = ensureDefaultFirebaseApp(context) ?: throw Exception("FirebaseApp not initialized")
            val namedDb = firestore ?: FirebaseFirestore.getInstance(app, NAMED_DATABASE_ID)
            val defaultDb = FirebaseFirestore.getInstance(app)

            var pFound = 0
            var pSaved = 0
            var pError = ""

            var mmFound = 0
            var mmSaved = 0
            var mmError = ""

            var sFound = 0
            var sSaved = 0
            var sError = ""

            var convFound = 0
            var convSaved = 0
            var convError = ""

            var msgFound = 0
            var msgSaved = 0
            var msgError = ""

            var sourceReadError = ""

            suspend fun fetchDocs(collectionName: String): Pair<List<Pair<String, Map<String, Any?>>>, String> {
                val list = mutableListOf<Pair<String, Map<String, Any?>>>()
                var readErr = ""
                val namedRes = runCatching { namedDb.collection(collectionName).get().await() }
                namedRes.onSuccess { snapNamed ->
                    for (doc in snapNamed.documents) {
                        doc.data?.let { list.add(doc.id to it) }
                    }
                }.onFailure { err ->
                    val rawMsg = err.message ?: err.javaClass.simpleName
                    readErr = if (rawMsg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) || rawMsg.contains("Quota", ignoreCase = true)) {
                        "انتهت حصة القراءة اليومية المجانية في Firestore مؤقتاً (RESOURCE_EXHAUSTED). تتجدد الحصة تلقائياً الساعة 10–11 صباحاً بتوقيت السعودية."
                    } else {
                        "خطأ قراءة Firestore ($collectionName): $rawMsg"
                    }
                    if (sourceReadError.isBlank()) sourceReadError = readErr
                }
                if (list.isEmpty()) {
                    val defRes = runCatching { defaultDb.collection(collectionName).get().await() }
                    defRes.onSuccess { snapDefault ->
                        for (doc in snapDefault.documents) {
                            doc.data?.let { list.add(doc.id to it) }
                        }
                    }
                }
                return list to readErr
            }

            val nowIso = currentIsoTimestamp()
            val isoFormat = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }

            // --- 1. Profiles (أعمدة Supabase المطابقة فقط بصيغة snake_case لمنع PGRST204) ---
            val (profileDocs, pReadErr) = fetchDocs("profiles")
            if (profileDocs.isEmpty() && pReadErr.isNotBlank()) pError = pReadErr
            pFound = profileDocs.size
            for ((docId, raw) in profileDocs) {
                val id = firstNonBlankString(raw, "id", "profile_id", "profileId").ifBlank { docId }.trim()
                if (id.isBlank()) continue
                val age = (firstNumber(raw, "age")?.toInt() ?: 25).coerceIn(18, 90)
                val country = firstNonBlankString(raw, "country").ifBlank { "السعودية" }
                val city = firstNonBlankString(raw, "city", "region").ifBlank { "الرياض" }
                val name = firstNonBlankString(raw, "name", "display_name", "displayName").ifBlank { "عضو #$id" }
                val ownerId = firstNonBlankString(raw, "owner_id", "ownerId", "user_id", "userId").ifBlank { "owner_$id" }
                val photoUrl = firstNonBlankString(
                    raw,
                    "photo_url", "photoUrl", "avatar_url", "avatar", "image_url", "imageUrl", "image", "photo"
                )
                val storagePath = firstNonBlankString(raw, "storage_path", "storagePath")
                val rawPrivacy = firstNonBlankString(raw, "photo_privacy", "photoPrivacy").lowercase(Locale.ROOT)
                val rawVisible = firstBoolean(raw, "photo_visible", "photoVisible")
                val photoPrivacy = if (rawPrivacy == "hidden" || rawVisible == false) "hidden" else "public"
                val photoVisible = photoPrivacy != "hidden"
                val phone = firstNonBlankString(raw, "phone", "whatsapp_number", "whatsappNumber", "whatsapp")
                val whatsapp = firstNonBlankString(raw, "whatsapp", "whatsapp_number", "whatsappNumber", "phone")
                val chatOnly = firstBoolean(raw, "chat_only", "chatOnly") ?: whatsapp.isBlank()
                val role = firstNonBlankString(raw, "role").ifBlank { "member" }
                val status = firstNonBlankString(raw, "status").ifBlank { "approved" }
                val viewsCount = (firstNumber(raw, "views_count", "viewsCount")?.toInt() ?: 0).coerceAtLeast(0)
                val createdAt = parseAnyTimestampToIso(raw["created_at"], raw["createdAt"]).ifBlank { nowIso }
                val updatedAt = parseAnyTimestampToIso(raw["updated_at"], raw["updatedAt"], raw["created_at"], raw["createdAt"]).ifBlank { createdAt }

                val cleanJson = JSONObject()
                    .put("id", id)
                    .put("owner_id", ownerId)
                    .put("name", name)
                    .put("age", age)
                    .put("country", country)
                    .put("city", city)
                    .put("marital_status", firstNonBlankString(raw, "marital_status", "maritalStatus").ifBlank { "مطلق / مطلقة" })
                    .put("marriage_type", firstNonBlankString(raw, "marriage_type", "marriageType").ifBlank { "زواج مسيار شرعي" })
                    .put("description", firstNonBlankString(raw, "description", "bio", "about"))
                    .put("phone", phone)
                    .put("whatsapp", whatsapp)
                    .put("photo_url", photoUrl)
                    .put("storage_path", storagePath)
                    .put("photo_privacy", photoPrivacy)
                    .put("chat_only", chatOnly)
                    .put("photo_visible", photoVisible)
                    .put("role", role)
                    .put("status", status)
                    .put("views_count", viewsCount)
                    .put("created_at", createdAt)
                    .put("updated_at", updatedAt)

                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "profiles",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    pSaved++
                } else if (pError.isBlank()) {
                    pError = res.exceptionOrNull()?.message ?: "خطأ غير معروف"
                }
            }

            // --- 2. Matchmakers (مجموعة Matchmakers بحرف M كبير في Firestore) ---
            val (mmPrimary, mmReadErr1) = fetchDocs("Matchmakers")
            val mmDocs = mmPrimary.toMutableList()
            if (mmDocs.isEmpty()) {
                val (mmFallback, mmReadErr2) = fetchDocs("matchmakers")
                mmDocs.addAll(mmFallback)
                if (mmDocs.isEmpty() && mmError.isBlank()) {
                    mmError = mmReadErr1.ifBlank { mmReadErr2 }
                }
            }
            mmFound = mmDocs.size
            for ((docId, raw) in mmDocs) {
                val id = firstNonBlankString(raw, "username", "id", "user_id", "userId")
                    .ifBlank { docId }
                    .trim()
                    .lowercase(Locale.ROOT)
                    .removePrefix("@")
                if (id.isBlank()) continue
                val name = firstNonBlankString(raw, "display_name", "displayName", "name").ifBlank { "الخطابة $id" }
                val phone = firstNonBlankString(raw, "phone", "whatsapp")
                val isArchived = firstBoolean(raw, "is_archived", "isArchived") ?: false
                val isVerified = firstBoolean(raw, "is_verified", "isVerified") ?: !isArchived
                val createdAt = parseAnyTimestampToIso(raw["created_at"], raw["createdAt"]).ifBlank { nowIso }
                val updatedAt = parseAnyTimestampToIso(raw["updated_at"], raw["updatedAt"], raw["created_at"], raw["createdAt"]).ifBlank { createdAt }

                val cleanJson = JSONObject()
                    .put("id", id)
                    .put("user_id", firstNonBlankString(raw, "user_id", "userId").ifBlank { id })
                    .put("name", name)
                    .put("phone", phone)
                    .put("whatsapp", firstNonBlankString(raw, "whatsapp", "phone"))
                    .put("is_verified", isVerified)
                    .put("created_at", createdAt)
                    .put("updated_at", updatedAt)

                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "matchmakers",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    mmSaved++
                } else if (mmError.isBlank()) {
                    mmError = res.exceptionOrNull()?.message ?: "خطأ غير معروف"
                }
            }

            // --- 3. Stories (أعمدة جدول stories في Supabase فقط) ---
            val (storyDocs, sReadErr) = fetchDocs("stories")
            if (storyDocs.isEmpty() && sReadErr.isNotBlank()) sError = sReadErr
            sFound = storyDocs.size
            val defaultExpiresIso = isoFormat.format(java.util.Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            for ((docId, raw) in storyDocs) {
                val id = firstNonBlankString(raw, "id", "story_id", "storyId").ifBlank { docId }.trim()
                if (id.isBlank()) continue
                val ownerId = firstNonBlankString(raw, "owner_id", "ownerId", "author_id", "authorId", "user_id", "userId").ifBlank { "story_owner_$id" }
                val userName = firstNonBlankString(raw, "user_name", "userName", "author_name", "authorName", "owner_name", "ownerName", "name").ifBlank { "عضو موثق" }
                val userAvatar = firstNonBlankString(raw, "user_avatar", "userAvatar", "author_avatar", "authorAvatar", "avatar_url")
                val country = firstNonBlankString(raw, "country").ifBlank { "السعودية" }
                val city = firstNonBlankString(raw, "city", "region")
                val content = firstNonBlankString(raw, "content", "text", "caption")
                val photoUrl = firstNonBlankString(raw, "photo_url", "photoUrl", "media_url", "mediaUrl", "image_url", "imageUrl")
                val storagePath = firstNonBlankString(raw, "storage_path", "storagePath")
                val viewsCount = (firstNumber(raw, "views_count", "viewsCount")?.toInt() ?: 1).coerceAtLeast(1)
                val createdAt = parseAnyTimestampToIso(raw["created_at"], raw["createdAt"]).ifBlank { nowIso }
                val expiresAt = parseAnyTimestampToIso(raw["expires_at"], raw["expiresAt"], raw["expires_at_millis"], raw["expiresAtMillis"]).ifBlank { defaultExpiresIso }

                val cleanJson = JSONObject()
                    .put("id", id)
                    .put("owner_id", ownerId)
                    .put("user_name", userName)
                    .put("user_avatar", userAvatar)
                    .put("country", country)
                    .put("city", city)
                    .put("content", content)
                    .put("photo_url", photoUrl)
                    .put("storage_path", storagePath)
                    .put("expires_at", expiresAt)
                    .put("views_count", viewsCount)
                    .put("created_at", createdAt)

                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "stories",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    sSaved++
                } else if (sError.isBlank()) {
                    sError = res.exceptionOrNull()?.message ?: "خطأ غير معروف"
                }
            }

            // --- 4. Conversations (أعمدة جدول conversations في Supabase فقط) ---
            val (convDocs, convReadErr) = fetchDocs("conversations")
            if (convDocs.isEmpty() && convReadErr.isNotBlank()) convError = convReadErr
            convFound = convDocs.size
            for ((docId, raw) in convDocs) {
                val id = firstNonBlankString(raw, "id", "conversation_id", "conversationId").ifBlank { docId }.trim()
                if (id.isBlank()) continue
                val participantsList = (raw["participants"] as? List<*>)
                    ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .orEmpty()
                val p1 = firstNonBlankString(raw, "participant1_id", "participant_a_id", "participantAId", "initiator_id", "initiatorId")
                    .ifBlank { participantsList.getOrNull(0).orEmpty() }
                    .ifBlank { "user_1" }
                val p2 = firstNonBlankString(raw, "participant2_id", "participant_b_id", "participantBId", "target_user_id", "targetUserId")
                    .ifBlank { participantsList.firstOrNull { it != p1 } ?: participantsList.getOrNull(1).orEmpty() }
                    .ifBlank { "user_2" }
                val lastMessage = firstNonBlankString(raw, "last_message", "lastMessage")
                val createdAt = parseAnyTimestampToIso(raw["created_at"], raw["createdAt"]).ifBlank { nowIso }
                val lastMessageTime = parseAnyTimestampToIso(raw["last_message_time"], raw["last_message_at"], raw["lastMessageAt"], raw["updated_at"], raw["updatedAt"]).ifBlank { createdAt }
                val updatedAt = parseAnyTimestampToIso(raw["updated_at"], raw["updatedAt"]).ifBlank { lastMessageTime }
                val unreadCount = when (val u = raw["unread_count"] ?: raw["unreadCount"]) {
                    is Number -> u.toInt().coerceAtLeast(0)
                    is Map<*, *> -> u.values.mapNotNull { (it as? Number)?.toInt() }.sum().coerceAtLeast(0)
                    else -> 0
                }

                val cleanJson = JSONObject()
                    .put("id", id)
                    .put("participant1_id", p1)
                    .put("participant2_id", p2)
                    .put("last_message", lastMessage)
                    .put("last_message_time", lastMessageTime)
                    .put("unread_count", unreadCount)
                    .put("created_at", createdAt)
                    .put("updated_at", updatedAt)

                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "conversations",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    convSaved++
                } else if (convError.isBlank()) {
                    convError = res.exceptionOrNull()?.message ?: "خطأ غير معروف"
                }
            }

            // --- 5. Messages (أعمدة جدول messages في Supabase فقط) ---
            val (msgDocs, msgReadErr) = fetchDocs("messages")
            if (msgDocs.isEmpty() && msgReadErr.isNotBlank()) msgError = msgReadErr
            msgFound = msgDocs.size
            for ((docId, raw) in msgDocs) {
                val id = firstNonBlankString(raw, "id").ifBlank { docId }.trim()
                if (id.isBlank()) continue
                val conversationId = firstNonBlankString(raw, "conversation_id", "conversationId", "conv_id", "convId")
                if (conversationId.isBlank()) continue
                val senderId = firstNonBlankString(raw, "sender_id", "senderId", "from_id", "fromId").ifBlank { "unknown_sender" }
                val recipientId = firstNonBlankString(raw, "recipient_id", "receiver_id", "receiverId", "to_id", "toId").ifBlank { "unknown_recipient" }
                val text = firstNonBlankString(raw, "text", "message", "content")
                val mediaUrl = firstNonBlankString(raw, "media_url", "mediaUrl", "photo_url", "photoUrl")
                val storagePath = firstNonBlankString(raw, "storage_path", "storagePath")
                val isRead = firstBoolean(raw, "is_read", "isRead") ?: (firstNonBlankString(raw, "status") == "read")
                val createdAt = parseAnyTimestampToIso(raw["created_at"], raw["createdAt"], raw["timestamp"]).ifBlank { nowIso }
                val timestamp = parseAnyTimestampToIso(raw["timestamp"], raw["created_at"], raw["createdAt"]).ifBlank { createdAt }

                val cleanJson = JSONObject()
                    .put("id", id)
                    .put("conversation_id", conversationId)
                    .put("sender_id", senderId)
                    .put("recipient_id", recipientId)
                    .put("text", text)
                    .put("media_url", mediaUrl)
                    .put("storage_path", storagePath)
                    .put("timestamp", timestamp)
                    .put("is_read", isRead)
                    .put("created_at", createdAt)

                val res = SupabaseClient.executeRest(
                    method = "POST",
                    table = "messages",
                    query = "on_conflict=id",
                    jsonBody = cleanJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                if (res.isSuccess) {
                    msgSaved++
                } else if (msgError.isBlank()) {
                    msgError = res.exceptionOrNull()?.message ?: "خطأ غير معروف"
                }
            }

            // تحديث البيانات فوراً من Supabase بعد الترحيل
            refreshAllNow(isUserInitiated = false)

            val sb = StringBuilder()
            sb.append("📊 تقرير ترحيل البيانات إلى Supabase:\n\n")
            sb.append("1️⃣ Profiles (العروض):\n")
            sb.append("   • وُجد: $pFound | حُفظ في Supabase: $pSaved\n")
            if (pError.isNotBlank()) sb.append("   ❌ أول خطأ: $pError\n")

            sb.append("\n2️⃣ Matchmakers (الخطابات):\n")
            sb.append("   • وُجد: $mmFound | حُفظ في Supabase: $mmSaved\n")
            if (mmError.isNotBlank()) sb.append("   ❌ أول خطأ: $mmError\n")

            sb.append("\n3️⃣ Stories (القصص):\n")
            sb.append("   • وُجد: $sFound | حُفظ في Supabase: $sSaved\n")
            if (sError.isNotBlank()) sb.append("   ❌ أول خطأ: $sError\n")

            sb.append("\n4️⃣ Conversations (المحادثات):\n")
            sb.append("   • وُجد: $convFound | حُفظ في Supabase: $convSaved\n")
            if (convError.isNotBlank()) sb.append("   ❌ أول خطأ: $convError\n")

            sb.append("\n5️⃣ Messages (الرسائل):\n")
            sb.append("   • وُجد: $msgFound | حُفظ في Supabase: $msgSaved\n")
            if (msgError.isNotBlank()) sb.append("   ❌ أول خطأ: $msgError\n")

            sb.toString()
        }
    }

    private fun parseAndStoreChatStatePayload(bodyStr: String): Boolean {
        return try {
            val trimmed = bodyStr.trim()
            if (trimmed.isEmpty()) return false

            val rootObj = if (trimmed.startsWith("{")) JSONObject(trimmed) else null
            val dataObj = rootObj?.optJSONObject("data") ?: rootObj

            val convArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                dataObj != null -> dataObj.optJSONArray("conversations") ?: rootObj?.optJSONArray("conversations") ?: JSONArray()
                else -> JSONArray()
            }

            // 1. قراءة المحادثات وأي رسائل مضمّنة بداخلها
            synchronized(apiConversationsMap) {
                for (i in 0 until convArray.length()) {
                    val cObj = convArray.optJSONObject(i) ?: continue
                    val parsedConv = parseConversationFromJsonObject(cObj) ?: continue
                    val existing = apiConversationsMap[parsedConv.id]
                    val mergedEmbeddedMsgs = if (existing != null) {
                        (existing.messages + parsedConv.messages).distinctBy { it.id }
                    } else {
                        parsedConv.messages
                    }
                    apiConversationsMap[parsedConv.id] = parsedConv.copy(messages = mergedEmbeddedMsgs)
                    synchronized(apiMessagesMap) {
                        for (m in mergedEmbeddedMsgs) {
                            apiMessagesMap[m.id] = m
                        }
                    }
                }
            }

            // 2. قراءة مصفوفة الرسائل المستقلة (Top-Level messages Array) من السيرفر
            val topLevelMessages = dataObj?.optJSONArray("messages")
                ?: rootObj?.optJSONArray("messages")
                ?: JSONArray()

            synchronized(apiMessagesMap) {
                for (j in 0 until topLevelMessages.length()) {
                    val mObj = topLevelMessages.optJSONObject(j) ?: continue
                    parseMessageFromJsonObject(mObj)?.let { msg ->
                        apiMessagesMap[msg.id] = msg
                    }
                }
            }

            true
        } catch (e: Exception) {
            Log.w(TAG, "parseAndStoreChatStatePayload warning: ${e.message}")
            false
        }
    }

    // تم إيقاف الاتصال بالسيرفر القديم (SSE) بالكامل — التزامن يعمل مباشرة عبر Supabase فقط

    private fun parseProfileFromJsonObject(item: JSONObject): MarriageProfile? {
        return parseProfileFromMap(jsonObjectToMap(item))
    }

    private fun parseStoryFromJsonObject(obj: JSONObject): StoryItem? {
        val data = jsonObjectToMap(obj)
        val id = firstNonBlankString(data, "id", "story_id", "storyId")
        if (id.isBlank()) return null

        val text = firstNonBlankString(data, "text", "content", "caption")
        val rawStoryStoragePath = firstNonBlankString(data, "storage_path", "storagePath")
        val rawStoryPhoto = firstNonBlankString(data, "photo_url", "photoUrl", "media_url", "mediaUrl", "image_url", "imageUrl")
        val photoUrl = when {
            rawStoryPhoto.startsWith("https://", ignoreCase = true) ||
                rawStoryPhoto.startsWith("http://", ignoreCase = true) ||
                rawStoryPhoto.startsWith("data:image/", ignoreCase = true) -> rawStoryPhoto
            rawStoryPhoto.startsWith("/9j/") -> "data:image/jpeg;base64,$rawStoryPhoto"
            rawStoryPhoto.startsWith("iVBOR") -> "data:image/png;base64,$rawStoryPhoto"
            rawStoryPhoto.startsWith("UklGR") -> "data:image/webp;base64,$rawStoryPhoto"
            rawStoryPhoto.contains("/") -> MediaManager.buildPublicUrlFromStoragePath(rawStoryPhoto)
            rawStoryStoragePath.isNotBlank() -> MediaManager.buildPublicUrlFromStoragePath(rawStoryStoragePath)
            else -> rawStoryPhoto
        }
        if (text.isBlank() && photoUrl.isBlank()) return null

        val viewersList = mutableListOf<String>()
        val rawViewers = data["viewers"]
        when (rawViewers) {
            is JSONArray -> {
                for (i in 0 until rawViewers.length()) {
                    val v = rawViewers.optString(i).trim()
                    if (v.isNotBlank()) viewersList.add(v)
                }
            }
            is List<*> -> {
                for (item in rawViewers) {
                    val v = item?.toString()?.trim().orEmpty()
                    if (v.isNotBlank()) viewersList.add(v)
                }
            }
            is String -> {
                val trimmed = rawViewers.trim()
                if (trimmed.startsWith("[")) {
                    runCatching {
                        val arr = JSONArray(trimmed)
                        for (i in 0 until arr.length()) {
                            val v = arr.optString(i).trim()
                            if (v.isNotBlank()) viewersList.add(v)
                        }
                    }
                }
            }
        }

        val createdAt = parseAnyTimestampToIso(data["created_at"], data["createdAt"])
        val expiresAtMillis = firstNumber(data, "expires_at_millis", "expiresAtMillis")?.toLong()
            ?: run {
                val expIso = firstNonBlankString(data, "expires_at", "expiresAt")
                if (expIso.isNotBlank()) com.example.model.parseIsoToMillis(expIso) else 0L
            }

        return StoryItem(
            id = id,
            authorId = firstNonBlankString(data, "owner_id", "ownerId", "author_id", "authorId", "user_id", "userId"),
            authorName = firstNonBlankString(
                data,
                "user_name", "userName", "author_name", "authorName", "owner_name", "ownerName", "name"
            ).ifBlank { "عضو موثق" },
            authorRole = firstNonBlankString(data, "author_role", "authorRole", "role").ifBlank { "member" },
            authorAvatar = firstNonBlankString(data, "user_avatar", "userAvatar", "author_avatar", "authorAvatar", "avatar_url"),
            linkedProfileId = firstNonBlankString(data, "linked_profile_id", "linkedProfileId", "profile_id"),
            text = text,
            photoUrl = photoUrl,
            mediaUrl = firstNonBlankString(data, "media_url", "mediaUrl", "photo_url", "photoUrl").ifBlank { photoUrl },
            storagePath = firstNonBlankString(data, "storage_path", "storagePath"),
            mediaType = firstNonBlankString(data, "media_type", "mediaType").ifBlank { if (photoUrl.isNotBlank()) "image" else "text" },
            mimeType = firstNonBlankString(data, "mime_type", "mimeType").ifBlank { if (photoUrl.isNotBlank()) "image/webp" else "" },
            sizeBytes = firstNumber(data, "size_bytes", "sizeBytes")?.toLong() ?: 0L,
            country = firstNonBlankString(data, "country").ifBlank { "السعودية" },
            viewsCount = (firstNumber(data, "views_count", "viewsCount")?.toInt() ?: 1).coerceAtLeast(viewersList.size.coerceAtLeast(1)),
            viewers = viewersList,
            createdAt = createdAt,
            expiresAtMillis = expiresAtMillis
        )
    }

    suspend fun saveOrUpdateProfile(profile: MarriageProfile): Result<MarriageProfile> = withContext(Dispatchers.IO) {
        try {
            val now = currentIsoTimestamp()
            val fbUid = firebaseAuth?.currentUser?.uid?.trim().orEmpty()
            val effectiveOwnerId = when {
                fbUid.isNotBlank() && !_isAdminLoggedIn.value -> fbUid
                profile.ownerId.isNotBlank() -> profile.ownerId
                else -> currentAuthenticatedUserIdOrNull().orEmpty()
            }

            // البحث عن النسخة السابقة من الطلب لمعرفة مسار الصورة القديمة في حال استبدالها أو حذفها
            val previousProfile = synchronized(localProfilesMap) { localProfilesMap[profile.id] }
                ?: synchronized(firestoreProfilesMap) { firestoreProfilesMap[profile.id] }
                ?: synchronized(apiProfilesMap) { apiProfilesMap[profile.id] }
            val previousStoragePath = previousProfile?.resolvedStoragePath().orEmpty()

            // التأكد من أن أي صورة محلية أو Base64 قديمة يتم رفعها إلى Firebase Storage أولاً دون حفظ Base64 في Firestore
            val rawPhoto = profile.getSafeAvatarUrl()
            var resolvedPhotoUrl = ""
            var resolvedStoragePath = profile.storagePath.trim()
            var resolvedMimeType = profile.photoMimeType.ifBlank { "image/webp" }
            var resolvedSizeBytes = profile.photoSizeBytes

            if (rawPhoto.isNotBlank()) {
                when {
                    MediaManager.isValidHttpsMediaUrl(rawPhoto) -> {
                        resolvedPhotoUrl = rawPhoto
                        if (resolvedStoragePath.isBlank()) {
                            resolvedStoragePath = MediaManager.extractStoragePathFromUrl(rawPhoto).orEmpty()
                        }
                    }
                    MediaManager.isLocalUriString(rawPhoto) -> {
                        val uploaded = if (_isAdminLoggedIn.value || _currentMatchmaker.value != null) {
                            MediaManager.uploadAdminMedia(
                                context = context,
                                uri = Uri.parse(rawPhoto),
                                uid = effectiveOwnerId.ifBlank { "admin" },
                                existingFileId = "profile_${profile.id}"
                            ).getOrElse { err ->
                                return@withContext Result.failure(
                                    IllegalStateException("فشل رفع الصورة إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                                )
                            }
                        } else {
                            MediaManager.uploadProfilePhoto(
                                context = context,
                                uri = Uri.parse(rawPhoto),
                                uid = effectiveOwnerId.ifBlank { "user" },
                                existingFileId = "profile_${profile.id}"
                            ).getOrElse { err ->
                                return@withContext Result.failure(
                                    IllegalStateException("فشل رفع الصورة إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                                )
                            }
                        }
                        resolvedPhotoUrl = uploaded.downloadUrl
                        resolvedStoragePath = uploaded.storagePath
                        resolvedMimeType = uploaded.mimeType
                        resolvedSizeBytes = uploaded.sizeBytes
                    }
                    MediaManager.isLegacyBase64DataUri(rawPhoto) -> {
                        val targetPath = if (_isAdminLoggedIn.value || _currentMatchmaker.value != null) {
                            MediaManager.buildAdminPath(effectiveOwnerId.ifBlank { "admin" }, "profile_${profile.id}_${System.currentTimeMillis()}")
                        } else {
                            MediaManager.buildProfilePath(effectiveOwnerId.ifBlank { "user" }, "profile_${profile.id}_${System.currentTimeMillis()}")
                        }
                        val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                            dataUri = rawPhoto,
                            targetStoragePath = targetPath
                        ).getOrElse { err ->
                            return@withContext Result.failure(
                                IllegalStateException("فشل رفع الصورة إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                            )
                        }
                        resolvedPhotoUrl = uploaded.downloadUrl
                        resolvedStoragePath = uploaded.storagePath
                        resolvedMimeType = uploaded.mimeType
                        resolvedSizeBytes = uploaded.sizeBytes
                    }
                }
            } else {
                resolvedStoragePath = ""
            }

            val isMatchmakerRequest = _currentMatchmaker.value != null || profile.isMatchmakerSupervised
            val effectivePhotoPrivacy = when {
                isMatchmakerRequest && resolvedPhotoUrl.isNotBlank() && previousProfile == null -> "public"
                profile.photoPrivacy == "hidden" || !profile.photoVisible -> "hidden"
                else -> "public"
            }
            val effectivePhotoVisible = effectivePhotoPrivacy != "hidden"

            val finalProfile = profile.copy(
                ownerId = effectiveOwnerId,
                photoUrl = resolvedPhotoUrl,
                storagePath = resolvedStoragePath,
                photoMimeType = resolvedMimeType,
                photoSizeBytes = resolvedSizeBytes,
                photoVisible = effectivePhotoVisible,
                photoPrivacy = effectivePhotoPrivacy,
                avatar = resolvedPhotoUrl,
                image = "",
                imageUrl = "",
                photo = "",
                isVerified = if (isMatchmakerRequest) true else profile.isVerified,
                status = if (isMatchmakerRequest) "approved" else if (profile.status in listOf("approved", "published")) profile.status else "approved",
                createdAt = profile.createdAt.ifBlank { now },
                approvedAt = profile.approvedAt.ifBlank { now },
                publishedAt = profile.publishedAt.ifBlank { now },
                updatedAt = now,
                region = profile.region.ifBlank { profile.city.ifBlank { "الرياض" } },
                city = profile.city.ifBlank { profile.region.ifBlank { "الرياض" } }
            )

            val effectiveStatus = if (_isAdminLoggedIn.value && profile.status in listOf("approved", "pending", "rejected", "archived")) {
                profile.status
            } else {
                "approved"
            }
            var savedToSupabase = false
            var supabaseError: Throwable? = null
            try {
                val supaJson = buildProfileSupabaseJson(finalProfile.copy(status = effectiveStatus), now)
                val supaRes = SupabaseClient.executeRest(
                    method = "POST",
                    table = "profiles",
                    query = "on_conflict=id",
                    jsonBody = supaJson.toString(),
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                )
                savedToSupabase = supaRes.isSuccess
                if (supaRes.isFailure) {
                    supabaseError = supaRes.exceptionOrNull()
                    Log.w(TAG, "Supabase save profile error: ${supabaseError?.message}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                supabaseError = e
                Log.w(TAG, "Supabase save profile exception: ${e.message}")
            }

            if (!savedToSupabase) {
                val errMsg = supabaseError?.localizedMessage ?: "ضعف اتصال الإنترنت"
                return@withContext Result.failure(
                    IllegalStateException("تعذر حفظ الطلب في Supabase: $errMsg")
                )
            }

            deletedProfileIds.remove(finalProfile.id)
            synchronized(localProfilesMap) {
                localProfilesMap[finalProfile.id] = finalProfile.copy(status = effectiveStatus)
            }
            synchronized(apiProfilesMap) {
                apiProfilesMap[finalProfile.id] = finalProfile.copy(status = effectiveStatus)
            }
            rebuildMergedProfiles()
            saveLocalProfilesToPrefs()
            saveCachedRemoteProfilesToPrefs()

            // حذف الصورة القديمة من Supabase Storage فقط بعد نجاح الحفظ إذا تغيرت أو أزيلت ولم تكن من مكتبة الكتالوج المشتركة
            if (previousStoragePath.isNotBlank() &&
                previousStoragePath != resolvedStoragePath &&
                !previousStoragePath.contains("/catalog/", ignoreCase = true) &&
                !previousStoragePath.startsWith("catalog/", ignoreCase = true)
            ) {
                MediaManager.deleteMedia(
                    context = context,
                    storagePathOrUrl = previousStoragePath,
                    referencedStoragePaths = collectReferencedStoragePaths(excludingProfileId = finalProfile.id)
                )
            }

            Result.success(finalProfile.copy(status = effectiveStatus))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProfile(profileId: String, ownerId: String = "admin"): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existingProfile = synchronized(localProfilesMap) { localProfilesMap[profileId] }
                ?: synchronized(firestoreProfilesMap) { firestoreProfilesMap[profileId] }
                ?: synchronized(apiProfilesMap) { apiProfilesMap[profileId] }
            val oldStoragePath = existingProfile?.resolvedStoragePath().orEmpty()

            val encodedId = URLEncoder.encode(profileId, "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "profiles",
                query = "id=eq.$encodedId"
            ).getOrThrow()

            deletedProfileIds.add(profileId)
            synchronized(localProfilesMap) { localProfilesMap.remove(profileId) }
            synchronized(apiProfilesMap) { apiProfilesMap.remove(profileId) }
            synchronized(firestoreProfilesMap) { firestoreProfilesMap.remove(profileId) }
            rebuildMergedProfiles()
            saveLocalProfilesToPrefs()
            saveCachedRemoteProfilesToPrefs()

            if (oldStoragePath.isNotBlank() &&
                !oldStoragePath.contains("/catalog/", ignoreCase = true) &&
                !oldStoragePath.startsWith("catalog/", ignoreCase = true)
            ) {
                MediaManager.deleteMedia(
                    context = context,
                    storagePathOrUrl = oldStoragePath,
                    referencedStoragePaths = collectReferencedStoragePaths(excludingProfileId = profileId)
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر حذف الطلب من Supabase: ${e.message ?: "خطأ غير معروف"}", e))
        }
    }

    suspend fun saveOrUpdateMatchmaker(matchmaker: MatchmakerAccount): Result<MatchmakerAccount> = withContext(Dispatchers.IO) {
        try {
            val isSelfUpdate = _currentMatchmaker.value?.cleanId == matchmaker.cleanId
            if (!_isAdminLoggedIn.value && !isSelfUpdate) {
                return@withContext Result.failure(
                    SecurityException("إنشاء واعتماد حسابات الخطابات مقتصر على الإدارة فقط ولا يوجد تسجيل ذاتي للخطابات.")
                )
            }
            val cleaned = matchmaker.copy(
                username = matchmaker.cleanId,
                updatedAt = currentIsoTimestamp()
            )
            require(cleaned.cleanId.isNotBlank()) { "يرجى إدخال اسم مستخدم صالح للخطابة" }

            val supaMmJson = JSONObject()
                .put("id", cleaned.cleanId)
                .put("user_id", cleaned.cleanId)
                .put("name", cleaned.displayName.ifBlank { cleaned.cleanId })
                .put("phone", cleaned.phone)
                .put("whatsapp", cleaned.phone)
                .put("is_verified", !cleaned.isArchived)
                .put("created_at", cleaned.createdAt.ifBlank { currentIsoTimestamp() })
                .put("updated_at", cleaned.updatedAt)
            SupabaseClient.executeRest(
                method = "POST",
                table = "matchmakers",
                query = "on_conflict=id",
                jsonBody = supaMmJson.toString(),
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()

            if (cleaned.password.isNotBlank() && _isAdminLoggedIn.value) {
                val passKey = "mm_pass_${cleaned.cleanId}"
                val passPayload = JSONObject()
                    .put("id", passKey)
                    .put("key", passKey)
                    .put("value", AdminAuthSecurity.createStoredPasswordRecord(cleaned.password))
                    .put("updated_at", cleaned.updatedAt)
                    .toString()
                SupabaseClient.executeRest(
                    method = "POST",
                    table = "admin_data",
                    query = "on_conflict=id",
                    jsonBody = passPayload,
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                ).getOrThrow()
            }

            mergeMatchmakers(listOf(cleaned.copy(password = "")))
            saveCachedMatchmakersToPrefs()
            if (_currentMatchmaker.value?.cleanId == cleaned.cleanId) {
                _currentMatchmaker.value = cleaned
                saveAuthSessionsToPrefs()
            }

            Result.success(cleaned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("تعذر حفظ بيانات الخطابة في Supabase: ${e.message ?: "خطأ غير معروف"}", e))
        }
    }

    suspend fun deleteMatchmaker(matchmakerId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(_isAdminLoggedIn.value) { "حذف حسابات الخطابات مقتصر على الإدارة فقط" }
            val cleanId = matchmakerId.trim().lowercase(Locale.ROOT).removePrefix("@")
            require(cleanId.isNotBlank()) { "معرّف الخطابة غير صالح" }

            val encodedId = URLEncoder.encode(cleanId, "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "matchmakers",
                query = "id=eq.$encodedId"
            ).getOrThrow()

            val passKeyEncoded = URLEncoder.encode("mm_pass_$cleanId", "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "admin_data",
                query = "key=eq.$passKeyEncoded"
            )

            synchronized(firestoreMatchmakersMap) {
                firestoreMatchmakersMap.remove(cleanId)
            }
            _matchmakers.value = _matchmakers.value.filterNot { it.cleanId == cleanId }
            saveCachedMatchmakersToPrefs()
            Unit
        }
    }

    suspend fun loginMatchmaker(usernameInput: String, passwordInput: String): Result<MatchmakerAccount> = withContext(Dispatchers.IO) {
        val cleanUser = usernameInput.trim().lowercase(Locale.ROOT).removePrefix("@")
        val cleanPass = passwordInput.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى إدخال اسم المستخدم وكلمة المرور السرية المستلمة من الإدارة"))
        }

        // المصادقة المباشرة عبر Supabase (جدول matchmakers + كلمة المرور المشفرة في admin_data)
        try {
            val encodedUser = URLEncoder.encode(cleanUser, "UTF-8")
            val mmBody = SupabaseClient.executeRest(
                method = "GET",
                table = "matchmakers",
                query = "id=eq.$encodedUser&select=*&limit=1"
            ).getOrNull()?.trim()
            val mmArr = if (!mmBody.isNullOrBlank()) JSONArray(mmBody) else JSONArray()
            if (mmArr.length() > 0) {
                val mmObj = mmArr.optJSONObject(0)
                if (mmObj != null) {
                    val isVerified = mmObj.optBoolean("is_verified", true)
                    if (!isVerified) {
                        return@withContext Result.failure(IllegalArgumentException("تم إيقاف أو أرشفة حساب الخطابة من قبل الإدارة"))
                    }
                    val passKeyEncoded = URLEncoder.encode("mm_pass_$cleanUser", "UTF-8")
                    val passBody = SupabaseClient.executeRest(
                        method = "GET",
                        table = "admin_data",
                        query = "key=eq.$passKeyEncoded&select=value&limit=1"
                    ).getOrNull()?.trim()
                    val passArr = if (!passBody.isNullOrBlank()) JSONArray(passBody) else JSONArray()
                    val storedRecord = if (passArr.length() > 0) passArr.optJSONObject(0)?.optString("value").orEmpty() else ""
                    val passwordOk = storedRecord.isNotBlank() && (
                        if (storedRecord.contains(":")) AdminAuthSecurity.verifyStoredRecord(cleanPass, storedRecord)
                        else storedRecord == cleanPass
                    )
                    if (passwordOk) {
                        val parsed = parseMatchmakerFromJsonObject(mmObj)?.copy(password = cleanPass)
                            ?: MatchmakerAccount(username = cleanUser, password = cleanPass)
                        _currentMember.value = null
                        _isAdminLoggedIn.value = false
                        _currentMatchmaker.value = parsed
                        mergeMatchmakers(listOf(parsed.copy(password = "")))
                        saveAuthSessionsToPrefs()
                        mergeConversationsAndMessages(persistToPrefs = true)
                        fetchChatStateFromServer()
                        return@withContext Result.success(parsed)
                    } else {
                        return@withContext Result.failure(IllegalArgumentException("كلمة المرور غير صحيحة لحساب الخطابة"))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}

        Result.failure(IllegalArgumentException("اسم المستخدم أو كلمة المرور غير صحيحة. يتم إصدار حسابات الخطابات عبر الإدارة فقط."))
    }

    /**
     * حفظ وتحديث بيانات العضو المسجّل في جدول `users` في Supabase فوراً.
     */
    private suspend fun upsertMemberToSupabaseUsers(
        member: MemberAccount,
        authType: String = "email_password"
    ) {
        val nowIso = currentIsoTimestamp()
        val payload = JSONObject().apply {
            put("id", member.id)
            put("name", member.name)
            put("display_name", member.name)
            put("username", member.name)
            put("email", member.email.lowercase(Locale.ROOT))
            put("phone", member.phone)
            put("gender", member.gender)
            put("country", member.country)
            put("region", member.region)
            put("avatar", member.avatarUrl)
            put("avatar_url", member.avatarUrl)
            put("role", "member")
            put("auth_type", authType)
            put("is_guest", false)
            put("email_verified", true)
            put("created_at", member.createdAt.ifBlank { nowIso })
            put("updated_at", nowIso)
        }
        SupabaseClient.executeRest(
            method = "POST",
            table = "users",
            query = "on_conflict=id",
            jsonBody = payload.toString(),
            headers = mapOf(
                "apikey" to SupabaseClient.supabaseAnonKey,
                "Authorization" to "Bearer ${SupabaseClient.supabaseAnonKey}",
                "Content-Type" to "application/json",
                "Prefer" to "resolution=merge-duplicates,return=representation"
            )
        ).onFailure { err ->
            Log.w(TAG, "upsertMemberToSupabaseUsers warning: ${err.message}")
        }
    }

    suspend fun registerMember(
        name: String,
        email: String,
        password: String,
        phone: String,
        gender: String,
        country: String,
        region: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val cleanPass = password.trim()
        val cleanName = name.trim()

        if (cleanName.isBlank() || cleanEmail.isBlank() || cleanPass.length < 6) {
            return@withContext Result.failure(
                IllegalArgumentException("يرجى إدخال الاسم والبريد الإلكتروني وكلمة مرور لا تقل عن 6 أحرف")
            )
        }

        val nowIso = currentIsoTimestamp()
        val auth = firebaseAuth

        try {
            val resolvedUid: String = if (auth != null) {
                val authResult = auth.createUserWithEmailAndPassword(cleanEmail, cleanPass).await()
                val user = authResult.user
                    ?: return@withContext Result.failure(IllegalStateException("تعذر إنشاء الحساب، يرجى المحاولة مرة أخرى"))

                runCatching {
                    val profileUpdates = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                    user.updateProfile(profileUpdates).await()
                }
                user.uid
            } else {
                "mem_${java.util.UUID.randomUUID().toString().replace("-", "").take(20)}"
            }

            // اعتماد الحساب فوراً بدون إرسال أو طلب رابط تفعيل للبريد الإلكتروني
            val activeMember = MemberAccount(
                id = resolvedUid,
                serverId = resolvedUid,
                name = cleanName,
                email = cleanEmail,
                phone = phone.trim(),
                gender = gender,
                country = country,
                region = region,
                emailVerified = true,
                createdAt = nowIso,
                updatedAt = nowIso
            )

            upsertMemberToSupabaseUsers(activeMember, authType = "email_password")

            pendingRegistrationDraft = null
            _pendingVerificationEmail.value = null
            _currentMatchmaker.value = null
            _isAdminLoggedIn.value = false
            _currentMember.value = activeMember
            saveAuthSessionsToPrefs()
            mergeConversationsAndMessages(persistToPrefs = true)
            fetchChatStateFromServer()
            triggerStoreReviewPromptIfFirstTime()
            Result.success(cleanName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val arabicError = translateFirebaseAuthError(e)
            Result.failure(IllegalArgumentException(arabicError))
        }
    }

    suspend fun loginMember(emailInput: String, passwordInput: String): Result<MemberAccount> = withContext(Dispatchers.IO) {
        val cleanEmail = emailInput.trim().lowercase(Locale.ROOT)
        val cleanPass = passwordInput.trim()
        if (cleanEmail.isBlank() || cleanPass.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى إدخال البريد الإلكتروني وكلمة المرور"))
        }

        val auth = firebaseAuth
            ?: return@withContext Result.failure(IllegalStateException("تعذر الاتصال بخدمة الحسابات حالياً"))

        try {
            val authResult = auth.signInWithEmailAndPassword(cleanEmail, cleanPass).await()
            val user = authResult.user
                ?: return@withContext Result.failure(IllegalArgumentException("تعذر العثور على الحساب"))

            runCatching { user.reload().await() }
            runCatching { user.getIdToken(true).await() }

            val activeMember = buildAndSaveVerifiedMember(
                uid = user.uid,
                email = cleanEmail,
                fallbackName = user.displayName.orEmpty(),
                webServerId = user.uid
            )
            upsertMemberToSupabaseUsers(activeMember, authType = "email_password")

            _pendingVerificationEmail.value = null
            _currentMatchmaker.value = null
            _isAdminLoggedIn.value = false
            _currentMember.value = activeMember
            saveAuthSessionsToPrefs()
            mergeConversationsAndMessages(persistToPrefs = true)
            fetchChatStateFromServer()
            triggerStoreReviewPromptIfFirstTime()
            Result.success(activeMember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(translateFirebaseAuthError(e)))
        }
    }

    suspend fun resendEmailVerificationLink(): Result<Unit> = Result.success(Unit)

    suspend fun checkEmailVerifiedNow(): Result<MemberAccount> = withContext(Dispatchers.IO) {
        val current = _currentMember.value
        if (current != null) {
            _pendingVerificationEmail.value = null
            return@withContext Result.success(current.copy(emailVerified = true))
        }
        val user = firebaseAuth?.currentUser
            ?: return@withContext Result.failure(IllegalStateException("لا توجد جلسة نشطة"))
        val email = (user.email ?: "").lowercase(Locale.ROOT)
        val activeMember = buildAndSaveVerifiedMember(user.uid, email, user.displayName ?: "")
        _pendingVerificationEmail.value = null
        _currentMatchmaker.value = null
        _isAdminLoggedIn.value = false
        _currentMember.value = activeMember
        saveAuthSessionsToPrefs()
        Result.success(activeMember)
    }

    fun dismissEmailVerificationModal() {
        _pendingVerificationEmail.value = null
    }

    /**
     * بناء Intent تسجيل الدخول الرسمي المعتمد عبر GoogleSignInOptions.DEFAULT_SIGN_IN
     * مع تمرير requestIdToken("626163557448-otg9vklnv5dhr38m9hqevjc7b3cs4ar7.apps.googleusercontent.com") و requestEmail()
     * ملاحظة: لا نستدعي client.signOut() بشكل غير متزامن في نفس اللحظة مع client.signInIntent لأنه يسبب تعارضاً في خدمات Google Play وإلغاء الجلسة فوراً برمز 12501.
     */
    @Suppress("DEPRECATION")
    fun buildGoogleSignInIntent(activityContext: Context): Intent {
        ensureDefaultFirebaseApp(activityContext)
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken("626163557448-otg9vklnv5dhr38m9hqevjc7b3cs4ar7.apps.googleusercontent.com")
            .requestEmail()
            .build()
        val client = GoogleSignIn.getClient(activityContext, gso)
        return client.signInIntent
    }

    /**
     * معالجة نتيجة GoogleSignIn واستخراج account.idToken وتسجيل الدخول في Firebase عبر:
     * firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
     * ثم حفظ بيانات العضو في مجموعة users في قاعدة بيانات Firestore المسمّاة.
     */
    @Suppress("DEPRECATION")
    suspend fun handleGoogleSignInResult(data: Intent?): Result<MemberAccount> = withContext(Dispatchers.IO) {
        val app = ensureDefaultFirebaseApp(context)
        val auth = (if (app != null) FirebaseAuth.getInstance(app) else firebaseAuth)
            ?: return@withContext Result.failure(IllegalStateException("تعذر تهيئة خدمة FirebaseAuth"))

        if (data == null) {
            return@withContext Result.failure(IllegalArgumentException("تم إغلاق نافذة اختيار حساب قوقل"))
        }

        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
                ?: return@withContext Result.failure(IllegalStateException("تعذر استلام حساب GoogleSignInAccount"))

            val idToken = account.idToken
            if (idToken.isNullOrBlank()) {
                return@withContext Result.failure(IllegalStateException("تعذر الحصول على رمز المصادقة (idToken فارغ)"))
            }

            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(credential).await()
            val user = authResult.user
                ?: return@withContext Result.failure(IllegalStateException("تعذر استلام بيانات المستخدم من Firebase"))

            val cleanEmail = (user.email ?: account.email ?: "").trim().lowercase(Locale.ROOT)
            val displayName = (user.displayName ?: account.displayName ?: cleanEmail.substringBefore("@"))
                .trim()
                .ifBlank { "عضو موثق" }
            val photoUrl = (user.photoUrl?.toString() ?: account.photoUrl?.toString() ?: "").trim()

            val verifiedMember = buildAndSaveVerifiedMember(
                uid = user.uid,
                email = cleanEmail,
                fallbackName = displayName,
                webServerId = user.uid,
                fallbackAvatarUrl = photoUrl
            )
            upsertMemberToSupabaseUsers(verifiedMember, authType = "google")

            _pendingVerificationEmail.value = null
            _currentMatchmaker.value = null
            _isAdminLoggedIn.value = false
            _currentMember.value = verifiedMember
            saveAuthSessionsToPrefs()
            mergeConversationsAndMessages(persistToPrefs = true)
            fetchChatStateFromServer()
            triggerStoreReviewPromptIfFirstTime()
            Result.success(verifiedMember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            Log.w(TAG, "GoogleSignIn ApiException statusCode=${e.statusCode}: ${e.message}")
            val msg = when (e.statusCode) {
                12501 -> "تم إلغاء تسجيل الدخول بحساب قوقل أو لم يتم تفعيل خيار Google في Firebase Auth (رمز: ${e.statusCode})"
                10 -> {
                    val runtimeSha1 = getRuntimeAppSha1Fingerprint()
                    "خطأ مطابقة بصمة SHA-1 في Firebase (رمز: ${e.statusCode})\nبصمة SHA-1 الحالية للتطبيق:\n$runtimeSha1"
                }
                12500 -> "يرجى التأكد من إضافة البريد الإلكتروني للدعم (Support Email) وتفعيل Google في Firebase Authentication (رمز: ${e.statusCode})"
                7 -> "يرجى التحقق من اتصال الإنترنت (رمز: ${e.statusCode})"
                else -> "فشل تسجيل الدخول بحساب قوقل (رمز الخطأ: ${e.statusCode}) - ${e.message ?: ""}"
            }
            Result.failure(IllegalArgumentException(msg))
        } catch (e: Exception) {
            Log.w(TAG, "GoogleSignIn error: ${e.message}")
            Result.failure(IllegalArgumentException("خطأ في تسجيل الدخول بحساب قوقل: ${e.localizedMessage ?: e.javaClass.simpleName}"))
        }
    }

    @Suppress("DEPRECATION")
    private fun getRuntimeAppSha1Fingerprint(): String {
        return try {
            val pm = context.packageManager
            val pkgName = context.packageName
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = pkgInfo.signingInfo
                val sigs = if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                    else signingInfo.signingCertificateHistory
                } else null
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val pkgInfo = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            }

            if (certBytes == null) {
                "تعذر قراءة التوقيع"
            } else {
                val md = MessageDigest.getInstance("SHA-1")
                val digest = md.digest(certBytes)
                digest.joinToString(":") { byte -> "%02X".format(Locale.US, byte) }
            }
        } catch (ex: Exception) {
            "تعذر استخراج SHA-1: ${ex.message}"
        }
    }

    private suspend fun buildAndSaveVerifiedMember(
        uid: String,
        email: String,
        fallbackName: String,
        webServerId: String = "",
        fallbackAvatarUrl: String = ""
    ): MemberAccount {
        val draft = pendingRegistrationDraft?.takeIf { it.email.equals(email, ignoreCase = true) }
            ?: loadPendingDraftFromPrefs(email)

        val base = draft ?: MemberAccount(
            id = uid,
            serverId = webServerId.ifBlank { uid },
            name = fallbackName.ifBlank { email.substringBefore("@") },
            email = email,
            avatarUrl = fallbackAvatarUrl
        )

        return base.copy(
            id = uid,
            serverId = webServerId.ifBlank { base.serverId.ifBlank { uid } },
            email = email,
            avatarUrl = base.avatarUrl.ifBlank { fallbackAvatarUrl },
            emailVerified = true,
            updatedAt = currentIsoTimestamp()
        )
    }

    private fun translateFirebaseAuthError(e: Exception): String {
        val msg = e.message?.lowercase(Locale.ROOT) ?: ""
        return when {
            msg.contains("email address is already in use") || msg.contains("email-already-in-use") ->
                "هذا البريد الإلكتروني مسجل بالفعل، يرجى تسجيل الدخول مباشرة"
            msg.contains("badly formatted") || msg.contains("invalid-email") ->
                "صيغة البريد الإلكتروني غير صحيحة"
            msg.contains("wrong-password") || msg.contains("invalid-credential") || msg.contains("invalid login credentials") ->
                "البريد الإلكتروني أو كلمة المرور غير صحيحة"
            msg.contains("user-not-found") || msg.contains("no user record") ->
                "لا يوجد حساب مسجل بهذا البريد الإلكتروني، يرجى إنشاء حساب جديد أولاً"
            msg.contains("weak-password") ->
                "كلمة المرور ضعيفة، يرجى اختيار كلمة مرور من 6 أحرف على الأقل"
            msg.contains("network") ->
                "يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى"
            else -> e.localizedMessage ?: "تعذر إتمام العملية، يرجى التأكد من البيانات"
        }
    }

    suspend fun updateMemberProfile(updated: MemberAccount): Result<MemberAccount> = withContext(Dispatchers.IO) {
        val previousMember = _currentMember.value
        val previousStoragePath = previousMember?.resolvedAvatarStoragePath().orEmpty()

        val rawAvatar = updated.avatarUrl.trim()
        var resolvedAvatarUrl = ""
        var resolvedStoragePath = updated.avatarStoragePath.trim()

        if (rawAvatar.isNotBlank()) {
            when {
                MediaManager.isValidHttpsMediaUrl(rawAvatar) -> {
                    resolvedAvatarUrl = rawAvatar
                    if (resolvedStoragePath.isBlank()) {
                        resolvedStoragePath = MediaManager.extractStoragePathFromUrl(rawAvatar).orEmpty()
                    }
                }
                MediaManager.isLocalUriString(rawAvatar) -> {
                    val uploaded = MediaManager.uploadProfilePhoto(
                        context = context,
                        uri = Uri.parse(rawAvatar),
                        uid = updated.id.ifBlank { "member" },
                        existingFileId = "avatar_${updated.id}"
                    ).getOrElse { err ->
                        return@withContext Result.failure(
                            IllegalStateException("فشل رفع الصورة الشخصية إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                        )
                    }
                    resolvedAvatarUrl = uploaded.downloadUrl
                    resolvedStoragePath = uploaded.storagePath
                }
                MediaManager.isLegacyBase64DataUri(rawAvatar) -> {
                    val targetPath = MediaManager.buildProfilePath(
                        uid = updated.id.ifBlank { "member" },
                        fileId = "avatar_${updated.id}_${System.currentTimeMillis()}"
                    )
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        dataUri = rawAvatar,
                        targetStoragePath = targetPath
                    ).getOrElse { err ->
                        return@withContext Result.failure(
                            IllegalStateException("فشل رفع الصورة الشخصية إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                        )
                    }
                    resolvedAvatarUrl = uploaded.downloadUrl
                    resolvedStoragePath = uploaded.storagePath
                }
            }
        } else {
            resolvedStoragePath = ""
        }

        val verified = updated.copy(
            avatarUrl = resolvedAvatarUrl,
            avatarStoragePath = resolvedStoragePath,
            emailVerified = true,
            updatedAt = currentIsoTimestamp()
        )
        _currentMember.value = verified
        saveAuthSessionsToPrefs()
        upsertMemberToSupabaseUsers(verified, authType = "email_password")

        if (previousStoragePath.isNotBlank() && previousStoragePath != resolvedStoragePath) {
            MediaManager.deleteMedia(
                context = context,
                storagePathOrUrl = previousStoragePath,
                referencedStoragePaths = collectReferencedStoragePaths(excludingMemberId = verified.id)
            )
        }

        Result.success(verified)
    }

    fun deleteCurrentMemberAccount() {
        val current = _currentMember.value ?: return
        repoScope.launch {
            try {
                firebaseAuth?.currentUser?.delete()?.await()
            } catch (_: Exception) {}
            logoutAll()
        }
        logoutAll()
    }

    /**
     * تسجيل دخول الإدارة العامة بجميع الصلاحيات عبر:
     * 1) مصادقة Firebase Auth الرسمية (أو البريد الإداري الرئيسي المعتمد alyhr333@gmail.com)
     * 2) التحقق الآمن عبر PBKDF2-HMAC-SHA256 مع مزامنة فورية لبيانات الإدارة في Supabase.
     */
    suspend fun loginAdmin(email: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase(Locale.ROOT)
        val cleanPass = password.trim()
        if (cleanEmail.isBlank() || cleanPass.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى إدخال بريد الإدارة وكلمة المرور"))
        }

        suspend fun activateFullAdminSession(uid: String, resolvedEmail: String) {
            _currentMember.value = null
            _currentMatchmaker.value = null
            _adminSessionUid.value = uid.ifBlank { "admin" }
            _adminSessionEmail.value = resolvedEmail.lowercase(Locale.ROOT)
            _isAdminLoggedIn.value = true
            saveAuthSessionsToPrefs()
            mergeConversationsAndMessages(persistToPrefs = true)
            coroutineScope {
                val p = async { fetchProfilesFromServer() }
                val m = async { fetchMatchmakersFromServer() }
                val s = async { fetchStoriesFromServer() }
                val c = async { fetchChatStateFromServer() }
                val r = async { fetchReportsFromSupabase() }
                val cfg = async { fetchPlatformSettingsFromSupabase() }
                p.await(); m.await(); s.await(); c.await(); r.await(); cfg.await()
            }
        }

        // 1. المصادقة عبر Firebase Authentication والتحقق من صلاحية الدور
        val auth = firebaseAuth
        if (auth != null) {
            try {
                val authResult = auth.signInWithEmailAndPassword(cleanEmail, cleanPass).await()
                val fbUser = authResult.user
                if (fbUser != null) {
                    val hasAdminRole = checkIfFirebaseUserHasAdminRole(fbUser)
                    if (hasAdminRole) {
                        activateFullAdminSession(
                            uid = fbUser.uid,
                            resolvedEmail = fbUser.email?.lowercase(Locale.ROOT) ?: cleanEmail
                        )
                        return@withContext Result.success(Unit)
                    } else {
                        auth.signOut()
                        return@withContext Result.failure(IllegalAccessException("هذا الحساب لا يملك صلاحيات الإدارة في النظام"))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // في حال لم يكن حساب البريد الإداري مسجلاً مسبقاً في Firebase Auth، نكمل التحقق المشفر
            }
        }

        // 2. التحقق الآمن للبريد الإداري المعتمد (PBKDF2-HMAC-SHA256 مع دعم التحديث الحي عبر Supabase admin_data)
        if (AdminAuthSecurity.isPrimaryAdminEmail(cleanEmail)) {
            val storedHash = fetchStoredAdminPasswordHashFromSupabase()
            val passwordValid = if (!storedHash.isNullOrBlank()) {
                AdminAuthSecurity.verifyStoredRecord(cleanPass, storedHash)
            } else {
                AdminAuthSecurity.verifyBootstrapAdminPassword(cleanPass)
            }
            if (passwordValid) {
                var resolvedUid = auth?.currentUser?.uid.orEmpty()
                if (auth != null && resolvedUid.isBlank()) {
                    runCatching {
                        val created = auth.createUserWithEmailAndPassword(cleanEmail, cleanPass).await()
                        resolvedUid = created.user?.uid.orEmpty()
                    }
                }
                activateFullAdminSession(
                    uid = resolvedUid.ifBlank { "admin_master" },
                    resolvedEmail = AdminAuthSecurity.PRIMARY_ADMIN_EMAIL
                )
                return@withContext Result.success(Unit)
            } else {
                return@withContext Result.failure(IllegalArgumentException("كلمة مرور الإدارة غير صحيحة"))
            }
        }

        Result.failure(IllegalArgumentException("بيانات دخول الإدارة غير صحيحة أو الحساب غير مصرح له"))
    }

    private suspend fun fetchStoredAdminPasswordHashFromSupabase(): String? {
        return runCatching {
            val res = SupabaseClient.executeRest(
                method = "GET",
                table = "admin_data",
                query = "key=eq.admin_password_hash&select=value&limit=1"
            ).getOrNull()?.trim() ?: return null
            val arr = JSONArray(res)
            if (arr.length() > 0) arr.optJSONObject(0)?.optString("value")?.takeIf { it.contains(":") } else null
        }.getOrNull()
    }

    suspend fun updateAdminPassword(currentPassword: String, newPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(_isAdminLoggedIn.value) { "هذه العملية مخصصة للإدارة فقط" }
            val cleanCurrent = currentPassword.trim()
            val cleanNew = newPassword.trim()
            require(cleanNew.length >= 6) { "يجب أن لا تقل كلمة المرور الجديدة عن 6 أحرف" }

            val storedHash = fetchStoredAdminPasswordHashFromSupabase()
            val currentValid = if (!storedHash.isNullOrBlank()) {
                AdminAuthSecurity.verifyStoredRecord(cleanCurrent, storedHash)
            } else {
                AdminAuthSecurity.verifyBootstrapAdminPassword(cleanCurrent)
            }
            require(currentValid) { "كلمة المرور الحالية غير صحيحة" }

            val newRecord = AdminAuthSecurity.createStoredPasswordRecord(cleanNew)
            val payload = JSONObject()
                .put("id", "admin_password_hash")
                .put("key", "admin_password_hash")
                .put("value", newRecord)
                .put("updated_at", currentIsoTimestamp())
                .toString()

            SupabaseClient.executeRest(
                method = "POST",
                table = "admin_data",
                query = "on_conflict=id",
                jsonBody = payload,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()

            runCatching {
                firebaseAuth?.currentUser?.updatePassword(cleanNew)?.await()
            }
            Unit
        }
    }

    suspend fun fetchReportsFromSupabase(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val res = SupabaseClient.executeRest(
                method = "GET",
                table = "reports",
                query = "select=*&order=created_at.desc"
            ).getOrThrow().trim()
            val arr = if (res.isNotBlank()) JSONArray(res) else JSONArray()
            val parsed = mutableListOf<AdminReportItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parsed.add(
                    AdminReportItem(
                        id = obj.optString("id"),
                        reporterId = obj.optString("reporter_id", obj.optString("reporterId")),
                        reportedId = obj.optString("reported_id", obj.optString("targetId")),
                        reason = obj.optString("reason"),
                        details = obj.optString("details"),
                        status = obj.optString("status", "pending").ifBlank { "pending" },
                        createdAt = obj.optString("created_at", obj.optString("createdAt"))
                    )
                )
            }
            _reports.value = parsed
            true
        }.getOrElse {
            Log.w(TAG, "Failed fetching reports from Supabase: ${it.message}")
            false
        }
    }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(reportId, "UTF-8")
            SupabaseClient.executeRest(
                method = "PATCH",
                table = "reports",
                query = "id=eq.$encodedId",
                jsonBody = JSONObject().put("status", status).toString()
            ).getOrThrow()
            _reports.value = _reports.value.map { if (it.id == reportId) it.copy(status = status) else it }
            Unit
        }
    }

    suspend fun deleteReport(reportId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(reportId, "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "reports",
                query = "id=eq.$encodedId"
            ).getOrThrow()
            _reports.value = _reports.value.filterNot { it.id == reportId }
            Unit
        }
    }

    suspend fun fetchPlatformSettingsFromSupabase(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val res = SupabaseClient.executeRest(
                method = "GET",
                table = "admin_data",
                query = "key=eq.platform_settings&select=value&limit=1"
            ).getOrThrow().trim()
            val arr = if (res.isNotBlank()) JSONArray(res) else JSONArray()
            if (arr.length() > 0) {
                val raw = arr.optJSONObject(0)?.optString("value").orEmpty()
                if (raw.isNotBlank()) {
                    _platformSettings.value = AdminPlatformSettings.fromJsonString(raw)
                }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun savePlatformSettingsToSupabase(settings: AdminPlatformSettings): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(_isAdminLoggedIn.value) { "هذه العملية مخصصة للإدارة فقط" }
            val payload = JSONObject()
                .put("id", "platform_settings")
                .put("key", "platform_settings")
                .put("value", settings.toJsonString())
                .put("updated_at", currentIsoTimestamp())
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = "admin_data",
                query = "on_conflict=id",
                jsonBody = payload,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()
            _platformSettings.value = settings
            Unit
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "conversations",
                query = "id=eq.$encodedId"
            ).getOrThrow()

            synchronized(localConversationsMap) { localConversationsMap.remove(conversationId) }
            synchronized(apiConversationsMap) { apiConversationsMap.remove(conversationId) }
            synchronized(firestoreConversationsMap) { firestoreConversationsMap.remove(conversationId) }
            synchronized(localMessagesMap) {
                localMessagesMap.entries.removeIf { it.value.conversationId == conversationId }
            }
            synchronized(apiMessagesMap) {
                apiMessagesMap.entries.removeIf { it.value.conversationId == conversationId }
            }
            synchronized(firestoreMessagesMap) {
                firestoreMessagesMap.entries.removeIf { it.value.conversationId == conversationId }
            }
            mergeConversationsAndMessages(persistToPrefs = true)
            Unit
        }
    }

    fun logoutAll() {
        try {
            firebaseAuth?.signOut()
        } catch (_: Exception) {}
        _currentMember.value = null
        _currentMatchmaker.value = null
        _isAdminLoggedIn.value = false
        _adminSessionUid.value = ""
        _adminSessionEmail.value = ""
        _pendingVerificationEmail.value = null

        conversationsListener?.remove()
        conversationsListener = null
        sentMessagesListener?.remove()
        sentMessagesListener = null
        receivedMessagesListener?.remove()
        receivedMessagesListener = null

        synchronized(localConversationsMap) { localConversationsMap.clear() }
        synchronized(apiConversationsMap) { apiConversationsMap.clear() }
        synchronized(firestoreConversationsMap) { firestoreConversationsMap.clear() }
        synchronized(localMessagesMap) { localMessagesMap.clear() }
        synchronized(apiMessagesMap) { apiMessagesMap.clear() }
        synchronized(firestoreMessagesMap) { firestoreMessagesMap.clear() }

        prefs.edit()
            .remove(PREF_CHAT_CONVS)
            .remove(PREF_CHAT_MSGS)
            .apply()

        saveAuthSessionsToPrefs()
        _conversations.value = emptyList()
    }

    suspend fun fetchUserInteractionsFromSupabase() = withContext(Dispatchers.IO) {
        val uid = currentAuthenticatedUserIdOrNull() ?: return@withContext
        val encUid = URLEncoder.encode(uid, "UTF-8")
        runCatching {
            val favBody = SupabaseClient.executeRest(
                method = "GET",
                table = "favorites",
                query = "user_id=eq.$encUid&select=profile_id"
            ).getOrNull()?.trim()
            if (!favBody.isNullOrBlank()) {
                val arr = JSONArray(favBody)
                val favSet = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val pid = arr.optJSONObject(i)?.optString("profile_id")?.trim().orEmpty()
                    if (pid.isNotBlank()) favSet.add(pid)
                }
                _favoriteIds.value = favSet
                prefs.edit().putStringSet("favorite_profile_ids", favSet).apply()
            }
        }
        runCatching {
            val followBody = SupabaseClient.executeRest(
                method = "GET",
                table = "followed_matchmakers",
                query = "user_id=eq.$encUid&select=matchmaker_id"
            ).getOrNull()?.trim()
            if (!followBody.isNullOrBlank()) {
                val arr = JSONArray(followBody)
                val followSet = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val mid = arr.optJSONObject(i)?.optString("matchmaker_id")?.trim()?.lowercase(Locale.ROOT).orEmpty()
                    if (mid.isNotBlank()) followSet.add(mid)
                }
                _followedMatchmakers.value = followSet
                prefs.edit().putStringSet("followed_matchmakers", followSet).apply()
            }
        }
    }

    suspend fun toggleFavorite(profileId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val previous = _favoriteIds.value
            val added = profileId !in previous
            val uid = currentAuthenticatedUserIdOrNull()
            if (!uid.isNullOrBlank()) {
                if (added) {
                    val payload = JSONObject()
                        .put("user_id", uid)
                        .put("profile_id", profileId)
                        .put("created_at", currentIsoTimestamp())
                        .toString()
                    SupabaseClient.executeRest(
                        method = "POST",
                        table = "favorites",
                        query = "on_conflict=user_id,profile_id",
                        jsonBody = payload,
                        headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                    ).getOrThrow()
                } else {
                    val encUid = URLEncoder.encode(uid, "UTF-8")
                    val encPid = URLEncoder.encode(profileId, "UTF-8")
                    SupabaseClient.executeRest(
                        method = "DELETE",
                        table = "favorites",
                        query = "user_id=eq.$encUid&profile_id=eq.$encPid"
                    ).getOrThrow()
                }
            }
            val next = previous.toMutableSet().apply {
                if (added) add(profileId) else remove(profileId)
            }
            _favoriteIds.value = next
            prefs.edit().putStringSet("favorite_profile_ids", next).apply()
            added
        }
    }

    suspend fun toggleFollowMatchmaker(username: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = username.trim().lowercase(Locale.ROOT).removePrefix("@")
            require(clean.isNotBlank()) { "معرّف الخطابة غير صالح" }
            val previous = _followedMatchmakers.value
            val added = clean !in previous
            val uid = currentAuthenticatedUserIdOrNull()
            if (!uid.isNullOrBlank()) {
                if (added) {
                    val payload = JSONObject()
                        .put("user_id", uid)
                        .put("matchmaker_id", clean)
                        .put("created_at", currentIsoTimestamp())
                        .toString()
                    SupabaseClient.executeRest(
                        method = "POST",
                        table = "followed_matchmakers",
                        query = "on_conflict=user_id,matchmaker_id",
                        jsonBody = payload,
                        headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                    ).getOrThrow()
                } else {
                    val encUid = URLEncoder.encode(uid, "UTF-8")
                    val encMm = URLEncoder.encode(clean, "UTF-8")
                    SupabaseClient.executeRest(
                        method = "DELETE",
                        table = "followed_matchmakers",
                        query = "user_id=eq.$encUid&matchmaker_id=eq.$encMm"
                    ).getOrThrow()
                }
            }
            val next = previous.toMutableSet().apply {
                if (added) add(clean) else remove(clean)
            }
            _followedMatchmakers.value = next
            prefs.edit().putStringSet("followed_matchmakers", next).apply()
            added
        }
    }

    fun toggleDarkMode() {
        val next = !_isDarkMode.value
        _isDarkMode.value = next
        prefs.edit().putBoolean("is_dark_mode", next).apply()
    }

    private fun parseStoryFromDocument(doc: DocumentSnapshot): StoryItem? {
        val d = doc.data ?: return null
        val id = ((d["id"] as? String)?.trim()?.ifBlank { doc.id } ?: doc.id)
        if (id.isBlank()) return null
        val text = (d["text"] as? String)?.trim().orEmpty()
        val photoUrl = ((d["photoUrl"] as? String)?.trim()?.ifBlank { null }
            ?: (d["mediaUrl"] as? String)?.trim()).orEmpty()
        if (text.isBlank() && photoUrl.isBlank()) return null

        val resolvedAuthorId = ((d["authorId"] as? String)?.trim()?.ifBlank { null }
            ?: (d["ownerId"] as? String)?.trim()).orEmpty()
        val resolvedAuthorName = ((d["authorName"] as? String)?.trim()?.ifBlank { null }
            ?: (d["ownerName"] as? String)?.trim()?.ifBlank { null }
            ?: "عضو موثق")
        val resolvedExpiresAtMillis = (d["expiresAtMillis"] as? Number)?.toLong()
            ?: (d["expiresAt"] as? com.google.firebase.Timestamp)?.toDate()?.time
            ?: 0L

        @Suppress("UNCHECKED_CAST")
        val viewersList = (d["viewers"] as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: emptyList()
        val rawViews = ((d["viewsCount"] as? Number)?.toInt() ?: 1).coerceAtLeast(1)

        return StoryItem(
            id = id,
            authorId = resolvedAuthorId,
            authorName = resolvedAuthorName,
            authorRole = (d["authorRole"] as? String)?.trim()?.ifBlank { "member" } ?: "member",
            authorAvatar = (d["authorAvatar"] as? String)?.trim().orEmpty(),
            linkedProfileId = (d["linkedProfileId"] as? String)?.trim().orEmpty(),
            text = text,
            photoUrl = photoUrl,
            mediaUrl = ((d["mediaUrl"] as? String)?.trim()?.ifBlank { photoUrl } ?: photoUrl),
            storagePath = (d["storagePath"] as? String)?.trim().orEmpty(),
            mediaType = (d["mediaType"] as? String)?.trim()?.ifBlank { if (photoUrl.isNotBlank()) "image" else "text" } ?: "text",
            mimeType = (d["mimeType"] as? String)?.trim().orEmpty(),
            sizeBytes = (d["sizeBytes"] as? Number)?.toLong() ?: 0L,
            country = (d["country"] as? String)?.trim()?.ifBlank { "السعودية" } ?: "السعودية",
            viewsCount = rawViews.coerceAtLeast(viewersList.size.coerceAtLeast(1)),
            viewers = viewersList,
            createdAt = parseAnyTimestampToIso(d["createdAt"]),
            expiresAtMillis = resolvedExpiresAtMillis
        )
    }

    private fun rebuildMergedStories() {
        val nowMillis = System.currentTimeMillis()
        val merged = linkedMapOf<String, StoryItem>()

        synchronized(apiStoriesMap) {
            for ((id, s) in apiStoriesMap) {
                if (id !in deletedStoryIds && !s.isExpired(nowMillis)) {
                    merged[id] = s
                }
            }
        }
        synchronized(firestoreStoriesMap) {
            for ((id, s) in firestoreStoriesMap) {
                if (id !in deletedStoryIds && !s.isExpired(nowMillis)) {
                    merged[id] = s
                }
            }
        }
        synchronized(localStoriesMap) {
            for ((id, s) in localStoriesMap) {
                if (id !in deletedStoryIds && !s.isExpired(nowMillis)) {
                    merged[id] = s
                }
            }
        }
        _stories.value = merged.values.sortedByDescending { it.createdAt }
    }

    suspend fun publishStory(text: String, photoBase64: String, country: String): Result<StoryItem> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        val cleanPhoto = photoBase64.trim()
        if (cleanText.isBlank() && cleanPhoto.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى كتابة نص الحالة أو إرفاق صورة"))
        }
        val myId = currentAuthenticatedUserIdOrNull()
            ?: return@withContext Result.failure(IllegalStateException("يرجى تسجيل الدخول لنشر حالة"))
        val myName = currentActiveUserName().ifBlank { "عضو موثق" }
        val myRole = when {
            _currentMatchmaker.value != null -> "matchmaker"
            _isAdminLoggedIn.value -> "admin"
            else -> "member"
        }
        val fbUid = firebaseAuth?.currentUser?.uid?.trim().orEmpty()
        val effectiveAuthorId = if (fbUid.isNotBlank() && myRole != "matchmaker") fbUid else myId
        val myAvatar = _currentMember.value?.avatarUrl?.takeIf { MediaManager.isValidHttpsMediaUrl(it) }.orEmpty()
        val myFirstProfileId = _profiles.value.firstOrNull {
            it.ownerId == effectiveAuthorId ||
                it.ownerId == myId ||
                (myRole == "matchmaker" && it.matchmakerUsername.equals(_currentMatchmaker.value?.cleanId, ignoreCase = true))
        }?.id.orEmpty()

        val storyId = "story_${System.currentTimeMillis()}"
        var resolvedPhotoUrl = ""
        var resolvedStoragePath = ""
        var resolvedMimeType = ""
        var resolvedSizeBytes = 0L

        if (cleanPhoto.isNotBlank()) {
            when {
                MediaManager.isValidHttpsMediaUrl(cleanPhoto) -> {
                    resolvedPhotoUrl = cleanPhoto
                    resolvedStoragePath = MediaManager.extractStoragePathFromUrl(cleanPhoto).orEmpty()
                    resolvedMimeType = "image/webp"
                }
                MediaManager.isLocalUriString(cleanPhoto) -> {
                    val uploaded = MediaManager.uploadStoryMedia(
                        context = context,
                        uri = Uri.parse(cleanPhoto),
                        uid = effectiveAuthorId,
                        storyId = storyId
                    ).getOrElse { err ->
                        return@withContext Result.failure(
                            IllegalStateException("فشل رفع صورة الحالة إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                        )
                    }
                    resolvedPhotoUrl = uploaded.downloadUrl
                    resolvedStoragePath = uploaded.storagePath
                    resolvedMimeType = uploaded.mimeType
                    resolvedSizeBytes = uploaded.sizeBytes
                }
                MediaManager.isLegacyBase64DataUri(cleanPhoto) -> {
                    val targetPath = MediaManager.buildStoryPath(effectiveAuthorId, storyId)
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        dataUri = cleanPhoto,
                        targetStoragePath = targetPath
                    ).getOrElse { err ->
                        return@withContext Result.failure(
                            IllegalStateException("فشل رفع صورة الحالة إلى التخزين السحابي: ${err.localizedMessage ?: "يرجى المحاولة مرة أخرى"}", err)
                        )
                    }
                    resolvedPhotoUrl = uploaded.downloadUrl
                    resolvedStoragePath = uploaded.storagePath
                    resolvedMimeType = uploaded.mimeType
                    resolvedSizeBytes = uploaded.sizeBytes
                }
                else -> {
                    return@withContext Result.failure(IllegalArgumentException("رابط صورة الحالة غير صالح"))
                }
            }
        }

        val nowIso = currentIsoTimestamp()
        val story = StoryItem(
            id = storyId,
            authorId = effectiveAuthorId,
            authorName = myName,
            authorRole = myRole,
            authorAvatar = myAvatar,
            linkedProfileId = myFirstProfileId,
            text = cleanText,
            photoUrl = resolvedPhotoUrl,
            mediaUrl = resolvedPhotoUrl,
            storagePath = resolvedStoragePath,
            mediaType = if (resolvedPhotoUrl.isNotBlank()) "image" else "text",
            mimeType = resolvedMimeType,
            sizeBytes = resolvedSizeBytes,
            country = country.ifBlank { "السعودية" },
            viewsCount = 1,
            viewers = listOf(effectiveAuthorId),
            createdAt = nowIso,
            expiresAtMillis = System.currentTimeMillis() + 7L * 24L * 60L * 60L * 1000L
        )

        var savedToSupabase = false
        var supabaseError: Throwable? = null
        try {
            val expiresIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date(story.expiresAtMillis))
            val supaStoryJson = JSONObject()
                .put("id", story.id)
                .put("owner_id", story.authorId.ifBlank { "admin" })
                .put("user_name", story.authorName.ifBlank { "إدارة المنصة" })
                .put("user_avatar", story.authorAvatar)
                .put("country", story.country)
                .put("city", "")
                .put("content", story.text)
                .put("photo_url", story.photoUrl)
                .put("storage_path", story.storagePath)
                .put("expires_at", expiresIso)
                .put("views_count", story.viewsCount)
                .put("viewers", JSONArray(story.viewers))
                .put("created_at", story.createdAt)
            val supaRes = SupabaseClient.executeRest(
                method = "POST",
                table = "stories",
                query = "on_conflict=id",
                jsonBody = supaStoryJson.toString(),
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            )
            savedToSupabase = supaRes.isSuccess
            if (supaRes.isFailure) {
                supabaseError = supaRes.exceptionOrNull()
                Log.w(TAG, "Supabase publishStory error: ${supabaseError?.message}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            supabaseError = e
            Log.w(TAG, "Supabase publishStory exception: ${e.message}")
        }

        if (!savedToSupabase) {
            if (resolvedStoragePath.isNotBlank()) {
                MediaManager.deleteMedia(context, resolvedStoragePath, collectReferencedStoragePaths(excludingStoryId = story.id))
            }
            val detail = supabaseError?.localizedMessage ?: "ضعف اتصال الإنترنت"
            return@withContext Result.failure(
                IllegalStateException("تعذر نشر الحالة في Supabase ($detail). يرجى التحقق من اتصال الإنترنت والمحاولة مرة أخرى.")
            )
        }

        deletedStoryIds.remove(story.id)
        synchronized(localStoriesMap) {
            localStoriesMap[story.id] = story
        }
        synchronized(apiStoriesMap) {
            apiStoriesMap[story.id] = story
        }
        rebuildMergedStories()
        saveLocalStoriesToPrefs()
        saveCachedRemoteStoriesToPrefs()

        Result.success(story)
    }

    private fun getOrCreateGuestViewerId(): String {
        val existing = prefs.getString("guest_story_viewer_id", "").orEmpty().trim()
        if (existing.isNotBlank()) return existing
        val created = "guest_${java.util.UUID.randomUUID().toString().take(12)}"
        prefs.edit().putString("guest_story_viewer_id", created).apply()
        return created
    }

    fun incrementStoryViews(story: StoryItem) {
        val myUid = currentAuthenticatedUserIdOrNull()?.takeIf { it.isNotBlank() } ?: getOrCreateGuestViewerId()
        if (myUid == story.authorId || myUid in story.viewers) {
            return
        }
        val nextViewers = (story.viewers + myUid).distinct()
        val updated = story.copy(
            viewsCount = (story.viewsCount + 1).coerceAtLeast(nextViewers.size),
            viewers = nextViewers
        )
        synchronized(localStoriesMap) {
            if (localStoriesMap.containsKey(story.id)) localStoriesMap[story.id] = updated
        }
        synchronized(apiStoriesMap) {
            if (apiStoriesMap.containsKey(story.id)) apiStoriesMap[story.id] = updated
        }
        synchronized(firestoreStoriesMap) {
            if (firestoreStoriesMap.containsKey(story.id)) firestoreStoriesMap[story.id] = updated
        }
        rebuildMergedStories()
        saveCachedRemoteStoriesToPrefs()
        repoScope.launch {
            try {
                val encodedId = URLEncoder.encode(story.id, "UTF-8")
                val payload = JSONObject()
                    .put("views_count", updated.viewsCount)
                    .put("viewers", JSONArray(updated.viewers))
                    .toString()
                SupabaseClient.executeRest(
                    method = "PATCH",
                    table = "stories",
                    query = "id=eq.$encodedId",
                    jsonBody = payload
                )
            } catch (_: Exception) {}
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val existingStory = synchronized(localStoriesMap) { localStoriesMap[storyId] }
                ?: synchronized(firestoreStoriesMap) { firestoreStoriesMap[storyId] }
                ?: synchronized(apiStoriesMap) { apiStoriesMap[storyId] }
            val oldStoragePath = existingStory?.resolvedStoragePath().orEmpty()

            val encodedId = URLEncoder.encode(storyId, "UTF-8")
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "stories",
                query = "id=eq.$encodedId"
            ).getOrThrow()

            deletedStoryIds.add(storyId)
            synchronized(localStoriesMap) { localStoriesMap.remove(storyId) }
            synchronized(apiStoriesMap) { apiStoriesMap.remove(storyId) }
            synchronized(firestoreStoriesMap) { firestoreStoriesMap.remove(storyId) }
            rebuildMergedStories()
            saveLocalStoriesToPrefs()
            saveCachedRemoteStoriesToPrefs()

            if (oldStoragePath.isNotBlank()) {
                MediaManager.deleteMedia(
                    context = context,
                    storagePathOrUrl = oldStoragePath,
                    referencedStoragePaths = collectReferencedStoragePaths(excludingStoryId = storyId)
                )
            }
            Unit
        }
    }

    private fun saveLocalStoriesToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_LOCAL_STORIES)
    }

    /**
     * بدء أو جلب محادثة مرتبطة بطلب زواج مع توحيد المعرّف مع محادثات الويب وFirestore
     * بصيغة موحدة ثابتة بترتيب معرفي المستخدمين أبجدياً: listingId_uid1_uid2 (أو uid1_uid2) لمنع تكرار المحادثات.
     */
    suspend fun startOrGetConversationForProfile(profile: MarriageProfile): ChatConversation? = withContext(Dispatchers.IO) {
        val myId = currentAuthenticatedUserIdOrNull() ?: return@withContext null
        val myName = currentActiveUserName().ifBlank { "عضو مسجل" }
        val myEmail = currentActiveUserEmail()
        val myPhoto = _currentMember.value?.avatarUrl ?: ""
        val myRole = if (_currentMatchmaker.value != null) "matchmaker" else "member"

        val targetId = when {
            profile.isMatchmakerSupervised && profile.matchmakerUsername.isNotBlank() -> "mm_${profile.matchmakerUsername.lowercase(Locale.ROOT)}"
            profile.ownerId.isNotBlank() -> profile.ownerId
            else -> "profile_owner_${profile.id}"
        }

        // منع المستخدم من مراسلة طلبه الشخصي
        val isOwnProfile = isCurrentUserIdentifier(targetId) ||
            (profile.ownerEmail.isNotBlank() && isCurrentUserIdentifier(profile.ownerEmail)) ||
            (profile.isMatchmakerSupervised && profile.matchmakerUsername.isNotBlank() && isCurrentUserIdentifier(profile.matchmakerUsername))
        if (isOwnProfile) {
            return@withContext null
        }

        val targetName = if (profile.isMatchmakerSupervised && profile.matchmakerName.isNotBlank()) {
            profile.matchmakerName
        } else {
            profile.name.ifBlank { "صاحب الطلب" }
        }
        val targetRole = if (profile.isMatchmakerSupervised) "matchmaker" else "member"
        val targetPhoto = profile.getSafeAvatarUrl()

        val deterministicId = com.example.model.buildDeterministicConversationId(
            uidA = myId,
            uidB = targetId,
            listingId = profile.id
        )
        val pairOnlyId = com.example.model.buildDeterministicConversationId(
            uidA = myId,
            uidB = targetId,
            listingId = ""
        )

        // البحث أولاً عن أي محادثة موجودة مسبقاً لنفس الطلب أو نفس المعرّف الموحد سواء أنشئت من الويب أو التطبيق
        val existing = _conversations.value.firstOrNull { conv ->
            val known = conv.allKnownConvIds()
            (deterministicId in known || pairOnlyId in known) ||
                ((conv.listingId == profile.id || conv.listingCode == profile.id) &&
                    (isCurrentUserIdentifier(conv.participantAId) ||
                        isCurrentUserIdentifier(conv.participantBId) ||
                        isCurrentUserIdentifier(conv.participantAEmail) ||
                        isCurrentUserIdentifier(conv.participantBEmail) ||
                        conv.participants.any { isCurrentUserIdentifier(it) }))
        }
        if (existing != null) return@withContext existing

        val sortedParticipants = listOf(myId, targetId).filter { it.isNotBlank() }.distinct().sorted()
        val participantNamesMap = linkedMapOf(
            myId to myName,
            targetId to targetName
        )
        val initialUnreadMap = linkedMapOf(
            myId to 0,
            targetId to 0
        )

        val now = currentIsoTimestamp()
        val listingTitle = "الطلب #${profile.id} — ${profile.name}"

        val newConv = ChatConversation(
            id = deterministicId,
            mergedIds = setOf(deterministicId, pairOnlyId),
            listingId = profile.id,
            listingCode = profile.id,
            listingTitle = listingTitle,
            participants = sortedParticipants,
            participantNames = participantNamesMap,
            participantAId = myId,
            participantAName = myName,
            participantAEmail = myEmail,
            participantARole = myRole,
            participantAPhoto = myPhoto,
            participantBId = targetId,
            participantBName = targetName,
            participantBEmail = profile.ownerEmail,
            participantBRole = targetRole,
            participantBPhoto = targetPhoto,
            lastMessage = "",
            lastMessageAt = now,
            lastSenderId = myId,
            unreadCountMap = initialUnreadMap,
            updatedAt = now,
            createdAt = now
        )

        synchronized(localConversationsMap) {
            localConversationsMap[deterministicId] = newConv
        }
        mergeConversationsAndMessages(persistToPrefs = true)

        newConv
    }

    /**
     * إنشاء أو فتح محادثة خاصة حقيقية مباشرة بين مستخدمين (من الدردشة المباشرة) بمعرّف موحّد:
     * `${minOf(myId, otherId)}_${maxOf(myId, otherId)}` وحفظها في جدول `conversations` في Supabase
     * مع حفظ `participant_ids` و`participant_names`.
     */
    suspend fun startOrGetDirectPrivateConversation(
        otherUserId: String,
        otherUserName: String,
        otherUserRole: String = "member",
        otherUserAvatar: String = ""
    ): Result<ChatConversation> = withContext(Dispatchers.IO) {
        val myId = currentChatUserIdOrNull()
            ?: return@withContext Result.failure(IllegalStateException("يرجى تسجيل الدخول أو الدخول السريع أولاً"))
        val myName = currentChatUserName().ifBlank { "عضو" }
        val myEmail = currentActiveUserEmail()
        val myPhoto = _currentMember.value?.avatarUrl.orEmpty()
        val myRole = when {
            _isAdminLoggedIn.value -> "admin"
            _currentMatchmaker.value != null -> "matchmaker"
            else -> "member"
        }

        val cleanOtherId = otherUserId.trim()
        val cleanOtherName = otherUserName.trim().ifBlank { "عضو" }
        if (cleanOtherId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("تعذر تحديد معرّف المستخدم لبدء المحادثة الخاصة"))
        }
        if (cleanOtherId == myId || isCurrentUserIdentifier(cleanOtherId)) {
            return@withContext Result.failure(IllegalArgumentException("لا يمكنك بدء محادثة خاصة مع نفسك"))
        }

        val minId = minOf(myId, cleanOtherId)
        val maxId = maxOf(myId, cleanOtherId)
        val unifiedConvId = "${minId}_${maxId}"
        val sortedParticipants = listOf(minId, maxId)
        val participantNamesMap = linkedMapOf(
            myId to myName,
            cleanOtherId to cleanOtherName
        )

        val existing = _conversations.value.firstOrNull { conv ->
            val known = conv.allKnownConvIds()
            unifiedConvId in known ||
                (conv.listingCode.isBlank() &&
                    conv.resolvedParticipantsList().toSet() == sortedParticipants.toSet())
        }

        val now = currentIsoTimestamp()
        val targetConv = if (existing != null) {
            val mergedNames = LinkedHashMap(existing.resolvedParticipantNamesMap()).apply {
                put(myId, myName)
                put(cleanOtherId, cleanOtherName)
            }
            existing.copy(
                participants = sortedParticipants,
                participantNames = mergedNames,
                participantAName = if (isCurrentUserIdentifier(existing.participantAId)) myName else cleanOtherName,
                participantBName = if (isCurrentUserIdentifier(existing.participantBId)) myName else cleanOtherName,
                updatedAt = existing.updatedAt.ifBlank { now }
            )
        } else {
            ChatConversation(
                id = unifiedConvId,
                mergedIds = setOf(unifiedConvId),
                listingId = "",
                listingCode = "",
                listingTitle = "دردشة خاصة مع $cleanOtherName",
                participants = sortedParticipants,
                participantNames = participantNamesMap,
                participantAId = myId,
                participantAName = myName,
                participantAEmail = myEmail,
                participantARole = myRole,
                participantAPhoto = myPhoto,
                participantBId = cleanOtherId,
                participantBName = cleanOtherName,
                participantBEmail = "",
                participantBRole = otherUserRole.ifBlank { "member" },
                participantBPhoto = otherUserAvatar,
                lastMessage = "",
                lastMessageAt = now,
                lastSenderId = "",
                unreadCountMap = linkedMapOf(myId to 0, cleanOtherId to 0),
                updatedAt = now,
                createdAt = now
            )
        }

        // حفظ أو تحديث سجل المحادثة في جدول conversations في Supabase مباشرة
        val namesJson = JSONObject().apply {
            for ((k, v) in targetConv.participantNames) put(k, v)
        }
        val supaConvPayload = JSONObject().apply {
            put("id", targetConv.id)
            put("participant_ids", JSONArray(sortedParticipants))
            put("participant_names", namesJson)
            put("participant1_id", minId)
            put("participant2_id", maxId)
            put("participant_a_id", targetConv.participantAId.ifBlank { myId })
            put("participant_a_name", targetConv.participantAName.ifBlank { myName })
            put("participant_b_id", targetConv.participantBId.ifBlank { cleanOtherId })
            put("participant_b_name", targetConv.participantBName.ifBlank { cleanOtherName })
            put("listing_title", targetConv.listingTitle.ifBlank { "دردشة خاصة مع $cleanOtherName" })
            put("last_message", targetConv.lastMessage)
            put("last_message_time", targetConv.lastMessageAt.ifBlank { now })
            put("unread_count", targetConv.unreadCount)
            put("created_at", targetConv.createdAt.ifBlank { now })
            put("updated_at", now)
        }

        val upsertRes = SupabaseClient.executeRest(
            method = "POST",
            table = "conversations",
            query = "on_conflict=id",
            jsonBody = supaConvPayload.toString(),
            headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
        )
        upsertRes.onFailure { err ->
            Log.w(TAG, "Direct private conversation upsert warning: ${err.message}")
        }

        synchronized(localConversationsMap) {
            localConversationsMap[targetConv.id] = targetConv
        }
        synchronized(apiConversationsMap) {
            apiConversationsMap[targetConv.id] = targetConv
        }
        mergeConversationsAndMessages(persistToPrefs = true)

        Result.success(targetConv)
    }

    /**
     * إرسال رسالة وحفظها مباشرة في جدولي conversations و messages في Supabase دون حفظ محلي صامت.
     */
    suspend fun sendChatMessage(conversationId: String, text: String): Result<ChatMessage> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("لا يمكن إرسال رسالة فارغة"))
        }
        val myId = currentChatUserIdOrNull()
            ?: return@withContext Result.failure(IllegalStateException("يرجى تسجيل الدخول لإرسال رسالة"))
        val myName = currentChatUserName().ifBlank { "عضو مسجل" }
        val myEmail = currentActiveUserEmail()

        val conv = _conversations.value.firstOrNull {
            it.id == conversationId || conversationId in it.allKnownConvIds()
        } ?: return@withContext Result.failure(IllegalStateException("المحادثة غير موجودة"))
        if (conv.isBlocked) {
            return@withContext Result.failure(IllegalStateException("لا يمكن إرسال رسائل في محادثة محظورة"))
        }

        val isCurrentUserA = isCurrentUserIdentifier(conv.participantAId) ||
            isCurrentUserIdentifier(conv.participantAEmail) ||
            isCurrentUserIdentifier(conv.participantAName)
        val isCurrentUserB = isCurrentUserIdentifier(conv.participantBId) ||
            isCurrentUserIdentifier(conv.participantBEmail) ||
            isCurrentUserIdentifier(conv.participantBName)

        val receiverId = when {
            isCurrentUserA && !isCurrentUserB -> conv.participantBId
            isCurrentUserB && !isCurrentUserA -> conv.participantAId
            else -> conv.participants.firstOrNull { !isCurrentUserIdentifier(it) } ?: conv.participantBId
        }.ifBlank { "target_user" }

        val receiverName = when {
            receiverId == conv.participantBId && conv.participantBName.isNotBlank() -> conv.participantBName
            receiverId == conv.participantAId && conv.participantAName.isNotBlank() -> conv.participantAName
            else -> conv.participantNames[receiverId] ?: "الطرف الآخر"
        }
        val listingCode = conv.listingCode.ifBlank { conv.listingId }

        val now = currentIsoTimestamp()
        val msgId = "msg_${System.currentTimeMillis()}_${(100..999).random()}"

        var resolvedText = cleanText
        var resolvedMediaUrl = ""
        var resolvedStoragePath = ""
        var resolvedMimeType = ""
        var resolvedSizeBytes = 0L
        var isPhotoMsg = false

        when {
            MediaManager.isLocalUriString(cleanText) -> {
                val uploaded = MediaManager.uploadChatMedia(
                    context = context,
                    uri = Uri.parse(cleanText),
                    conversationId = conv.id,
                    uid = myId,
                    messageId = msgId
                ).getOrElse { err ->
                    return@withContext Result.failure(
                        IllegalStateException("فشل رفع صورة المحادثة: ${err.message ?: "خطأ غير معروف"}", err)
                    )
                }
                isPhotoMsg = true
                resolvedMediaUrl = uploaded.downloadUrl
                resolvedStoragePath = uploaded.storagePath
                resolvedMimeType = uploaded.mimeType
                resolvedSizeBytes = uploaded.sizeBytes
                resolvedText = uploaded.downloadUrl
            }
            MediaManager.isLegacyBase64DataUri(cleanText) -> {
                val targetPath = MediaManager.buildChatPath(conv.id, myId, msgId)
                val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                    dataUri = cleanText,
                    targetStoragePath = targetPath
                ).getOrElse { err ->
                    return@withContext Result.failure(
                        IllegalStateException("فشل رفع صورة المحادثة: ${err.message ?: "خطأ غير معروف"}", err)
                    )
                }
                isPhotoMsg = true
                resolvedMediaUrl = uploaded.downloadUrl
                resolvedStoragePath = uploaded.storagePath
                resolvedMimeType = uploaded.mimeType
                resolvedSizeBytes = uploaded.sizeBytes
                resolvedText = uploaded.downloadUrl
            }
            MediaManager.isValidHttpsMediaUrl(cleanText) &&
                (cleanText.contains(".supabase.co/storage/") ||
                    cleanText.contains("firebasestorage.googleapis.com") ||
                    cleanText.contains(".firebasestorage.app") ||
                    cleanText.substringBefore("?").endsWith(".webp", ignoreCase = true) ||
                    cleanText.substringBefore("?").endsWith(".jpg", ignoreCase = true) ||
                    cleanText.substringBefore("?").endsWith(".jpeg", ignoreCase = true) ||
                    cleanText.substringBefore("?").endsWith(".png", ignoreCase = true)) -> {
                isPhotoMsg = true
                resolvedMediaUrl = cleanText
                resolvedStoragePath = MediaManager.extractStoragePathFromUrl(cleanText).orEmpty()
                resolvedMimeType = "image/webp"
                resolvedText = cleanText
            }
        }

        val msgType = if (isPhotoMsg) "image" else "text"
        val previewLastMsg = if (isPhotoMsg) "📸 صورة مرفقة" else resolvedText

        val msg = ChatMessage(
            id = msgId,
            conversationId = conv.id,
            listingId = listingCode,
            senderId = myId,
            senderName = myName,
            senderEmail = myEmail,
            receiverId = receiverId,
            receiverName = receiverName,
            text = resolvedText,
            type = msgType,
            mediaUrl = resolvedMediaUrl,
            storagePath = resolvedStoragePath,
            mimeType = resolvedMimeType,
            sizeBytes = resolvedSizeBytes,
            isRead = false,
            status = "delivered",
            createdAt = now
        )

        val nextReceiverUnread = (conv.unreadCountMap[receiverId] ?: 0) + 1
        val nextUnreadMap = LinkedHashMap<String, Int>().apply {
            for (uid in conv.resolvedParticipantsList()) put(uid, 0)
            putAll(conv.unreadCountMap)
            put(myId, 0)
            if (receiverId.isNotBlank()) {
                put(receiverId, nextReceiverUnread)
            }
        }
        val nextParticipants = listOf(myId, receiverId).filter { it.isNotBlank() }.distinct().sorted()
        val nextParticipantNames = LinkedHashMap<String, String>().apply {
            putAll(conv.resolvedParticipantNamesMap())
            put(myId, myName)
            if (receiverId.isNotBlank() && receiverName.isNotBlank()) {
                put(receiverId, receiverName)
            }
        }

        // 1. الحفظ الفوري والمباشر للمحادثة والرسالة في جداول Supabase (conversations و messages) أولاً
        try {
            val namesJson = JSONObject().apply {
                for ((k, v) in nextParticipantNames) put(k, v)
            }
            val supaConvJson = JSONObject()
                .put("id", conv.id)
                .put("participant_ids", JSONArray(nextParticipants))
                .put("participant_names", namesJson)
                .put("participant1_id", conv.participantAId.ifBlank { myId })
                .put("participant2_id", conv.participantBId.ifBlank { receiverId })
                .put("participant_a_id", conv.participantAId.ifBlank { myId })
                .put("participant_a_name", nextParticipantNames[conv.participantAId.ifBlank { myId }] ?: myName)
                .put("participant_b_id", conv.participantBId.ifBlank { receiverId })
                .put("participant_b_name", nextParticipantNames[conv.participantBId.ifBlank { receiverId }] ?: receiverName)
                .put("last_message", previewLastMsg)
                .put("last_message_time", now)
                .put("last_sender_id", myId)
                .put("unread_count", nextReceiverUnread)
                .put("created_at", conv.createdAt.ifBlank { now })
                .put("updated_at", now)
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = "conversations",
                query = "on_conflict=id",
                jsonBody = supaConvJson,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()

            val supaMsgJson = JSONObject()
                .put("id", msgId)
                .put("conversation_id", conv.id)
                .put("sender_id", myId)
                .put("sender_name", myName)
                .put("recipient_id", receiverId)
                .put("receiver_id", receiverId)
                .put("receiver_name", receiverName)
                .put("text", resolvedText)
                .put("media_url", resolvedMediaUrl)
                .put("storage_path", resolvedStoragePath)
                .put("timestamp", now)
                .put("is_read", false)
                .put("created_at", now)
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = "messages",
                query = "on_conflict=id",
                jsonBody = supaMsgJson,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Supabase save message failed: ${e.message}")
            return@withContext Result.failure(
                IllegalStateException("تعذر إرسال وحفظ الرسالة في Supabase: ${e.message ?: "خطأ في الاتصال"}", e)
            )
        }

        // 2. تحديث الذاكرة المحلية والـ Cache فقط بعد نجاح الحفظ في Supabase
        synchronized(localMessagesMap) {
            localMessagesMap[msgId] = msg
        }
        synchronized(apiMessagesMap) {
            apiMessagesMap[msgId] = msg
        }
        val updatedLocalConv = conv.copy(
            participants = nextParticipants,
            participantNames = nextParticipantNames,
            lastMessage = previewLastMsg,
            lastMessageAt = now,
            lastSenderId = myId,
            unreadCountMap = nextUnreadMap,
            updatedAt = now,
            messages = (conv.messages + msg).distinctBy { it.id }
        )
        synchronized(localConversationsMap) {
            localConversationsMap[conv.id] = updatedLocalConv
        }
        synchronized(apiConversationsMap) {
            apiConversationsMap[conv.id] = updatedLocalConv
        }
        mergeConversationsAndMessages(persistToPrefs = true)

        Result.success(msg)
    }

    suspend fun markConversationRead(conversationId: String) = withContext(Dispatchers.IO) {
        val myId = currentChatUserIdOrNull() ?: return@withContext
        val conv = _conversations.value.firstOrNull {
            it.id == conversationId || conversationId in it.allKnownConvIds()
        } ?: return@withContext

        val unreadMsgs = conv.messages.filter {
            !isCurrentUserIdentifier(it.senderId) &&
                !isCurrentUserIdentifier(it.senderEmail) &&
                (!it.isRead || it.status != "read")
        }
        val myUnreadInMap = conv.unreadCountMap.entries
            .firstOrNull { (k, _) -> isCurrentUserIdentifier(k) }
            ?.value ?: 0

        if (unreadMsgs.isEmpty() && myUnreadInMap == 0 && conv.unreadCount == 0) return@withContext

        for (m in unreadMsgs) {
            val readMsg = m.copy(isRead = true, status = "read")
            synchronized(localMessagesMap) { localMessagesMap[m.id] = readMsg }
            synchronized(apiMessagesMap) { apiMessagesMap[m.id] = readMsg }
            synchronized(firestoreMessagesMap) { firestoreMessagesMap[m.id] = readMsg }
        }

        val resetUnreadMap = LinkedHashMap<String, Int>().apply {
            for (uid in conv.resolvedParticipantsList()) put(uid, 0)
            putAll(conv.unreadCountMap)
            put(myId, 0)
            for (aliasKey in conv.unreadCountMap.keys) {
                if (isCurrentUserIdentifier(aliasKey)) {
                    put(aliasKey, 0)
                }
            }
        }
        val readConv = conv.copy(
            unreadCount = 0,
            unreadCountMap = resetUnreadMap,
            messages = conv.messages.map { m ->
                if (!isCurrentUserIdentifier(m.senderId) && !isCurrentUserIdentifier(m.senderEmail)) {
                    m.copy(isRead = true, status = "read")
                } else m
            }
        )
        synchronized(localConversationsMap) { localConversationsMap[conv.id] = readConv }
        synchronized(apiConversationsMap) { apiConversationsMap[conv.id] = readConv }
        mergeConversationsAndMessages(persistToPrefs = true)

        try {
            val encodedConvId = URLEncoder.encode(conv.id, "UTF-8")
            SupabaseClient.executeRest(
                method = "PATCH",
                table = "messages",
                query = "conversation_id=eq.$encodedConvId&is_read=eq.false",
                jsonBody = JSONObject().put("is_read", true).toString()
            )
            SupabaseClient.executeRest(
                method = "PATCH",
                table = "conversations",
                query = "id=eq.$encodedConvId",
                jsonBody = JSONObject().put("unread_count", 0).toString()
            )
        } catch (_: Exception) {}
    }

    suspend fun toggleBlockConversation(conversationId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val myId = currentChatUserIdOrNull()
                ?: throw IllegalStateException("يرجى تسجيل الدخول لإدارة الحظر")
            val conv = _conversations.value.firstOrNull {
                it.id == conversationId || conversationId in it.allKnownConvIds()
            } ?: throw IllegalStateException("المحادثة غير موجودة")
            val nextBlocked = !conv.isBlocked
            val blockedBy = if (nextBlocked) myId else ""
            val now = currentIsoTimestamp()

            val otherId = conv.participants.firstOrNull { !isCurrentUserIdentifier(it) }
                ?: if (isCurrentUserIdentifier(conv.participantAId)) conv.participantBId else conv.participantAId
            if (otherId.isNotBlank()) {
                if (nextBlocked) {
                    val payload = JSONObject()
                        .put("blocker_id", myId)
                        .put("blocked_id", otherId)
                        .put("created_at", now)
                        .toString()
                    SupabaseClient.executeRest(
                        method = "POST",
                        table = "blocks",
                        query = "on_conflict=blocker_id,blocked_id",
                        jsonBody = payload,
                        headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                    ).getOrThrow()
                } else {
                    val encBlocker = URLEncoder.encode(myId, "UTF-8")
                    val encBlocked = URLEncoder.encode(otherId, "UTF-8")
                    SupabaseClient.executeRest(
                        method = "DELETE",
                        table = "blocks",
                        query = "blocker_id=eq.$encBlocker&blocked_id=eq.$encBlocked"
                    ).getOrThrow()
                }
            }

            val updated = conv.copy(
                isBlocked = nextBlocked,
                blockedBy = blockedBy,
                updatedAt = now
            )
            synchronized(localConversationsMap) { localConversationsMap[conv.id] = updated }
            synchronized(apiConversationsMap) { apiConversationsMap[conv.id] = updated }
            mergeConversationsAndMessages(persistToPrefs = true)
            nextBlocked
        }
    }

    suspend fun reportConversationOrProfile(targetId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val reporterId = currentAuthenticatedUserIdOrNull() ?: "visitor"
            val now = currentIsoTimestamp()
            val reportId = "rep_${System.currentTimeMillis()}_${(1000..9999).random()}"
            val supaReport = JSONObject()
                .put("id", reportId)
                .put("reporter_id", reporterId)
                .put("reported_id", targetId)
                .put("reason", reason)
                .put("details", "")
                .put("status", "pending")
                .put("created_at", now)
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = "reports",
                query = "on_conflict=id",
                jsonBody = supaReport,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()
            Unit
        }
    }

    fun exportProfilesJsonBackup(): String {
        val arr = JSONArray()
        for (p in _profiles.value) {
            arr.put(JSONObject(p.toFirestoreMap()))
        }
        return JSONObject()
            .put("exportedAt", currentIsoTimestamp())
            .put("count", arr.length())
            .put("profiles", arr)
            .toString(2)
    }

    suspend fun importProfilesJsonBackup(jsonStr: String): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val arr = if (jsonStr.trim().startsWith("[")) {
                JSONArray(jsonStr)
            } else {
                JSONObject(jsonStr).optJSONArray("profiles") ?: JSONArray()
            }
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val p = parseProfileFromJsonObject(obj) ?: continue
                saveOrUpdateProfile(p)
                count++
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeGetWithFailover(path: String): String? = null

    private fun executePostWithFailover(path: String, jsonBody: String): String? = null

    private fun executePostToAllEndpoints(path: String, jsonBody: String) {}

    private fun executeDeleteWithFailover(path: String): Boolean = false

    private fun savePendingDraftToPrefs(draft: MemberAccount) {
        try {
            val obj = JSONObject(draft.toFirestoreMap())
            prefs.edit().putString("pending_member_draft_${draft.email.lowercase(Locale.ROOT)}", obj.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun loadPendingDraftFromPrefs(email: String): MemberAccount? {
        val raw = prefs.getString("pending_member_draft_${email.lowercase(Locale.ROOT)}", null) ?: return null
        return try {
            val m = JSONObject(raw)
            MemberAccount(
                id = m.optString("id"),
                serverId = m.optString("serverId"),
                name = m.optString("name"),
                email = m.optString("email"),
                phone = m.optString("phone"),
                gender = m.optString("gender", "male"),
                country = m.optString("country", "السعودية"),
                region = m.optString("region", "الرياض"),
                avatarUrl = m.optString("avatarUrl", ""),
                emailVerified = false
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * تحميل سريع للإعدادات الخفيفة وجلسة الدخول فقط عند فتح التطبيق لمنع أي حظر للخيط الرئيسي.
     */
    private fun loadLightweightSessionPreferences() {
        _isDarkMode.value = prefs.getBoolean("is_dark_mode", true)
        _favoriteIds.value = prefs.getStringSet("favorite_profile_ids", emptySet()) ?: emptySet()
        _followedMatchmakers.value = prefs.getStringSet("followed_matchmakers", emptySet()) ?: emptySet()
        prefs.getStringSet("deleted_profile_ids", emptySet())?.let {
            deletedProfileIds.addAll(it)
        }
        prefs.getStringSet("deleted_story_ids", emptySet())?.let {
            deletedStoryIds.addAll(it)
        }
        val savedAdminMode = prefs.getBoolean("last_active_mode_is_admin", false)
        val savedAdminEmail = prefs.getString("admin_session_email", "").orEmpty()
        if (savedAdminMode && AdminAuthSecurity.isPrimaryAdminEmail(savedAdminEmail)) {
            _isAdminLoggedIn.value = true
            _adminSessionEmail.value = AdminAuthSecurity.PRIMARY_ADMIN_EMAIL
            _adminSessionUid.value = prefs.getString("admin_session_uid", "admin_master").orEmpty().ifBlank { "admin_master" }
        } else {
            _isAdminLoggedIn.value = false
        }

        // 1. تحميل جلسة العضو من khataba_member_session (أو المفتاح السابق للتوافق)
        val savedMemberJson = prefs.getString(PREF_MEMBER_SESSION, null)
            ?: prefs.getString("current_member_json", null)
        if (!savedMemberJson.isNullOrBlank()) {
            try {
                val m = JSONObject(savedMemberJson)
                val savedId = m.optString("id").trim()
                val savedEmail = m.optString("email").trim()
                if (savedId.isNotBlank() || savedEmail.isNotBlank()) {
                    _currentMember.value = MemberAccount(
                        id = savedId,
                        serverId = m.optString("serverId", savedId),
                        name = m.optString("name"),
                        email = savedEmail,
                        phone = m.optString("phone"),
                        gender = m.optString("gender", "male"),
                        country = m.optString("country", "السعودية"),
                        region = m.optString("region", "الرياض"),
                        avatarUrl = m.optString("avatarUrl", ""),
                        emailVerified = true
                    )
                }
            } catch (_: Exception) {}
        }

        prefs.getString("current_matchmaker_json", null)?.let { json ->
            try {
                val m = JSONObject(json)
                _currentMatchmaker.value = MatchmakerAccount(
                    username = m.optString("username"),
                    password = m.optString("password"),
                    phone = m.optString("phone"),
                    displayName = m.optString("displayName")
                )
            } catch (_: Exception) {}
        }
    }

    /**
     * تحميل قوائم JSON الكبيرة (العروض، القصص، الخطابات، المحادثات، الرسائل) في خيط IO خلفي لمنع ANR.
     */
    private suspend fun loadHeavyCachedDataOnIo() = withContext(Dispatchers.IO) {
        prefs.getString("local_stories_json", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                synchronized(localStoriesMap) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val s = parseStoryFromJsonObject(obj) ?: continue
                        if (s.id.isNotBlank() && !s.isExpired() && s.id !in deletedStoryIds) {
                            localStoriesMap[s.id] = s
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        prefs.getString("cached_remote_stories_json", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                synchronized(apiStoriesMap) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val s = parseStoryFromJsonObject(obj) ?: continue
                        if (s.id.isNotBlank() && !s.isExpired() && s.id !in deletedStoryIds) {
                            apiStoriesMap[s.id] = s
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        prefs.getString("cached_matchmakers_json", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                val cachedList = mutableListOf<MatchmakerAccount>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val username = obj.optString("username").trim().lowercase(Locale.ROOT).removePrefix("@")
                    if (username.isNotBlank()) {
                        cachedList.add(
                            MatchmakerAccount(
                                username = username,
                                password = "",
                                phone = obj.optString("phone", "966556164209"),
                                displayName = obj.optString("displayName", "الخطابة $username"),
                                isArchived = obj.optBoolean("isArchived", false)
                            )
                        )
                    }
                }
                if (cachedList.isNotEmpty()) {
                    mergeMatchmakers(cachedList)
                }
            } catch (_: Exception) {}
        }

        prefs.getString("cached_remote_profiles_json", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                synchronized(apiProfilesMap) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        parseProfileFromJsonObject(obj)?.let { p ->
                            if (p.id !in deletedProfileIds) {
                                apiProfilesMap[p.id] = p
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        prefs.getString("local_profiles_json", null)?.let { json ->
            try {
                val arr = JSONArray(json)
                synchronized(localProfilesMap) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        parseProfileFromJsonObject(obj)?.let { p ->
                            if (p.id !in deletedProfileIds) {
                                localProfilesMap[p.id] = p
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 2. تحميل جميع الرسائل المحفوظة في الهاتف تحت المفتاح khataba_chat_msgs_v1
        prefs.getString(PREF_CHAT_MSGS, null)?.let { msgsJson ->
            try {
                val arr = JSONArray(msgsJson)
                synchronized(localMessagesMap) {
                    for (i in 0 until arr.length()) {
                        val mObj = arr.optJSONObject(i) ?: continue
                        parseMessageFromJsonObject(mObj)?.let { msg ->
                            localMessagesMap[msg.id] = msg
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading $PREF_CHAT_MSGS: ${e.message}")
            }
        }

        // 3. تحميل جميع المحادثات المحفوظة في الهاتف تحت المفتاح khataba_chat_convs_v1
        prefs.getString(PREF_CHAT_CONVS, null)?.let { convsJson ->
            try {
                val arr = JSONArray(convsJson)
                synchronized(localConversationsMap) {
                    for (i in 0 until arr.length()) {
                        val cObj = arr.optJSONObject(i) ?: continue
                        parseConversationFromJsonObject(cObj)?.let { conv ->
                            localConversationsMap[conv.id] = conv
                            synchronized(localMessagesMap) {
                                for (m in conv.messages) {
                                    localMessagesMap[m.id] = m
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading $PREF_CHAT_CONVS: ${e.message}")
            }
        }
    }

    /**
     * جدولة عملية حفظ محلية مجمّعة (Batch) بحيث تُدمج عدة عمليات حفظ متقاربة في معاملة
     * SharedPreferences.Editor.apply() واحدة على خيط Dispatchers.IO لتفادي التهنيق (ANR).
     */
    private fun scheduleBatchedPrefsSave(flag: Int) {
        pendingPrefsDirtyFlags.updateAndGet { it or flag }
        synchronized(prefsBatchScheduleLock) {
            prefsBatchJob?.cancel()
            prefsBatchJob = repoScope.launch {
                delay(300L)
                flushBatchedPrefsInternal()
            }
        }
    }

    fun flushPendingLocalSavesNow() {
        if (pendingPrefsDirtyFlags.get() == 0) return
        synchronized(prefsBatchScheduleLock) {
            prefsBatchJob?.cancel()
            prefsBatchJob = null
        }
        repoScope.launch {
            flushBatchedPrefsInternal()
        }
    }

    private suspend fun flushBatchedPrefsInternal() = withContext(Dispatchers.IO) {
        prefsBatchMutex.withLock {
            val flags = pendingPrefsDirtyFlags.getAndSet(0)
            if (flags == 0) return@withLock

            try {
                val editor = prefs.edit()
                var hasChanges = false

                if ((flags and DIRTY_CHAT_STATE) != 0) {
                    val convsArray = JSONArray()
                    synchronized(localConversationsMap) {
                        for (conv in localConversationsMap.values) {
                            val cJson = JSONObject(conv.toJsonMap())
                            val embeddedArr = JSONArray()
                            for (m in conv.messages) {
                                embeddedArr.put(JSONObject(m.toJsonMap()))
                            }
                            cJson.put("messages", embeddedArr)
                            convsArray.put(cJson)
                        }
                    }
                    val msgsArray = JSONArray()
                    synchronized(localMessagesMap) {
                        for (msg in localMessagesMap.values) {
                            msgsArray.put(JSONObject(msg.toJsonMap()))
                        }
                    }
                    editor.putString(PREF_CHAT_CONVS, convsArray.toString())
                    editor.putString(PREF_CHAT_MSGS, msgsArray.toString())
                    hasChanges = true
                }

                if ((flags and DIRTY_LOCAL_PROFILES) != 0) {
                    val arr = JSONArray()
                    synchronized(localProfilesMap) {
                        for (p in localProfilesMap.values) {
                            arr.put(JSONObject(p.toFirestoreMap()))
                        }
                    }
                    editor.putString("local_profiles_json", arr.toString())
                    editor.putStringSet("deleted_profile_ids", deletedProfileIds.toSet())
                    hasChanges = true
                }

                if ((flags and DIRTY_REMOTE_PROFILES) != 0) {
                    val arr = JSONArray()
                    for (p in _profiles.value.take(150)) {
                        if (p.id !in deletedProfileIds) {
                            arr.put(JSONObject(p.toFirestoreMap()))
                        }
                    }
                    editor.putString("cached_remote_profiles_json", arr.toString())
                    hasChanges = true
                }

                if ((flags and DIRTY_LOCAL_STORIES) != 0) {
                    val arr = JSONArray()
                    synchronized(localStoriesMap) {
                        for (s in localStoriesMap.values) {
                            if (!s.isExpired()) {
                                arr.put(s.toJsonObject())
                            }
                        }
                    }
                    editor.putString("local_stories_json", arr.toString())
                    editor.putStringSet("deleted_story_ids", deletedStoryIds.toSet())
                    hasChanges = true
                }

                if ((flags and DIRTY_REMOTE_STORIES) != 0) {
                    val arr = JSONArray()
                    for (s in _stories.value) {
                        if (!s.isExpired() && s.id !in deletedStoryIds) {
                            arr.put(s.toJsonObject())
                        }
                    }
                    editor.putString("cached_remote_stories_json", arr.toString())
                    hasChanges = true
                }

                if ((flags and DIRTY_MATCHMAKERS) != 0) {
                    val arr = JSONArray()
                    for (m in _matchmakers.value) {
                        if (!m.isArchived) {
                            arr.put(JSONObject(m.toFirestoreMap()))
                        }
                    }
                    editor.putString("cached_matchmakers_json", arr.toString())
                    hasChanges = true
                }

                if (hasChanges) {
                    editor.apply()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed flushing batched prefs: ${e.message}")
            }
        }
    }

    /**
     * حفظ نسخة كاملة من المحادثات والرسائل في ذاكرة الهاتف (SharedPreferences) ضمن دفعة الحفظ المجمّعة (Batch).
     */
    private fun saveChatStateToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_CHAT_STATE)
    }

    private fun saveAuthSessionsToPrefs() {
        val editor = prefs.edit()
        editor.remove("is_admin_logged_in")
        editor.putBoolean("last_active_mode_is_admin", _isAdminLoggedIn.value)
        if (_isAdminLoggedIn.value) {
            editor.putString("admin_session_email", _adminSessionEmail.value)
            editor.putString("admin_session_uid", _adminSessionUid.value)
        } else {
            editor.remove("admin_session_email")
            editor.remove("admin_session_uid")
        }
        val mem = _currentMember.value
        if (mem != null) {
            val memberJson = JSONObject(mem.copy(emailVerified = true).toFirestoreMap()).toString()
            editor.putString(PREF_MEMBER_SESSION, memberJson)
            editor.putString("current_member_json", memberJson)
        } else {
            editor.remove(PREF_MEMBER_SESSION)
            editor.remove("current_member_json")
        }

        val mm = _currentMatchmaker.value
        if (mm != null) {
            editor.putString(
                "current_matchmaker_json",
                JSONObject()
                    .put("username", mm.cleanId)
                    .put("password", mm.password)
                    .put("phone", mm.phone)
                    .put("displayName", mm.displayName)
                    .toString()
            )
        } else {
            editor.remove("current_matchmaker_json")
        }
        editor.apply()
    }

    private fun saveLocalProfilesToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_LOCAL_PROFILES)
    }

    /**
     * حفظ نسخة مؤقتة (Cache) من آخر عروض حية ضمن دفعة الحفظ المجمّعة (Batch).
     */
    private fun saveCachedRemoteProfilesToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_REMOTE_PROFILES)
    }

    private fun saveCachedRemoteStoriesToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_REMOTE_STORIES)
    }

    private fun saveCachedMatchmakersToPrefs() {
        scheduleBatchedPrefsSave(DIRTY_MATCHMAKERS)
    }
}
