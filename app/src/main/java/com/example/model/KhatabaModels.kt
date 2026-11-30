package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

fun currentIsoTimestamp(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date())
}

fun generateSixDigitProfileId(): String {
    val last4 = (System.currentTimeMillis() % 10000).toString().padStart(4, '0')
    val rand2 = Random.nextInt(10, 100).toString()
    return "$last4$rand2"
}

@Keep
@IgnoreExtraProperties
data class MarriageProfile(
    val id: String = "",
    val name: String = "",
    val age: Int = 28,
    val height: Int = 165,
    val weight: Int = 65,
    val marriageType: String = "زواج مسيار شرعي",
    val country: String = "السعودية",
    val region: String = "الرياض",
    val city: String = "الرياض",
    val maritalStatus: String = "مطلق / مطلقة",
    val bio: String = "",
    val photoUrl: String = "",
    val photoVisible: Boolean = true,
    val photoPrivacy: String = "public",
    val gender: String = "female",
    @get:PropertyName("isFemale") @PropertyName("isFemale")
    val isFemale: Boolean = true,
    @get:PropertyName("isVerified") @PropertyName("isVerified")
    val isVerified: Boolean = true,
    val role: String = "user",
    val status: String = "approved",
    val publisherType: String = "member",
    val ownerId: String = "",
    val ownerEmail: String = "",
    val whatsappCode: String = "+966",
    val whatsappNumber: String = "",
    val chatOnly: Boolean = false,
    val matchmakerName: String = "",
    val matchmakerUsername: String = "",
    val matchmakerPhone: String = "",
    val createdAt: String = "",
    val approvedAt: String = "",
    val publishedAt: String = "",
    val updatedAt: String = "",
    val image: String = "",
    val imageUrl: String = "",
    val photo: String = "",
    val avatar: String = "",
    val storagePath: String = "",
    val photoMimeType: String = "",
    val photoSizeBytes: Long = 0L
) {
    fun getSafeAvatarUrl(): String {
        val candidates = listOf(photoUrl, avatar, imageUrl, image, photo)
        for (raw in candidates) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower.startsWith("data:image/svg+xml")) continue
            if (lower.contains("images.unsplash.com")) continue
            if (lower.contains("saudi_woman_")) continue
            when {
                lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("data:image/") -> return trimmed
                trimmed.startsWith("/9j/") -> return "data:image/jpeg;base64,$trimmed"
                trimmed.startsWith("iVBOR") -> return "data:image/png;base64,$trimmed"
                trimmed.startsWith("UklGR") -> return "data:image/webp;base64,$trimmed"
                trimmed.contains("/") -> {
                    val resolved = com.example.media.MediaManager.buildPublicUrlFromStoragePath(trimmed)
                    if (resolved.isNotBlank()) return resolved
                }
            }
        }
        val cleanStorage = storagePath.trim()
        if (cleanStorage.isNotBlank()) {
            val resolved = com.example.media.MediaManager.buildPublicUrlFromStoragePath(cleanStorage)
            if (resolved.isNotBlank()) return resolved
        }
        return ""
    }

    fun resolvedStoragePath(): String {
        if (storagePath.isNotBlank()) return storagePath.trim()
        return com.example.media.MediaManager.extractStoragePathFromDownloadUrl(getSafeAvatarUrl())
    }

    val hasRealPhoto: Boolean
        get() = getSafeAvatarUrl().isNotBlank()

    val isPublicRealPhoto: Boolean
        get() = hasRealPhoto && photoVisible && photoPrivacy != "hidden"

    val isMatchmakerSupervised: Boolean
        get() = publisherType == "matchmaker" || role == "matchmaker" || matchmakerName.isNotBlank() || matchmakerUsername.isNotBlank()

    val effectiveFemale: Boolean
        get() = gender.equals("female", ignoreCase = true) || (gender.isBlank() && isFemale)

    val genderTitle: String
        get() = if (effectiveFemale) "عروس تطلب عريس" else "عريس يطلب عروس"

    val shortGenderBadge: String
        get() = if (effectiveFemale) "👰‍♀️ عروس" else "🤵‍♂️ عريس"

    fun resolveTargetWhatsappPhone(): String {
        val raw = when {
            isMatchmakerSupervised && matchmakerPhone.isNotBlank() -> matchmakerPhone
            whatsappNumber.isNotBlank() -> {
                val cleanCode = whatsappCode.replace(Regex("[^0-9]"), "").removePrefix("00")
                val cleanNum = whatsappNumber.replace(Regex("[^0-9]"), "").removePrefix("00").removePrefix("0")
                if (cleanNum.isBlank()) ""
                else if (cleanCode.isNotBlank() && cleanNum.startsWith(cleanCode)) cleanNum
                else "$cleanCode$cleanNum"
            }
            matchmakerPhone.isNotBlank() -> matchmakerPhone
            else -> ""
        }
        return raw.replace(Regex("[^0-9]"), "").removePrefix("00")
    }

    fun toFirestoreMap(): Map<String, Any> {
        val now = currentIsoTimestamp()
        val effectiveRegion = region.ifBlank { city.ifBlank { "الرياض" } }
        val effectiveCity = city.ifBlank { effectiveRegion }
        val cleanHttpsPhoto = photoUrl.trim().takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }.orEmpty()
        val effectiveStoragePath = resolvedStoragePath()
        return mapOf(
            "id" to id,
            "name" to name,
            "age" to age.coerceIn(18, 90),
            "height" to height.coerceIn(130, 220),
            "weight" to weight.coerceIn(35, 180),
            "marriageType" to marriageType,
            "country" to country.ifBlank { "السعودية" },
            "region" to effectiveRegion,
            "city" to effectiveCity,
            "maritalStatus" to maritalStatus,
            "bio" to bio,
            "photoUrl" to cleanHttpsPhoto,
            "avatar" to cleanHttpsPhoto,
            "storagePath" to effectiveStoragePath,
            "photoMimeType" to photoMimeType.ifBlank { if (cleanHttpsPhoto.isNotBlank()) "image/webp" else "" },
            "photoSizeBytes" to photoSizeBytes,
            "photoVisible" to photoVisible,
            "photoPrivacy" to photoPrivacy,
            "gender" to if (effectiveFemale) "female" else "male",
            "isFemale" to effectiveFemale,
            "isVerified" to isVerified,
            "role" to role,
            "status" to status,
            "publisherType" to publisherType,
            "ownerId" to ownerId,
            "ownerEmail" to ownerEmail.lowercase(Locale.ROOT),
            "whatsappCode" to whatsappCode,
            "whatsappNumber" to whatsappNumber,
            "chatOnly" to chatOnly,
            "matchmakerName" to matchmakerName,
            "matchmakerUsername" to matchmakerUsername.trim().lowercase(Locale.ROOT).removePrefix("@"),
            "matchmakerPhone" to matchmakerPhone,
            "createdAt" to createdAt.ifBlank { now },
            "approvedAt" to approvedAt.ifBlank { now },
            "publishedAt" to publishedAt.ifBlank { now },
            "updatedAt" to now
        )
    }
}

