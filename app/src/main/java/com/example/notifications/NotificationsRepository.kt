package com.example.notifications

import com.example.model.currentIsoTimestamp
import com.example.model.parseIsoToMillis
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

/**
 * مستودع نظام الإشعارات الحية لتطبيق «خطابة مسيار».
 * يعمل بالكامل على جدول notifications في Supabase PostgreSQL.
 */
data class NotificationItem(
    val id: String,
    val userId: String,
    val senderId: String = "",
    val type: String, // "message" | "follow" | "favorite" | "profile_approved" | "request"
    val title: String,
    val body: String,
    val targetId: String = "",
    val isRead: Boolean = false,
    val createdAtMs: Long = 0L
)

class NotificationsRepository {
    companion object {
        private const val TABLE_NOTIFICATIONS = "notifications"
    }

    suspend fun fetchNotifications(
        userId: String,
        blockedUserIds: Set<String> = emptySet()
    ): Result<List<NotificationItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(userId, "UTF-8")
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_NOTIFICATIONS,
                query = "user_id=eq.$encUser&select=*&order=created_at.desc"
            ).getOrThrow().trim()
            if (body.isEmpty()) return@runCatching emptyList()

            val arr = JSONArray(body)
            val items = mutableListOf<NotificationItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val senderId = obj.optString("sender_id", "")
                if (senderId.isNotBlank() && senderId in blockedUserIds) continue
                items.add(
                    NotificationItem(
                        id = obj.optString("id"),
                        userId = obj.optString("user_id", userId),
                        senderId = senderId,
                        type = obj.optString("type", "message"),
                        title = obj.optString("title", ""),
                        body = obj.optString("body", ""),
                        targetId = obj.optString("target_id", ""),
                        isRead = obj.optBoolean("is_read", false),
                        createdAtMs = parseIsoToMillis(obj.optString("created_at", ""))
                    )
                )
            }
            items.sortedByDescending { it.createdAtMs }
        }
    }

    suspend fun createNotification(
        targetUserId: String,
        senderId: String,
        type: String,
        title: String,
        body: String,
        targetId: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = "notif_${UUID.randomUUID()}"
            val payload = JSONObject()
                .put("id", id)
                .put("user_id", targetUserId)
                .put("type", type)
                .put("title", title)
                .put("body", body)
                .put("is_read", false)
                .put("created_at", currentIsoTimestamp())
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = TABLE_NOTIFICATIONS,
                query = "on_conflict=id",
                jsonBody = payload,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()
            id
        }
    }

    suspend fun markAsRead(notificationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encId = URLEncoder.encode(notificationId, "UTF-8")
            SupabaseClient.executeRest(
                method = "PATCH",
                table = TABLE_NOTIFICATIONS,
                query = "id=eq.$encId",
                jsonBody = JSONObject().put("is_read", true).toString()
            ).getOrThrow()
            Unit
        }
    }

    suspend fun markAllAsRead(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(userId, "UTF-8")
            SupabaseClient.executeRest(
                method = "PATCH",
                table = TABLE_NOTIFICATIONS,
                query = "user_id=eq.$encUser&is_read=eq.false",
                jsonBody = JSONObject().put("is_read", true).toString()
            ).getOrThrow()
            Unit
        }
    }

    fun countUnread(items: List<NotificationItem>): Int = items.count { !it.isRead }
}
