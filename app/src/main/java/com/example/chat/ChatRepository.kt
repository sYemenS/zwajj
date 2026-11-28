package com.example.chat

import android.content.Context
import android.net.Uri
import com.example.media.MediaManager
import com.example.model.currentIsoTimestamp
import com.example.model.parseIsoToMillis
import com.example.safety.SafetyRepository
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

/**
 * مستودع المراسلات الموحد لتطبيق «خطابة مسيار».
 * يعمل بالكامل على Supabase PostgreSQL (جدولي conversations و messages)
 * وSupabase Storage عبر MediaManager مع فحص الحظر عبر SafetyRepository.
 */
data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val receiverId: String,
    val text: String,
    val type: String = "text", // "text" | "image" | "audio"
    val mediaUrl: String = "",
    val storagePath: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val isRead: Boolean = false,
    val createdAtMs: Long = 0L
)

class ChatRepository(
    private val context: Context,
    private val safetyRepository: SafetyRepository = SafetyRepository()
) {
    companion object {
        private const val TABLE_CONVERSATIONS = "conversations"
        private const val TABLE_MESSAGES = "messages"
        private const val PREFS_NAME = "khataba_chat_cache"

        /**
         * بناء معرف الغرفة الحتمي الموحد (مرتب أبجدياً).
         */
        fun buildConversationId(uid1: String, uid2: String, listingId: String? = null): String {
            val sorted = listOf(uid1, uid2).sorted()
            return if (!listingId.isNullOrBlank()) {
                "${listingId}_${sorted[0]}_${sorted[1]}"
            } else {
                "${sorted[0]}_${sorted[1]}"
            }
        }
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    suspend fun fetchMessages(conversationId: String): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val encConvId = URLEncoder.encode(conversationId, "UTF-8")
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_MESSAGES,
                query = "conversation_id=eq.$encConvId&select=*&order=created_at.asc"
            ).getOrThrow().trim()

            val messages = mutableListOf<ChatMessage>()
            if (body.isNotEmpty()) {
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawText = obj.optString("text", "")
                    val rawMediaUrl = obj.optString("media_url", "")
                    val createdIso = obj.optString("created_at", obj.optString("timestamp", ""))
                    messages.add(
                        ChatMessage(
                            id = obj.optString("id"),
                            conversationId = obj.optString("conversation_id", conversationId),
                            senderId = obj.optString("sender_id"),
                            receiverId = obj.optString("recipient_id"),
                            text = rawText.ifBlank { rawMediaUrl },
                            type = if (rawMediaUrl.isNotBlank()) "image" else "text",
                            mediaUrl = rawMediaUrl,
                            storagePath = obj.optString("storage_path"),
                            isRead = obj.optBoolean("is_read", false),
                            createdAtMs = parseIsoToMillis(createdIso)
                        )
                    )
                }
            }
            saveCachedMessages(conversationId, messages)
            messages
        }
    }

    suspend fun sendTextMessage(
        senderId: String,
        senderName: String,
        receiverId: String,
        receiverName: String,
        text: String,
        listingId: String? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanText = text.trim()
            require(cleanText.isNotEmpty()) { "لا يمكن إرسال رسالة فارغة" }
            ensureNotBlocked(senderId, receiverId)

            val conversationId = buildConversationId(senderId, receiverId, listingId)
            val messageId = UUID.randomUUID().toString()
            persistMessage(
                conversationId = conversationId,
                messageId = messageId,
                senderId = senderId,
                receiverId = receiverId,
                content = cleanText,
                type = "text"
            )
        }
    }

    suspend fun sendMediaMessage(
        senderId: String,
        senderName: String,
        receiverId: String,
        receiverName: String,
        mediaUri: Uri,
        mimeType: String,
        listingId: String? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            ensureNotBlocked(senderId, receiverId)
            val conversationId = buildConversationId(senderId, receiverId, listingId)
            val messageId = UUID.randomUUID().toString()

            val uploaded = MediaManager.uploadChatMedia(
                context = context,
                conversationId = conversationId,
                senderUid = senderId,
                messageId = messageId,
                mediaUri = mediaUri,
                mimeType = mimeType,
                receiverUid = receiverId
            ).getOrThrow()

            require(MediaManager.isValidHttpsDownloadUrl(uploaded.downloadUrl)) {
                "تعذر الحصول على رابط HTTPS صالح لملف المحادثة"
            }

            val mediaType = if (mimeType.startsWith("audio/")) "audio" else "image"
            persistMessage(
                conversationId = conversationId,
                messageId = messageId,
                senderId = senderId,
                receiverId = receiverId,
                content = uploaded.downloadUrl,
                type = mediaType,
                mediaUrl = uploaded.downloadUrl,
                storagePath = uploaded.storagePath,
                mimeType = uploaded.mimeType,
                sizeBytes = uploaded.sizeBytes
            )
        }
    }

    private suspend fun ensureNotBlocked(senderId: String, receiverId: String) {
        val blocked = safetyRepository.isBlockedBetween(senderId, receiverId).getOrDefault(false)
        require(!blocked) { "تعذر الإرسال لوجود حظر بين الحسابين" }
    }

    private suspend fun persistMessage(
        conversationId: String,
        messageId: String,
        senderId: String,
        receiverId: String,
        content: String,
        type: String,
        mediaUrl: String = "",
        storagePath: String = "",
        mimeType: String = "",
        sizeBytes: Long = 0L
    ): ChatMessage {
        val nowIso = currentIsoTimestamp()
        val nowMs = System.currentTimeMillis()
        val preview = when (type) {
            "image" -> "📸 صورة مرفقة"
            "audio" -> "🎤 رسالة صوتية"
            else -> content
        }

        val convPayload = JSONObject()
            .put("id", conversationId)
            .put("participant1_id", senderId)
            .put("participant2_id", receiverId)
            .put("last_message", preview)
            .put("last_message_time", nowIso)
            .put("unread_count", 1)
            .put("created_at", nowIso)
            .put("updated_at", nowIso)
            .toString()

        SupabaseClient.executeRest(
            method = "POST",
            table = TABLE_CONVERSATIONS,
            query = "on_conflict=id",
            jsonBody = convPayload,
            headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
        ).getOrThrow()

        val msgPayload = JSONObject()
            .put("id", messageId)
            .put("conversation_id", conversationId)
            .put("sender_id", senderId)
            .put("recipient_id", receiverId)
            .put("text", content)
            .put("media_url", mediaUrl)
            .put("storage_path", storagePath)
            .put("timestamp", nowIso)
            .put("is_read", false)
            .put("created_at", nowIso)
            .toString()

        SupabaseClient.executeRest(
            method = "POST",
            table = TABLE_MESSAGES,
            query = "on_conflict=id",
            jsonBody = msgPayload,
            headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
        ).getOrThrow()

        return ChatMessage(
            id = messageId,
            conversationId = conversationId,
            senderId = senderId,
            receiverId = receiverId,
            text = content,
            type = type,
            mediaUrl = mediaUrl,
            storagePath = storagePath,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            isRead = false,
            createdAtMs = nowMs
        )
    }

    private fun saveCachedMessages(conversationId: String, messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(100).forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("conversationId", m.conversationId)
                    put("senderId", m.senderId)
                    put("receiverId", m.receiverId)
                    put("text", m.text)
                    put("type", m.type)
                    put("mediaUrl", m.mediaUrl)
                    put("storagePath", m.storagePath)
                    put("mimeType", m.mimeType)
                    put("sizeBytes", m.sizeBytes)
                    put("isRead", m.isRead)
                    put("createdAtMs", m.createdAtMs)
                }
            )
        }
        prefs.edit().putString("conv_$conversationId", arr.toString()).apply()
    }

    fun loadCachedMessages(conversationId: String): List<ChatMessage> {
        val raw = prefs.getString("conv_$conversationId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                ChatMessage(
                    id = obj.optString("id"),
                    conversationId = obj.optString("conversationId", conversationId),
                    senderId = obj.optString("senderId"),
                    receiverId = obj.optString("receiverId"),
                    text = obj.optString("text"),
                    type = obj.optString("type", "text"),
                    mediaUrl = obj.optString("mediaUrl", ""),
                    storagePath = obj.optString("storagePath", ""),
                    mimeType = obj.optString("mimeType", ""),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    isRead = obj.optBoolean("isRead", false),
                    createdAtMs = obj.optLong("createdAtMs", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }
}