val compareProfilesByTrendAndPhoto = Comparator<MarriageProfile> { a, b ->
    val aTime = parseIsoToMillis(a.updatedAt).takeIf { it > 0L } ?: parseIsoToMillis(a.createdAt)
    val bTime = parseIsoToMillis(b.updatedAt).takeIf { it > 0L } ?: parseIsoToMillis(b.createdAt)
    val timeCompare = bTime.compareTo(aTime)
    if (timeCompare != 0) {
        timeCompare
    } else {
        val strCompare = b.updatedAt.ifBlank { b.createdAt }.compareTo(a.updatedAt.ifBlank { a.createdAt })
        if (strCompare != 0) strCompare else b.id.compareTo(a.id)
    }
}

@Keep
@IgnoreExtraProperties
data class MatchmakerAccount(
    val username: String = "",
    val password: String = "",
    val phone: String = "",
    val displayName: String = "",
    @get:PropertyName("isArchived") @PropertyName("isArchived")
    val isArchived: Boolean = false,
    val createdAt: String = "2026-01-01T00:00:00.000Z",
    val updatedAt: String = "2026-01-01T00:00:00.000Z"
) {
    val cleanId: String
        get() = username.trim().lowercase(Locale.ROOT).removePrefix("@")

    /**
     * خريطة البيانات العامة للخطابة في مجموعة /Matchmakers (بدون كلمة المرور لمنع كشفها في القراءة العامة).
     */
    fun toFirestoreMap(): Map<String, Any> {
        val now = currentIsoTimestamp()
        return mapOf(
            "username" to cleanId,
            "phone" to phone,
            "displayName" to displayName,
            "isArchived" to isArchived,
            "createdAt" to createdAt.ifBlank { now },
            "updatedAt" to now
        )
    }

    /**
     * خريطة البيانات الكاملة المرسلة لنقطة نهاية الإدارة على السيرفر أو مجموعة /MatchmakerSecrets المحمية.
     */
    fun toAdminServerMap(): Map<String, Any> {
        val base = toFirestoreMap().toMutableMap()
        if (password.isNotBlank()) {
            base["password"] = password
        }
        return base
    }
}

