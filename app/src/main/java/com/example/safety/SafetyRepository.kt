package com.example.safety

import com.example.model.currentIsoTimestamp
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

/**
 * وحدة البلاغات والحظر الفعلي لتطبيق «خطابة مسيار».
 * تعمل بالكامل عبر Supabase PostgreSQL (جدولي blocks و reports).
 */
class SafetyRepository {
    companion object {
        private const val TABLE_BLOCKS = "blocks"
        private const val TABLE_REPORTS = "reports"
    }

    suspend fun blockUser(blockerId: String, blockedId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(blockerId != blockedId) { "لا يمكنك حظر حسابك الشخصي" }
                val payload = JSONObject()
                    .put("blocker_id", blockerId)
                    .put("blocked_id", blockedId)
                    .put("created_at", currentIsoTimestamp())
                    .toString()
                SupabaseClient.executeRest(
                    method = "POST",
                    table = TABLE_BLOCKS,
                    query = "on_conflict=blocker_id,blocked_id",
                    jsonBody = payload,
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                ).getOrThrow()
                Unit
            }
        }

    suspend fun unblockUser(blockerId: String, blockedId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encBlocker = URLEncoder.encode(blockerId, "UTF-8")
                val encBlocked = URLEncoder.encode(blockedId, "UTF-8")
                SupabaseClient.executeRest(
                    method = "DELETE",
                    table = TABLE_BLOCKS,
                    query = "blocker_id=eq.$encBlocker&blocked_id=eq.$encBlocked"
                ).getOrThrow()
                Unit
            }
        }

    suspend fun fetchAllBlockedUserIds(currentUserId: String): Result<Set<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encUser = URLEncoder.encode(currentUserId, "UTF-8")
                val body = SupabaseClient.executeRest(
                    method = "GET",
                    table = TABLE_BLOCKS,
                    query = "or=(blocker_id.eq.$encUser,blocked_id.eq.$encUser)&select=blocker_id,blocked_id"
                ).getOrThrow().trim()
                if (body.isEmpty()) return@runCatching emptySet()

                val arr = JSONArray(body)
                val set = mutableSetOf<String>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val blocker = obj.optString("blocker_id").trim()
                    val blocked = obj.optString("blocked_id").trim()
                    if (blocker == currentUserId && blocked.isNotBlank()) set.add(blocked)
                    if (blocked == currentUserId && blocker.isNotBlank()) set.add(blocker)
                }
                set
            }
        }

    suspend fun isBlockedBetween(uid1: String, uid2: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val e1 = URLEncoder.encode(uid1, "UTF-8")
                val e2 = URLEncoder.encode(uid2, "UTF-8")
                val body = SupabaseClient.executeRest(
                    method = "GET",
                    table = TABLE_BLOCKS,
                    query = "or=(and(blocker_id.eq.$e1,blocked_id.eq.$e2),and(blocker_id.eq.$e2,blocked_id.eq.$e1))&select=blocker_id&limit=1"
                ).getOrThrow().trim()
                body.isNotEmpty() && JSONArray(body).length() > 0
            }
        }

    suspend fun submitReport(
        reporterId: String,
        targetId: String,
        targetType: String = "profile",
        reason: String,
        details: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val reportId = "rep_${UUID.randomUUID()}"
            val payload = JSONObject()
                .put("id", reportId)
                .put("reporter_id", reporterId)
                .put("reported_id", targetId)
                .put("reason", reason.trim())
                .put("details", details.trim().ifBlank { targetType })
                .put("status", "pending")
                .put("created_at", currentIsoTimestamp())
                .toString()
            SupabaseClient.executeRest(
                method = "POST",
                table = TABLE_REPORTS,
                query = "on_conflict=id",
                jsonBody = payload,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()
            reportId
        }
    }
}
