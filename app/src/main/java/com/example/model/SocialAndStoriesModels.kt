package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Keep
@IgnoreExtraProperties
data class StoryItem(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorRole: String = "member", // "member" | "matchmaker" | "admin"
    val authorAvatar: String = "",
    val linkedProfileId: String = "",
    val text: String = "",
    val photoUrl: String = "",
    val mediaUrl: String = "",
    val storagePath: String = "",
    val mediaType: String = "image",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val country: String = "السعودية",
    val viewsCount: Int = 1,
    val viewers: List<String> = emptyList(),
    val createdAt: String = "",
    val expiresAtMillis: Long = 0L
) {
    fun resolvedPhotoUrl(): String {
        return photoUrl.trim().ifBlank { mediaUrl.trim() }
    }

    fun resolvedStoragePath(): String {
        if (storagePath.isNotBlank()) return storagePath.trim()
        return com.example.media.MediaManager.extractStoragePathFromDownloadUrl(resolvedPhotoUrl())
    }

    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (expiresAtMillis > 0L) {
            return nowMillis > expiresAtMillis
        }
        val createdMillis = parseIsoToMillis(createdAt)
        return if (createdMillis > 0L) {
            (nowMillis - createdMillis) > 24L * 60L * 60L * 1000L
        } else {
            false
        }
    }

    fun remainingHoursText(nowMillis: Long = System.currentTimeMillis()): String {
        val createdMillis = parseIsoToMillis(createdAt).takeIf { it > 0L } ?: nowMillis
        val elapsedHours = ((nowMillis - createdMillis) / (1000L * 60L * 60L)).coerceAtLeast(0L)
        return when {
            elapsedHours == 0L -> "الآن"
            elapsedHours < 24L -> "منذ ${elapsedHours}س"
            else -> "تنتهي قريباً"
        }
    }

    fun toJsonMap(): Map<String, Any> {
        val nowIso = currentIsoTimestamp()
        val exp = if (expiresAtMillis > 0L) expiresAtMillis else (System.currentTimeMillis() + 24L * 60L * 60L * 1000L)
        val cleanHttpsPhoto = resolvedPhotoUrl().takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }.orEmpty()
        val cleanAuthorAvatar = authorAvatar.trim().takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }.orEmpty()
        val effectiveStoragePath = resolvedStoragePath()
        return mapOf(
            "id" to id,
            "ownerId" to authorId,
            "ownerName" to authorName,
            "authorId" to authorId,
            "authorName" to authorName,
            "authorRole" to authorRole,
            "authorAvatar" to cleanAuthorAvatar,
            "linkedProfileId" to linkedProfileId,
            "text" to text,
            "photoUrl" to cleanHttpsPhoto,
            "mediaUrl" to cleanHttpsPhoto,
            "storagePath" to effectiveStoragePath,
            "mediaType" to if (cleanHttpsPhoto.isNotBlank()) mediaType.ifBlank { "image" } else "text",
            "mimeType" to mimeType.ifBlank { if (cleanHttpsPhoto.isNotBlank()) "image/webp" else "" },
            "sizeBytes" to sizeBytes,
            "privacy" to "public",
            "viewers" to viewers,
            "country" to country,
            "viewsCount" to viewsCount.coerceAtLeast(viewers.size.coerceAtLeast(1)),
            "createdAt" to createdAt.ifBlank { nowIso },
            "expiresAtMillis" to exp
        )
    }

    fun toJsonObject(): JSONObject {
        val map = toJsonMap()
        val viewersArray = JSONArray()
        for (v in viewers) {
            if (v.isNotBlank()) viewersArray.put(v)
        }
        return JSONObject()
            .put("id", map["id"])
            .put("ownerId", map["ownerId"])
            .put("ownerName", map["ownerName"])
            .put("authorId", map["authorId"])
            .put("authorName", map["authorName"])
            .put("authorRole", map["authorRole"])
            .put("authorAvatar", map["authorAvatar"])
            .put("linkedProfileId", map["linkedProfileId"])
            .put("text", map["text"])
            .put("photoUrl", map["photoUrl"])
            .put("mediaUrl", map["mediaUrl"])
            .put("storagePath", map["storagePath"])
            .put("mediaType", map["mediaType"])
            .put("mimeType", map["mimeType"])
            .put("sizeBytes", map["sizeBytes"])
            .put("privacy", map["privacy"])
            .put("viewers", viewersArray)
            .put("country", map["country"])
            .put("viewsCount", map["viewsCount"])
            .put("createdAt", map["createdAt"])
            .put("expiresAtMillis", map["expiresAtMillis"])
    }

    fun toFirestoreMap(): Map<String, Any> {
        val base = toJsonMap().toMutableMap()
        val exp = (base["expiresAtMillis"] as? Long) ?: (System.currentTimeMillis() + 24L * 60L * 60L * 1000L)
        base["expiresAt"] = com.google.firebase.Timestamp(Date(exp))
        return base
    }
}

@Keep
data class AppNotificationItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestamp: String,
    val type: String, // "message" | "story" | "matchmaker" | "profile"
    val targetId: String = "",
    val isUnread: Boolean = false
)

fun parseIsoToMillis(iso: String): Long {
    val trimmed = iso.trim()
    if (trimmed.isEmpty()) return 0L
    val asLong = trimmed.toLongOrNull()
    if (asLong != null && asLong > 1_000_000_000L) {
        return if (asLong <= 9_999_999_999L) asLong * 1000L else asLong
    }
    // تطبيع صيغ PostgreSQL/Supabase مثل 2026-11-28T12:34:56.123456+00:00 أو 2026-11-28 12:34:56+00
    var normalized = trimmed.replace(' ', 'T')
    normalized = normalized.replace(Regex("\\.(\\d{3})\\d+"), ".$1")
    normalized = normalized.replace(Regex("([+-]\\d{2}):(\\d{2})$"), "$1$2")
    normalized = normalized.replace(Regex("([+-]\\d{2})$"), "$100")

    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS",
        "yyyy-MM-dd'T'HH:mm:ss"
    )
    for (p in patterns) {
        try {
            val sdf = SimpleDateFormat(p, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed: Date? = sdf.parse(normalized)
            if (parsed != null) return parsed.time
        } catch (_: Exception) {}
    }
    return 0L
}