@Keep
@IgnoreExtraProperties
data class MemberAccount(
    val id: String = "",
    val serverId: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val gender: String = "male",
    val country: String = "السعودية",
    val region: String = "الرياض",
    val avatarUrl: String = "",
    val avatarStoragePath: String = "",
    val emailVerified: Boolean = true,
    val createdAt: String = "2026-01-01T00:00:00.000Z",
    val updatedAt: String = "2026-01-01T00:00:00.000Z"
) {
    fun resolvedAvatarStoragePath(): String {
        if (avatarStoragePath.isNotBlank()) return avatarStoragePath.trim()
        return com.example.media.MediaManager.extractStoragePathFromDownloadUrl(avatarUrl)
    }

    fun toFirestoreMap(): Map<String, Any> {
        val now = currentIsoTimestamp()
        val cleanHttpsAvatar = avatarUrl.trim().takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }.orEmpty()
        return mapOf(
            "id" to id,
            "uid" to id,
            "serverId" to serverId.ifBlank { id },
            "name" to name,
            "email" to email.lowercase(Locale.ROOT),
            "phone" to phone,
            "gender" to gender,
            "country" to country,
            "region" to region,
            "avatarUrl" to cleanHttpsAvatar,
            "avatarStoragePath" to resolvedAvatarStoragePath(),
            "emailVerified" to emailVerified,
            "createdAt" to createdAt.ifBlank { now },
            "updatedAt" to now
        )
    }
}

