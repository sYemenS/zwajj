package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.LIVE_CHAT_LINK_FORBIDDEN_MESSAGE
import com.example.model.LiveChatMessage
import com.example.model.QuickGuestSession
import com.example.model.containsForbiddenLiveChatLink
import com.example.model.currentIsoTimestamp
import com.example.model.parseLiveChatMessageFromJson
import com.example.model.parseLiveChatMessagesArray
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

/**
 * مستودع الدردشة المباشرة وجلسة الدخول السريع والبلاغات والحظر.
 * يرسل ترويسات Supabase الكاملة (apikey + Authorization: Bearer + Content-Type + Prefer: return=representation)
 * في كل طلب لجداول `public_chat_messages` و`users` و`blocks_reports`.
 */
class LiveChatRepository(private val appContext: Context) {

    companion object {
        private const val TAG = "LiveChatRepository"
        private const val PREFS_NAME = "khataba_live_chat_prefs_v1"
        private const val KEY_QUICK_USER_ID = "quick_user_id"
        private const val KEY_QUICK_USER_NAME = "quick_user_name"
        private const val KEY_LEGACY_QUICK_DISPLAY_NAME = "quick_display_name"
        private const val KEY_QUICK_CREATED_AT = "quick_created_at"
        private const val KEY_BLOCKED_USER_IDS = "blocked_live_chat_user_ids"
        private const val KEY_BANNER_DISMISSED = "quick_banner_dismissed"
    }

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _quickGuestSession = MutableStateFlow<QuickGuestSession?>(loadSavedQuickSession())
    val quickGuestSession: StateFlow<QuickGuestSession?> = _quickGuestSession.asStateFlow()

    private val _messages = MutableStateFlow<List<LiveChatMessage>>(emptyList())
    val messages: StateFlow<List<LiveChatMessage>> = _messages.asStateFlow()

    private val _blockedUserIds = MutableStateFlow<Set<String>>(loadBlockedUserIds())
    val blockedUserIds: StateFlow<Set<String>> = _blockedUserIds.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _quickBannerDismissed = MutableStateFlow(prefs.getBoolean(KEY_BANNER_DISMISSED, false))
    val quickBannerDismissed: StateFlow<Boolean> = _quickBannerDismissed.asStateFlow()

    private fun buildLiveChatHeaders(preferValue: String = "return=representation"): Map<String, String> = mapOf(
        "apikey" to SupabaseClient.supabaseAnonKey,
        "Authorization" to "Bearer ${SupabaseClient.supabaseAnonKey}",
        "Content-Type" to "application/json",
        "Prefer" to preferValue
    )

    fun reloadQuickGuestSession(): QuickGuestSession? {
        val loaded = loadSavedQuickSession()
        _quickGuestSession.value = loaded
        return loaded
    }

    fun hasSavedQuickGuestSession(): Boolean {
        return (_quickGuestSession.value ?: loadSavedQuickSession()) != null
    }

    private fun loadSavedQuickSession(): QuickGuestSession? {
        val id = prefs.getString(KEY_QUICK_USER_ID, null)?.trim().orEmpty()
        val savedName = prefs.getString(KEY_QUICK_USER_NAME, null)?.trim().orEmpty()
            .ifBlank { prefs.getString(KEY_LEGACY_QUICK_DISPLAY_NAME, null)?.trim().orEmpty() }
        val createdAt = prefs.getString(KEY_QUICK_CREATED_AT, null)?.trim().orEmpty()
        if (id.isBlank() || savedName.length < 2) return null

        // ترحيل المفتاح القديم إلى quick_user_name لضمان الثبات الدائم
        if (prefs.getString(KEY_QUICK_USER_NAME, null).isNullOrBlank()) {
            prefs.edit().putString(KEY_QUICK_USER_NAME, savedName).apply()
        }
        return QuickGuestSession(
            userId = id,
            displayName = savedName,
            createdAt = createdAt.ifBlank { currentIsoTimestamp() }
        )
    }

    private fun saveQuickSessionLocalPermanent(session: QuickGuestSession) {
        prefs.edit()
            .putString(KEY_QUICK_USER_ID, session.userId)
            .putString(KEY_QUICK_USER_NAME, session.displayName)
            .putString(KEY_LEGACY_QUICK_DISPLAY_NAME, session.displayName)
            .putString(KEY_QUICK_CREATED_AT, session.createdAt)
            .commit()
        _quickGuestSession.value = session
    }

