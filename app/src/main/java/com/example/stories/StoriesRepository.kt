package com.example.stories

import android.content.Context
import android.net.Uri
import com.example.media.MediaManager
import com.example.media.UploadedMedia
import com.example.model.StoryItem
import com.example.model.currentIsoTimestamp
import com.example.model.parseIsoToMillis
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * مستودع نظام القصص والحالات لمدة 24 ساعة لتطبيق «خطابة مسيار».
 * يعمل بالكامل على Supabase PostgreSQL (جدول stories) وSupabase Storage عبر MediaManager.
 */
class StoriesRepository {
    companion object {
        private const val TABLE_STORIES = "stories"
        private const val TWENTY_FOUR_HOURS_MS = 24L * 60L * 60L * 1000L
    }

    private fun toIsoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    suspend fun publishStory(
        context: Context,
        ownerId: String,
        ownerName: String,
        text: String,
        mediaUri: Uri?,
        mimeType: String = "image/webp",
        country: String = "السعودية",
        city: String = "",
        userAvatar: String = ""
    ): Result<StoryItem> = withContext(Dispatchers.IO) {
        runCatching {
            val storyId = "story_${UUID.randomUUID()}"
            val uploaded: UploadedMedia? = if (mediaUri != null) {
                MediaManager.uploadStoryMedia(
                    context = context,
                    ownerId = ownerId,
                    storyId = storyId,
                    mediaUri = mediaUri,
                    mimeType = mimeType
                ).getOrThrow()
            } else {
                null
            }

            val uploadedUrl = uploaded?.downloadUrl.orEmpty()
            val storagePath = uploaded?.storagePath.orEmpty()
            val finalMime = uploaded?.mimeType.orEmpty()
            val sizeBytes = uploaded?.sizeBytes ?: 0L

            require(text.trim().isNotEmpty() || uploadedUrl.isNotEmpty()) {
                "يرجى كتابة نص الحالة أو إرفاق صورة"
            }
            if (uploadedUrl.isNotEmpty()) {
                require(MediaManager.isValidHttpsDownloadUrl(uploadedUrl)) {
                    "فشل الحصول على رابط HTTPS صالح لصورة القصة"
                }
            }

            val nowMs = System.currentTimeMillis()
            val expiresAtMs = nowMs + TWENTY_FOUR_HOURS_MS
            val nowIso = currentIsoTimestamp()
            val expiresIso = toIsoUtc(expiresAtMs)
            val mediaType = when {
                uploaded == null -> "text"
                finalMime.startsWith("video/") -> "video"
                else -> "image"
            }

            val payload = JSONObject()
                .put("id", storyId)
                .put("owner_id", ownerId)
                .put("user_name", ownerName.ifBlank { "عضو موثق" })
                .put("user_avatar", userAvatar)
                .put("country", country.ifBlank { "السعودية" })
                .put("city", city)
                .put("content", text.trim())
                .put("photo_url", uploadedUrl)
                .put("storage_path", storagePath)
                .put("expires_at", expiresIso)
                .put("views_count", 1)
                .put("created_at", nowIso)
                .toString()

            SupabaseClient.executeRest(
                method = "POST",
                table = TABLE_STORIES,
                query = "on_conflict=id",
                jsonBody = payload,
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()

            StoryItem(
                id = storyId,
                authorId = ownerId,
                authorName = ownerName.ifBlank { "عضو موثق" },
                authorAvatar = userAvatar,
                text = text.trim(),
                photoUrl = uploadedUrl,
                mediaUrl = uploadedUrl,
                storagePath = storagePath,
                mediaType = mediaType,
                mimeType = finalMime,
                sizeBytes = sizeBytes,
                country = country.ifBlank { "السعودية" },
                viewsCount = 1,
                createdAt = nowIso,
                expiresAtMillis = expiresAtMs
            )
        }
    }

    suspend fun deleteStory(
        context: Context,
        storyId: String,
        storagePathOrUrl: String? = null,
        referencedPathsInUse: Set<String> = emptySet()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(storyId, "UTF-8")
            var targetStoragePath = MediaManager.resolveStoragePath(storagePathOrUrl)
            if (targetStoragePath.isBlank()) {
                val res = SupabaseClient.executeRest(
                    method = "GET",
                    table = TABLE_STORIES,
                    query = "id=eq.$encodedId&select=storage_path,photo_url&limit=1"
                ).getOrNull()?.trim()
                if (!res.isNullOrBlank()) {
                    val arr = JSONArray(res)
                    val obj = arr.optJSONObject(0)
                    if (obj != null) {
                        targetStoragePath = obj.optString("storage_path").ifBlank {
                            MediaManager.extractStoragePathFromDownloadUrl(obj.optString("photo_url"))
                        }
                    }
                }
            }

            SupabaseClient.executeRest(
                method = "DELETE",
                table = TABLE_STORIES,
                query = "id=eq.$encodedId"
            ).getOrThrow()

            if (targetStoragePath.isNotBlank()) {
                runCatching {
                    MediaManager.deleteMedia(
                        context = context,
                        storagePathOrUrl = targetStoragePath,
                        referencedPathsInUse = referencedPathsInUse
                    )
                }
            }
            Unit
        }
    }

    suspend fun recordView(storyId: String, viewerId: String, ownerId: String, nextViewsCount: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (viewerId == ownerId || viewerId.isBlank()) return@runCatching
                val encodedId = URLEncoder.encode(storyId, "UTF-8")
                val payload = JSONObject()
                    .put("views_count", nextViewsCount.coerceAtLeast(1))
                    .toString()
                SupabaseClient.executeRest(
                    method = "PATCH",
                    table = TABLE_STORIES,
                    query = "id=eq.$encodedId",
                    jsonBody = payload
                ).getOrThrow()
                Unit
            }
        }

    suspend fun cleanupExpiredOwnStories(
        ownerId: String,
        context: Context? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val encodedOwner = URLEncoder.encode(ownerId, "UTF-8")
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_STORIES,
                query = "owner_id=eq.$encodedOwner&select=id,storage_path,photo_url,expires_at"
            ).getOrThrow().trim()
            if (body.isEmpty()) return@runCatching 0
            val arr = JSONArray(body)
            var deletedCount = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                val expiresAtMs = parseIsoToMillis(obj.optString("expires_at"))
                if (expiresAtMs in 1..nowMs) {
                    val path = obj.optString("storage_path").ifBlank {
                        MediaManager.extractStoragePathFromDownloadUrl(obj.optString("photo_url"))
                    }
                    val encId = URLEncoder.encode(id, "UTF-8")
                    SupabaseClient.executeRest(
                        method = "DELETE",
                        table = TABLE_STORIES,
                        query = "id=eq.$encId"
                    ).getOrThrow()
                    if (context != null && path.isNotBlank()) {
                        runCatching { MediaManager.deleteMedia(context, path) }
                    }
                    deletedCount++
                }
            }
            deletedCount
        }
    }
}