fun buildDeterministicConversationId(uidA: String, uidB: String, listingId: String = ""): String {
    val cleanA = uidA.trim()
    val cleanB = uidB.trim()
    val sorted = listOf(cleanA, cleanB).filter { it.isNotBlank() }.sorted()
    val pairPart = if (sorted.size >= 2) {
        "${sorted[0]}_${sorted[1]}"
    } else {
        sorted.firstOrNull().orEmpty().ifBlank { "user_unknown" }
    }
    val cleanListing = listingId.trim()
    return if (cleanListing.isNotBlank()) {
        "${cleanListing}_$pairPart"
    } else {
        pairPart
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    val id: String = "",
    val conversationId: String = "",
    val listingId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val text: String = "",
    val type: String = "text",
    val mediaUrl: String = "",
    val storagePath: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    @get:PropertyName("isRead") @PropertyName("isRead")
    val isRead: Boolean = false,
    val status: String = "sent", // "sent" | "delivered" | "read"
    val createdAt: String = ""
) {
    val timestamp: String
        get() = createdAt

    fun isImageMessage(): Boolean {
        val trimmed = text.trim()
        val mUrl = mediaUrl.trim()
        if (type.equals("image", ignoreCase = true)) return true
        if (mUrl.startsWith("https://") || mUrl.startsWith("http://") || mUrl.startsWith("data:image/")) return true
        if (trimmed.startsWith("data:image/")) return true
        if ((trimmed.startsWith("https://") || trimmed.startsWith("http://")) &&
            (trimmed.contains("firebasestorage.googleapis.com") ||
                trimmed.contains(".firebasestorage.app") ||
                trimmed.contains(".supabase.co/storage/") ||
                trimmed.endsWith(".webp", ignoreCase = true) ||
                trimmed.endsWith(".jpg", ignoreCase = true) ||
                trimmed.endsWith(".jpeg", ignoreCase = true) ||
                trimmed.endsWith(".png", ignoreCase = true))
        ) {
            return true
        }
        return false
    }

    fun resolvedImageUrl(): String {
        val mUrl = mediaUrl.trim()
        if (mUrl.isNotBlank()) return mUrl
        return text.trim()
    }

    fun resolvedStoragePath(): String {
        if (storagePath.isNotBlank()) return storagePath.trim()
        return com.example.media.MediaManager.extractStoragePathFromDownloadUrl(resolvedImageUrl())
    }

    fun toJsonMap(): Map<String, Any> {
        val now = createdAt.ifBlank { currentIsoTimestamp() }
        val readFlag = isRead || status == "read"
        val effectiveType = if (isImageMessage()) "image" else type.ifBlank { "text" }
        val effectiveMediaUrl = if (effectiveType == "image") {
            mediaUrl.ifBlank { text }.takeIf { !it.startsWith("data:image/", ignoreCase = true) }.orEmpty()
        } else {
            mediaUrl
        }
        val effectiveText = if (effectiveType == "image" && text.startsWith("data:image/", ignoreCase = true)) {
            effectiveMediaUrl
        } else {
            text
        }
        return mapOf(
            "id" to id,
            "conversationId" to conversationId,
            "listingId" to listingId,
            "senderId" to senderId,
            "senderName" to senderName,
            "senderEmail" to senderEmail.lowercase(Locale.ROOT),
            "receiverId" to receiverId,
            "receiverName" to receiverName,
            "text" to effectiveText,
            "type" to effectiveType,
            "mediaUrl" to effectiveMediaUrl,
            "storagePath" to resolvedStoragePath(),
            "mimeType" to mimeType.ifBlank { if (effectiveType == "image") "image/webp" else "" },
            "sizeBytes" to sizeBytes,
            "isRead" to readFlag,
            "status" to if (readFlag) "read" else status,
            "createdAt" to now
        )
    }

    fun toFirestoreMap(useServerTimestamp: Boolean = true): Map<String, Any> {
        val base = toJsonMap().toMutableMap()
        if (useServerTimestamp) {
            base["createdAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
            base["createdAtIso"] = createdAt.ifBlank { currentIsoTimestamp() }
        }
        return base
    }
}

@Keep
@IgnoreExtraProperties
data class ChatConversation(
    val id: String = "",
    val mergedIds: Set<String> = emptySet(),
    val listingId: String = "",
    val listingCode: String = "",
    val listingTitle: String = "",
    val participants: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAId: String = "",
    val participantAName: String = "",
    val participantAEmail: String = "",
    val participantARole: String = "member",
    val participantAPhoto: String = "",
    val participantBId: String = "",
    val participantBName: String = "",
    val participantBEmail: String = "",
    val participantBRole: String = "member",
    val participantBPhoto: String = "",
    val lastMessage: String = "",
    val lastMessageAt: String = "",
    val lastSenderId: String = "",
    val unreadCountMap: Map<String, Int> = emptyMap(),
    val updatedAt: String = "",
    val createdAt: String = "",
    val unreadCount: Int = 0,
    val isBlocked: Boolean = false,
    val blockedBy: String = "",
    val messages: List<ChatMessage> = emptyList()
) {
    val profileId: String
        get() = listingId.ifBlank { listingCode }

    val profileTitle: String
        get() = listingTitle.ifBlank { "طلب #${listingCode.ifBlank { listingId }}" }

    val initiatorId: String
        get() = participantAId

    val targetUserId: String
        get() = participantBId

    val lastTimestamp: String
        get() = lastMessageAt.ifBlank { updatedAt.ifBlank { createdAt } }

    fun allKnownConvIds(): Set<String> {
        return if (mergedIds.isEmpty()) setOf(id) else (mergedIds + id)
    }

    fun resolvedParticipantsList(): List<String> {
        if (participants.size >= 2) return participants
        return listOf(participantAId, participantBId).filter { it.isNotBlank() }.distinct()
    }

    fun resolvedParticipantNamesMap(): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        map.putAll(participantNames)
        if (participantAId.isNotBlank() && participantAName.isNotBlank()) {
            map[participantAId] = participantAName
        }
        if (participantBId.isNotBlank() && participantBName.isNotBlank()) {
            map[participantBId] = participantBName
        }
        return map
    }

    fun resolvedUnreadCountMap(): Map<String, Int> {
        val map = LinkedHashMap<String, Int>()
        for (uid in resolvedParticipantsList()) {
            map[uid] = 0
        }
        map.putAll(unreadCountMap)
        return map
    }

    fun toJsonMap(): Map<String, Any> {
        val now = currentIsoTimestamp()
        val effectiveCode = listingCode.ifBlank { listingId }
        val effectiveLastAt = lastMessageAt.ifBlank { updatedAt.ifBlank { createdAt.ifBlank { now } } }
        val cleanAPhoto = participantAPhoto.trim().takeIf { !it.startsWith("data:image/", ignoreCase = true) }.orEmpty()
        val cleanBPhoto = participantBPhoto.trim().takeIf { !it.startsWith("data:image/", ignoreCase = true) }.orEmpty()
        val cleanLastMsg = if (lastMessage.trim().startsWith("data:image/", ignoreCase = true)) {
            "📸 صورة مرفقة"
        } else {
            lastMessage
        }
        return mapOf(
            "id" to id,
            "listingId" to listingId.ifBlank { effectiveCode },
            "listingCode" to effectiveCode,
            "listingTitle" to listingTitle,
            "participants" to resolvedParticipantsList(),
            "participantNames" to resolvedParticipantNamesMap(),
            "participantAId" to participantAId,
            "participantAName" to participantAName,
            "participantAEmail" to participantAEmail.lowercase(Locale.ROOT),
            "participantARole" to participantARole,
            "participantAPhoto" to cleanAPhoto,
            "participantBId" to participantBId,
            "participantBName" to participantBName,
            "participantBEmail" to participantBEmail.lowercase(Locale.ROOT),
            "participantBRole" to participantBRole,
            "participantBPhoto" to cleanBPhoto,
            "lastMessage" to cleanLastMsg,
            "lastMessageAt" to effectiveLastAt,
            "lastSenderId" to lastSenderId,
            "unreadCount" to resolvedUnreadCountMap(),
            "isBlocked" to isBlocked,
            "blockedBy" to blockedBy,
            "createdAt" to createdAt.ifBlank { now },
            "updatedAt" to effectiveLastAt
        )
    }

    fun toFirestoreMap(
        useServerTimestampForLastMessage: Boolean = true,
        useServerTimestampForCreatedAt: Boolean = false
    ): Map<String, Any> {
        val base = toJsonMap().toMutableMap()
        if (useServerTimestampForLastMessage) {
            base["lastMessageAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
            base["lastMessageAtIso"] = lastMessageAt.ifBlank { updatedAt.ifBlank { currentIsoTimestamp() } }
        }
        if (useServerTimestampForCreatedAt) {
            base["createdAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
            base["createdAtIso"] = createdAt.ifBlank { currentIsoTimestamp() }
        }
        return base
    }
}

data class ArabCountry(
    val name: String,
    val flag: String,
    val dialCode: String,
    val cities: List<String>
) {
    val labelWithFlag: String
        get() = "$flag $name"
}

val ARAB_COUNTRIES_19: List<ArabCountry> = listOf(
    ArabCountry(
        name = "السعودية",
        flag = "🇸🇦",
        dialCode = "+966",
        cities = listOf("الرياض", "جدة", "مكة المكرمة", "المدينة المنورة", "الدمام", "الخبر", "الطائف", "تبوك", "بريدة", "أبها", "خميس مشيط", "حائل", "نجران", "جازان", "الأحساء", "الجبيل", "ينبع", "الباحة", "عرعر", "سكاكا", "القصيم", "الخرج")
    ),
    ArabCountry(
        name = "الإمارات",
        flag = "🇦🇪",
        dialCode = "+971",
        cities = listOf("دبي", "أبوظبي", "الشارقة", "عجمان", "رأس الخيمة", "الفجيرة", "أم القيوين", "العين")
    ),
    ArabCountry(
        name = "الكويت",
        flag = "🇰🇼",
        dialCode = "+965",
        cities = listOf("الكويت العاصمة", "حولي", "الفروانية", "الأحمدي", "الجهراء", "مبارك الكبير", "السالمية")
    ),
    ArabCountry(
        name = "قطر",
        flag = "🇶🇦",
        dialCode = "+974",
        cities = listOf("الدوحة", "الريان", "الوكرة", "الخور", "لوسيل", "أم صلال", "الشمال")
    ),
    ArabCountry(
        name = "البحرين",
        flag = "🇧🇭",
        dialCode = "+973",
        cities = listOf("المنامة", "المحرق", "الرفاع", "مدينة حمد", "مدينة عيسى", "سترة", "البديع")
    ),
    ArabCountry(
        name = "عمان",
        flag = "🇴🇲",
        dialCode = "+968",
        cities = listOf("مسقط", "صلالة", "صحار", "نزوى", "صور", "البريمي", "الرستاق", "عبري")
    ),
    ArabCountry(
        name = "اليمن",
        flag = "🇾🇪",
        dialCode = "+967",
        cities = listOf("صنعاء", "عدن", "تعز", "حضرموت", "المكلا", "إب", "الحديدة", "مأرب")
    ),
    ArabCountry(
        name = "مصر",
        flag = "🇪🇬",
        dialCode = "+20",
        cities = listOf("القاهرة", "الجيزة", "الإسكندرية", "المنصورة", "طنطا", "أسيوط", "الأقصر", "أسوان", "بورسعيد", "السويس", "الشرقية")
    ),
    ArabCountry(
        name = "الأردن",
        flag = "🇯🇴",
        dialCode = "+962",
        cities = listOf("عمّان", "إربد", "الزرقاء", "العقبة", "السلط", "مادبا", "جرش", "الكرك")
    ),
    ArabCountry(
        name = "العراق",
        flag = "🇮🇶",
        dialCode = "+964",
        cities = listOf("بغداد", "البصرة", "أربيل", "الموصل", "النجف", "كربلاء", "السليمانية", "كركوك", "الأنبار")
    ),
    ArabCountry(
        name = "المغرب",
        flag = "🇲🇦",
        dialCode = "+212",
        cities = listOf("الرباط", "الدار البيضاء", "مراكش", "طنجة", "فاس", "أكادير", "مكناس", "وجدة", "تطوان")
    ),
    ArabCountry(
        name = "الجزائر",
        flag = "🇩🇿",
        dialCode = "+213",
        cities = listOf("الجزائر العاصمة", "وهران", "قسنطينة", "عنابة", "البليدة", "سطيف", "تلمسان", "باتنة")
    ),
    ArabCountry(
        name = "تونس",
        flag = "🇹🇳",
        dialCode = "+216",
        cities = listOf("تونس العاصمة", "صفاقس", "سوسة", "القيروان", "بنزرت", "قابس", "أريانة", "المنستير")
    ),
    ArabCountry(
        name = "السودان",
        flag = "🇸🇩",
        dialCode = "+249",
        cities = listOf("الخرطوم", "أم درمان", "بحري", "بورتسودان", "كسلا", "مدني", "الأبيض", "عطبرة")
    ),
    ArabCountry(
        name = "سوريا",
        flag = "🇸🇾",
        dialCode = "+963",
        cities = listOf("دمشق", "حلب", "حمص", "اللاذقية", "حماة", "طرطوس", "درعا", "ريف دمشق")
    ),
    ArabCountry(
        name = "لبنان",
        flag = "🇱🇧",
        dialCode = "+961",
        cities = listOf("بيروت", "طرابلس", "صيدا", "صور", "جبل لبنان", "زحلة", "جبيل")
    ),
    ArabCountry(
        name = "ليبيا",
        flag = "🇱🇾",
        dialCode = "+218",
        cities = listOf("طرابلس", "بنغازي", "مصراتة", "الزاوية", "سبها", "البيضاء", "طبرق")
    ),
    ArabCountry(
        name = "فلسطين",
        flag = "🇵🇸",
        dialCode = "+970",
        cities = listOf("القدس", "رام الله", "غزة", "نابلس", "الخليل", "بيت لحم", "جنين", "طولكرم")
    ),
    ArabCountry(
        name = "موريتانيا",
        flag = "🇲🇷",
        dialCode = "+222",
        cities = listOf("نواكشوط", "نواذيبو", "روصو", "أطار", "كيفة", "الزويرات")
    )
)

fun getCountryFlag(countryName: String): String {
    return ARAB_COUNTRIES_19.firstOrNull { it.name == countryName || countryName.contains(it.name) }?.flag ?: "🇸🇦"
}

fun getCountryDialCode(countryName: String): String {
    return ARAB_COUNTRIES_19.firstOrNull { it.name == countryName || countryName.contains(it.name) }?.dialCode ?: "+966"
}