    private fun loadBlockedUserIds(): Set<String> {
        val raw = prefs.getString(KEY_BLOCKED_USER_IDS, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val set = linkedSetOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) set.add(item)
            }
            set
        }.getOrDefault(emptySet())
    }

    private fun persistBlockedUserIds(ids: Set<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.edit().putString(KEY_BLOCKED_USER_IDS, arr.toString()).apply()
        _blockedUserIds.value = ids
    }

    fun dismissQuickBanner() {
        prefs.edit().putBoolean(KEY_BANNER_DISMISSED, true).apply()
        _quickBannerDismissed.value = true
    }

    /**
     * تسجيل الدخول السريع لمرة واحدة فقط: حفظ quick_user_id و quick_user_name دائماً في SharedPreferences
     * وتسجيله في جدول `users` في Supabase.
     */
    suspend fun registerQuickGuest(rawDisplayName: String): Result<QuickGuestSession> = withContext(Dispatchers.IO) {
        val cleanName = rawDisplayName.trim()
        if (cleanName.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("يرجى كتابة اسم مستعار من حرفين على الأقل"))
        }

        val existing = _quickGuestSession.value ?: loadSavedQuickSession()
        val userId = existing?.userId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val now = currentIsoTimestamp()
        val session = QuickGuestSession(
            userId = userId,
            displayName = cleanName,
            createdAt = now
        )

        // الحفظ المحلي الفوري والدائم قبل الطلب حتى لا يُطلب الاسم مرة أخرى أبداً
        saveQuickSessionLocalPermanent(session)

        val payload = JSONObject().apply {
            put("id", userId)
            put("name", cleanName)
            put("display_name", cleanName)
            put("username", cleanName)
            put("role", "member")
            put("auth_type", "quick_guest")
            put("is_guest", true)
            put("created_at", now)
            put("updated_at", now)
        }

        val supaResult = SupabaseClient.executeRest(
            method = "POST",
            table = "users",
            query = "on_conflict=id",
            jsonBody = payload.toString(),
            headers = buildLiveChatHeaders("resolution=merge-duplicates,return=representation")
        )

        supaResult.onFailure { err ->
            Log.w(TAG, "Quick guest upsert to Supabase users table warning: ${err.message}")
        }

        Result.success(session)
    }

    /**
     * جلب آخر 50 رسالة من جدول `public_chat_messages` باستخدام `select=*&order=created_at.desc&limit=50`
     * ثم عكس القائمة (من الأقدم للأحدث)، دون مسح الرسائل المعروضة في حال فشل التحديث التلقائي.
     */
    suspend fun fetchPublicChatMessages(limit: Int = 50, silent: Boolean = false): Result<List<LiveChatMessage>> =
        withContext(Dispatchers.IO) {
            if (!silent && _messages.value.isEmpty()) {
                _isLoading.value = true
            }
            try {
                val res = SupabaseClient.executeRest(
                    method = "GET",
                    table = "public_chat_messages",
                    query = "select=*&order=created_at.desc&limit=$limit",
                    headers = buildLiveChatHeaders("return=representation")
                )
                res.fold(
                    onSuccess = { body ->
                        // الاستعلام يعيد أحدث 50 رسالة تنازلياً؛ نعكسها لتُعرض من الأقدم للأحدث
                        val remoteAsc = parseLiveChatMessagesArray(body).reversed()
                        val pendingLocal = _messages.value.filter { it.isPending }
                        val remoteIds = remoteAsc.map { it.id }.toSet()
                        val merged = ArrayList<LiveChatMessage>(remoteAsc.size + pendingLocal.size).apply {
                            addAll(remoteAsc)
                            for (p in pendingLocal) {
                                if (p.id !in remoteIds) add(p)
                            }
                        }.distinctBy { it.id }

                        _messages.value = merged
                        _lastError.value = null
                        Result.success(merged)
                    },
                    onFailure = { err ->
                        val readable = humanizeNetworkError(err)
                        // لا تمسح الرسائل المعروضة إذا فشل التحديث التلقائي
                        _lastError.value = readable
                        Result.failure(Exception(readable, err))
                    }
                )
            } finally {
                _isLoading.value = false
            }
        }

    /**
     * مزامنة قائمة المستخدمين المحظورين من جدول `blocks_reports` للمستخدم الحالي.
     */
    suspend fun syncBlockedUsersFromSupabase(reporterId: String) = withContext(Dispatchers.IO) {
        if (reporterId.isBlank()) return@withContext
        val encoded = runCatching { URLEncoder.encode(reporterId, "UTF-8") }.getOrDefault(reporterId)
        val res = SupabaseClient.executeRest(
            method = "GET",
            table = "blocks_reports",
            query = "select=*&reporter_id=eq.$encoded",
            headers = buildLiveChatHeaders("return=representation")
        )
        res.onSuccess { body ->
            val trimmed = body.trim()
            if (!trimmed.startsWith("[")) return@onSuccess
            runCatching {
                val arr = JSONArray(trimmed)
                val merged = _blockedUserIds.value.toMutableSet()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val type = obj.optString("action_type")
                        .ifBlank { obj.optString("type") }
                        .trim()
                        .lowercase()
                    val isBlock = type == "block" || obj.optBoolean("is_blocked", false)
                    if (isBlock) {
                        val targetId = obj.optString("target_user_id")
                            .ifBlank { obj.optString("blocked_user_id") }
                            .ifBlank { obj.optString("target_id") }
                            .trim()
                        if (targetId.isNotBlank()) merged.add(targetId)
                    }
                }
                if (merged != _blockedUserIds.value) {
                    persistBlockedUserIds(merged)
                }
            }
        }
    }

    /**
     * إرسال رسالة نصية (حروف وأرقام وإيموجي فقط) إلى جدول `public_chat_messages`
     * بالأعمدة الدقيقة فقط:
     * sender_id, sender_name, sender_avatar, sender_role, sender_gender, sender_country,
     * text, reply_to_id, reply_to_sender, reply_to_text.
     */
    suspend fun sendMessage(
        senderId: String,
        senderName: String,
        senderRole: String,
        senderAvatar: String,
        senderGender: String = "",
        senderCountry: String = "",
        text: String,
        replyTo: LiveChatMessage? = null
    ): Result<LiveChatMessage> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("يرجى كتابة نص الرسالة"))
        }
        if (containsForbiddenLiveChatLink(cleanText)) {
            return@withContext Result.failure(IllegalArgumentException(LIVE_CHAT_LINK_FORBIDDEN_MESSAGE))
        }

        val tempId = "pending_${UUID.randomUUID()}"
        val now = currentIsoTimestamp()
        val effectiveSenderName = senderName.trim().ifBlank {
            (_quickGuestSession.value ?: loadSavedQuickSession())?.displayName ?: "عضو"
        }
        val replyPreview = replyTo?.content?.trim()?.take(140).orEmpty()

        val optimisticMsg = LiveChatMessage(
            id = tempId,
            senderId = senderId,
            senderName = effectiveSenderName,
            senderRole = senderRole.ifBlank { "member" },
            senderAvatar = senderAvatar,
            senderGender = senderGender,
            senderCountry = senderCountry,
            content = cleanText,
            imageUrl = "",
            replyToId = replyTo?.id.orEmpty(),
            replyToSender = replyTo?.senderName.orEmpty(),
            replyToText = replyPreview,
            createdAt = now,
            isPending = true
        )

        // إظهار الرسالة فوراً أثناء الإرسال ومنع التكرار
        _messages.value = (_messages.value.filterNot { it.id == tempId } + optimisticMsg)

        val payload = JSONObject().apply {
            put("sender_id", optimisticMsg.senderId)
            put("sender_name", optimisticMsg.senderName)
            put("sender_avatar", optimisticMsg.senderAvatar)
            put("sender_role", optimisticMsg.senderRole)
            put("sender_gender", optimisticMsg.senderGender)
            put("sender_country", optimisticMsg.senderCountry)
            put("text", cleanText)
            if (replyTo != null && replyTo.id.isNotBlank()) {
                put("reply_to_id", replyTo.id)
                put("reply_to_sender", replyTo.senderName)
                put("reply_to_text", replyPreview)
            } else {
                put("reply_to_id", JSONObject.NULL)
                put("reply_to_sender", JSONObject.NULL)
                put("reply_to_text", JSONObject.NULL)
            }
        }

        val res = SupabaseClient.executeRest(
            method = "POST",
            table = "public_chat_messages",
            query = "",
            jsonBody = payload.toString(),
            headers = buildLiveChatHeaders("return=representation")
        )

        res.fold(
            onSuccess = { body ->
                val confirmed = parseSingleMessageFromResponse(body)
                    ?: optimisticMsg.copy(id = "sent_${UUID.randomUUID()}", isPending = false)
                _messages.value = _messages.value
                    .map { if (it.id == tempId) confirmed.copy(isPending = false) else it }
                    .distinctBy { it.id }
                _lastError.value = null
                Result.success(confirmed)
            },
            onFailure = { err ->
                // إزالة الرسالة المؤقتة وإرجاع سبب الخطأ الحقيقي لعرضه في Snackbar
                _messages.value = _messages.value.filterNot { it.id == tempId }
                val realError = err.message?.takeIf { it.isNotBlank() } ?: humanizeNetworkError(err)
                Result.failure(Exception(realError, err))
            }
        )
    }

    /**
     * حفظ إبلاغ أو حظر فعلي في جدول `blocks_reports` في Supabase، وإخفاء رسائل المستخدم المحظور فوراً.
     */
    suspend fun submitBlockOrReport(
        reporterId: String,
        reporterName: String,
        targetMessage: LiveChatMessage,
        actionType: String, // "report" | "block"
        reason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val isBlock = actionType.equals("block", ignoreCase = true)
        if (isBlock && targetMessage.senderId.isNotBlank()) {
            val updated = _blockedUserIds.value + targetMessage.senderId
            persistBlockedUserIds(updated)
        }

        val recordId = UUID.randomUUID().toString()
        val now = currentIsoTimestamp()
        val payload = JSONObject().apply {
            put("id", recordId)
            put("reporter_id", reporterId.ifBlank { "visitor" })
            put("reporter_name", reporterName.ifBlank { "مستخدم" })
            put("target_user_id", targetMessage.senderId)
            put("blocked_user_id", if (isBlock) targetMessage.senderId else "")
            put("target_name", targetMessage.senderName)
            put("target_id", targetMessage.senderId.ifBlank { targetMessage.id })
            put("message_id", targetMessage.id)
            put("message_content", targetMessage.content.take(300))
            put("action_type", if (isBlock) "block" else "report")
            put("type", if (isBlock) "block" else "report")
            put("is_blocked", isBlock)
            put("reason", reason.ifBlank { if (isBlock) "حظر مستخدم من الدردشة المباشرة" else "إبلاغ عن رسالة في الدردشة المباشرة" })
            put("status", "pending")
            put("created_at", now)
        }

        val res = SupabaseClient.executeRest(
            method = "POST",
            table = "blocks_reports",
            query = "on_conflict=id",
            jsonBody = payload.toString(),
            headers = buildLiveChatHeaders("resolution=merge-duplicates,return=representation")
        )

        res.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { err ->
                Result.failure(Exception(err.message ?: humanizeNetworkError(err), err))
            }
        )
    }

    /**
     * حذف رسالة من الدردشة المباشرة بواسطة الإدارة.
     */
    suspend fun deleteMessageAdmin(messageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val encoded = runCatching { URLEncoder.encode(messageId, "UTF-8") }.getOrDefault(messageId)
        val res = SupabaseClient.executeRest(
            method = "DELETE",
            table = "public_chat_messages",
            query = "id=eq.$encoded",
            headers = buildLiveChatHeaders("return=representation")
        )
        res.fold(
            onSuccess = {
                _messages.value = _messages.value.filterNot { it.id == messageId }
                Result.success(Unit)
            },
            onFailure = { err ->
                Result.failure(Exception(err.message ?: humanizeNetworkError(err), err))
            }
        )
    }

    private fun parseSingleMessageFromResponse(rawBody: String): LiveChatMessage? {
        val trimmed = rawBody.trim()
        return runCatching {
            when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    if (arr.length() > 0) parseLiveChatMessageFromJson(arr.getJSONObject(0)) else null
                }
                trimmed.startsWith("{") -> parseLiveChatMessageFromJson(JSONObject(trimmed))
                else -> null
            }
        }.getOrNull()
    }

    private fun humanizeNetworkError(err: Throwable): String {
        val msg = err.message.orEmpty()
        return when {
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("UnknownHostException", ignoreCase = true) ||
                msg.contains("No address associated", ignoreCase = true) ->
                "لا يوجد اتصال بالإنترنت حالياً، يرجى التحقق من الشبكة والمحاولة مرة أخرى"
            msg.contains("timeout", ignoreCase = true) ||
                msg.contains("SocketTimeout", ignoreCase = true) ->
                "استغرق الاتصال بالخادم وقتاً أطول من المعتاد، يرجى المحاولة مجدداً"
            msg.isNotBlank() -> msg
            else -> "تعذر الاتصال بالدردشة المباشرة، يرجى المحاولة مرة أخرى"
        }
    }
}
