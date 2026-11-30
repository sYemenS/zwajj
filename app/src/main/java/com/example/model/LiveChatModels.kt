package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * جلسة الدخول السريع للزائر في قسم الدردشة المباشرة.
 */
data class QuickGuestSession(
    val userId: String,
    val displayName: String,
    val createdAt: String = currentIsoTimestamp()
)

/**
 * نموذج رسالة في غرفة الدردشة المباشرة (`public_chat_messages`).
 */
data class LiveChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderRole: String = "member",
    val senderAvatar: String = "",
    val senderGender: String = "",
    val senderCountry: String = "",
    val content: String = "",
    val imageUrl: String = "",
    val replyToId: String = "",
    val replyToSender: String = "",
    val replyToText: String = "",
    val createdAt: String = currentIsoTimestamp(),
    val isPending: Boolean = false
) {
    val normalizedRole: String
        get() = when (senderRole.trim().lowercase(Locale.ROOT)) {
            "admin", "إدارة", "الإدارة" -> "admin"
            "matchmaker", "خطابة", "خطابه" -> "matchmaker"
            else -> "member"
        }

    val roleArabicLabel: String
        get() = when (normalizedRole) {
            "admin" -> "إدارة"
            "matchmaker" -> "خطابة"
            else -> "عضو"
        }

    val avatarInitial: String
        get() = senderName.trim().firstOrNull()?.toString()?.uppercase(Locale.ROOT) ?: "ع"

    val hasReply: Boolean
        get() = replyToId.isNotBlank() || replyToText.isNotBlank() || replyToSender.isNotBlank()

    val hasImage: Boolean
        get() = imageUrl.isNotBlank()
}

const val LIVE_CHAT_LINK_FORBIDDEN_MESSAGE =
    "ممنوع إرسال الروابط في الدردشة المباشرة؛ يُسمح بالحروف والأرقام والإيموجي فقط"

private val FORBIDDEN_LINK_TOKENS = listOf(
    "http://",
    "https://",
    "www.",
    ".com",
    ".net",
    ".org",
    ".io",
    ".me",
    ".sa",
    ".co",
    "wa.me",
    "t.me",
    "youtu.be",
    "bit.ly"
)

/**
 * يتحقق مما إذا كانت الرسالة تحتوي على أي رابط أو نطاق محظور في الدردشة المباشرة.
 */
fun containsForbiddenLiveChatLink(text: String): Boolean {
    val normalized = text.trim().lowercase(Locale.ROOT)
    if (normalized.isEmpty()) return false
    return FORBIDDEN_LINK_TOKENS.any { token -> normalized.contains(token) }
}

fun parseLiveChatMessageFromJson(obj: JSONObject): LiveChatMessage? {
    val rawId = obj.opt("id")
    val id = if (rawId == null || rawId == JSONObject.NULL) "" else rawId.toString().trim()
    if (id.isBlank()) return null

    val senderId = firstNonBlank(
        optCleanString(obj, "sender_id"),
        optCleanString(obj, "user_id"),
        optCleanString(obj, "author_id"),
        optCleanString(obj, "owner_id")
    )
    val senderName = firstNonBlank(
        optCleanString(obj, "sender_name"),
        optCleanString(obj, "user_name"),
        optCleanString(obj, "author_name"),
        optCleanString(obj, "display_name"),
        optCleanString(obj, "name")
    ).ifBlank { "عضو" }

    val senderRole = firstNonBlank(
        optCleanString(obj, "sender_role"),
        optCleanString(obj, "role"),
        optCleanString(obj, "user_role")
    ).ifBlank { "member" }

    val senderAvatar = firstNonBlank(
        optCleanString(obj, "sender_avatar"),
        optCleanString(obj, "avatar_url"),
        optCleanString(obj, "user_avatar"),
        optCleanString(obj, "avatar")
    )

    val senderGender = firstNonBlank(
        optCleanString(obj, "sender_gender"),
        optCleanString(obj, "gender")
    )

    val senderCountry = firstNonBlank(
        optCleanString(obj, "sender_country"),
        optCleanString(obj, "country")
    )

    val content = firstNonBlank(
        optCleanString(obj, "text"),
        optCleanString(obj, "content"),
        optCleanString(obj, "message"),
        optCleanString(obj, "body")
    )

    val imageUrl = firstNonBlank(
        optCleanString(obj, "image_url"),
        optCleanString(obj, "photo_url"),
        optCleanString(obj, "media_url"),
        optCleanString(obj, "attachment_url")
    )

    val replyToId = firstNonBlank(
        optCleanString(obj, "reply_to_id"),
        optCleanString(obj, "reply_message_id"),
        optCleanString(obj, "parent_id")
    )

    val replyToSender = firstNonBlank(
        optCleanString(obj, "reply_to_sender"),
        optCleanString(obj, "reply_sender_name"),
        optCleanString(obj, "reply_to_name")
    )

    val replyToText = firstNonBlank(
        optCleanString(obj, "reply_to_text"),
        optCleanString(obj, "reply_content"),
        optCleanString(obj, "reply_preview")
    )

    val createdAt = firstNonBlank(
        optCleanString(obj, "created_at"),
        optCleanString(obj, "timestamp")
    ).ifBlank { currentIsoTimestamp() }

    if (content.isBlank() && imageUrl.isBlank()) return null

    return LiveChatMessage(
        id = id,
        senderId = senderId,
        senderName = senderName,
        senderRole = senderRole,
        senderAvatar = senderAvatar,
        senderGender = senderGender,
        senderCountry = senderCountry,
        content = content,
        imageUrl = imageUrl,
        replyToId = replyToId,
        replyToSender = replyToSender,
        replyToText = replyToText,
        createdAt = createdAt,
        isPending = false
    )
}

fun parseLiveChatMessagesArray(rawJson: String): List<LiveChatMessage> {
    val trimmed = rawJson.trim()
    if (trimmed.isBlank() || !trimmed.startsWith("[")) return emptyList()
    return runCatching {
        val arr = JSONArray(trimmed)
        val result = ArrayList<LiveChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseLiveChatMessageFromJson(obj)?.let { result.add(it) }
        }
        result
    }.getOrDefault(emptyList())
}

fun formatLiveChatShortTime(isoTimestamp: String): String {
    if (isoTimestamp.isBlank()) return ""
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )
    var parsedDate: Date? = null
    for (pattern in patterns) {
        try {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            parsedDate = sdf.parse(isoTimestamp)
            if (parsedDate != null) break
        } catch (_: Exception) {
        }
    }
    val date = parsedDate ?: return ""
    val outFmt = SimpleDateFormat("hh:mm a", Locale("ar"))
    return outFmt.format(date)
}

private fun optCleanString(obj: JSONObject, key: String): String {
    if (!obj.has(key) || obj.isNull(key)) return ""
    val v = obj.opt(key) ?: return ""
    if (v == JSONObject.NULL) return ""
    return v.toString().trim()
}

private fun firstNonBlank(vararg values: String?): String {
    for (v in values) {
        val clean = v?.trim().orEmpty()
        if (clean.isNotBlank() && !clean.equals("null", ignoreCase = true)) {
            return clean
        }
    }
    return ""
}
