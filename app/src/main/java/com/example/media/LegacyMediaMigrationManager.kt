package com.example.media

import android.content.Context
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.MarriageProfile
import com.example.model.MemberAccount
import com.example.model.StoryItem
import com.example.model.currentIsoTimestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * مدير ترحيل الصور القديمة المخزنة بصيغة Base64 (`data:image/...;base64,...`)
 * إلى ملفات حقيقية بصيغة WebP داخل Firebase Storage وتحديث السجلات في Cloud Firestore.
 *
 * ضمانات الأمان:
 * 1. لا يتم حذف أو استبدال القيمة القديمة قبل التأكد من نجاح الرفع إلى Firebase Storage واستخراج رابط HTTPS صالح.
 * 2. يتم تحديث السجل في Firestore بالرابط الجديد (`downloadUrl`) ومسار التخزين (`storagePath`).
 * 3. يتم حفظ حالة الترحيل لكل سجل في SharedPreferences لمنع تكرار رفع نفس الصورة ولدعم الاستئناف عند انقطاع الاتصال أو إغلاق التطبيق.
 * 4. فشل ترحيل سجل واحد لا يوقف ترحيل بقية السجلات.
 */
object LegacyMediaMigrationManager {

    private const val TAG = "LegacyMediaMigration"
    private const val PREFS_NAME = "khataba_legacy_media_migration_v1"
    private val migrationMutex = Mutex()

    data class MigratedRecordInfo(
        val recordKey: String,
        val downloadUrl: String,
        val storagePath: String,
        val mimeType: String = "image/webp",
        val sizeBytes: Long = 0L
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMigratedInfo(context: Context, recordKey: String): MigratedRecordInfo? {
        val raw = prefs(context).getString("migrated_$recordKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val url = obj.optString("downloadUrl").trim()
            val path = obj.optString("storagePath").trim()
            if (!MediaManager.isValidHttpsDownloadUrl(url) || path.isBlank()) return null
            MigratedRecordInfo(
                recordKey = recordKey,
                downloadUrl = url,
                storagePath = path,
                mimeType = obj.optString("mimeType", "image/webp"),
                sizeBytes = obj.optLong("sizeBytes", 0L)
            )
        }.getOrNull()
    }

    private fun saveMigratedInfo(context: Context, info: MigratedRecordInfo) {
        val obj = JSONObject()
            .put("recordKey", info.recordKey)
            .put("downloadUrl", info.downloadUrl)
            .put("storagePath", info.storagePath)
            .put("mimeType", info.mimeType)
            .put("sizeBytes", info.sizeBytes)
            .put("migratedAt", currentIsoTimestamp())
        prefs(context).edit().putString("migrated_${info.recordKey}", obj.toString()).apply()
    }

    fun clearMigrationCacheForTest(context: Context) {
        prefs(context).edit().clear().apply()
    }

    /**
     * ترحيل صورة ملف شخصي/عرض زواج قديم من Base64 إلى Firebase Storage وتحديث وثيقة Firestore.
     */
    suspend fun migrateProfileIfLegacy(
        context: Context,
        profile: MarriageProfile,
        firestore: FirebaseFirestore? = null,
        onPersistToServer: (suspend (MarriageProfile) -> Unit)? = null
    ): Result<MarriageProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val rawPhoto = profile.getSafeAvatarUrl()
            if (!MediaManager.isLegacyBase64DataUri(rawPhoto)) {
                return@runCatching profile
            }

            val recordKey = "profile_${profile.id}_${rawPhoto.hashCode()}"
            val cached = getMigratedInfo(context, recordKey)
            val uploaded = if (cached != null) {
                UploadedMedia(
                    downloadUrl = cached.downloadUrl,
                    storagePath = cached.storagePath,
                    mimeType = cached.mimeType,
                    sizeBytes = cached.sizeBytes
                )
            } else {
                val ownerUid = profile.ownerId.ifBlank { "member_${profile.id}" }
                val targetPath = MediaManager.buildProfileStoragePath(
                    uid = ownerUid,
                    fileId = "migrated_profile_${profile.id}"
                )
                MediaManager.uploadLegacyBase64ToStorage(
                    context = context,
                    base64DataUri = rawPhoto,
                    targetStoragePath = targetPath,
                    customMetadata = mapOf(
                        "profileId" to profile.id,
                        "ownerId" to ownerUid
                    )
                ).getOrThrow()
            }

            require(MediaManager.isValidHttpsDownloadUrl(uploaded.downloadUrl)) {
                "فشل استخراج رابط HTTPS بعد ترحيل صورة الملف الشخصي #${profile.id}"
            }

            val now = currentIsoTimestamp()
            val updatedProfile = profile.copy(
                photoUrl = uploaded.downloadUrl,
                avatar = uploaded.downloadUrl,
                image = "",
                imageUrl = "",
                photo = "",
                storagePath = uploaded.storagePath,
                photoMimeType = uploaded.mimeType,
                photoSizeBytes = uploaded.sizeBytes,
                updatedAt = now
            )

            // تحديث Firestore بالرابط الجديد قبل اعتماد اكتمال الترحيل
            if (firestore != null && profile.id.isNotBlank()) {
                firestore.collection("profiles")
                    .document(profile.id)
                    .set(updatedProfile.toFirestoreMap(), SetOptions.merge())
                    .await()
            }
            onPersistToServer?.invoke(updatedProfile)

            saveMigratedInfo(
                context,
                MigratedRecordInfo(
                    recordKey = recordKey,
                    downloadUrl = uploaded.downloadUrl,
                    storagePath = uploaded.storagePath,
                    mimeType = uploaded.mimeType,
                    sizeBytes = uploaded.sizeBytes
                )
            )
            updatedProfile
        }
    }

    /**
     * ترحيل صورة قصة/حالة يومية قديمة من Base64 إلى Firebase Storage وتحديث وثيقة Firestore.
     */
    suspend fun migrateStoryIfLegacy(
        context: Context,
        story: StoryItem,
        firestore: FirebaseFirestore? = null,
        onPersistToServer: (suspend (StoryItem) -> Unit)? = null
    ): Result<StoryItem> = withContext(Dispatchers.IO) {
        runCatching {
            val rawPhoto = story.photoUrl.ifBlank { story.mediaUrl }
            val hasLegacyStoryPhoto = MediaManager.isLegacyBase64DataUri(rawPhoto)
            val hasLegacyAuthorAvatar = MediaManager.isLegacyBase64DataUri(story.authorAvatar)
            if (!hasLegacyStoryPhoto && !hasLegacyAuthorAvatar) {
                return@runCatching story
            }

            val ownerUid = story.authorId.ifBlank { "member_${story.id}" }
            var nextPhotoUrl = story.photoUrl
            var nextMediaUrl = story.mediaUrl
            var nextStoragePath = story.storagePath
            var nextMimeType = story.mimeType
            var nextSizeBytes = story.sizeBytes
            var nextAuthorAvatar = story.authorAvatar

            if (hasLegacyStoryPhoto) {
                val recordKey = "story_${story.id}_${rawPhoto.hashCode()}"
                val cached = getMigratedInfo(context, recordKey)
                val uploaded = if (cached != null) {
                    UploadedMedia(
                        downloadUrl = cached.downloadUrl,
                        storagePath = cached.storagePath,
                        mimeType = cached.mimeType,
                        sizeBytes = cached.sizeBytes
                    )
                } else {
                    val targetPath = MediaManager.buildStoryStoragePath(
                        uid = ownerUid,
                        fileId = "migrated_${story.id}"
                    )
                    MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = rawPhoto,
                        targetStoragePath = targetPath,
                        customMetadata = mapOf(
                            "storyId" to story.id,
                            "ownerId" to ownerUid
                        )
                    ).getOrThrow()
                }
                nextPhotoUrl = uploaded.downloadUrl
                nextMediaUrl = uploaded.downloadUrl
                nextStoragePath = uploaded.storagePath
                nextMimeType = uploaded.mimeType
                nextSizeBytes = uploaded.sizeBytes

                saveMigratedInfo(
                    context,
                    MigratedRecordInfo(
                        recordKey = recordKey,
                        downloadUrl = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        mimeType = uploaded.mimeType,
                        sizeBytes = uploaded.sizeBytes
                    )
                )
            }

            if (hasLegacyAuthorAvatar) {
                val avatarKey = "story_avatar_${ownerUid}_${story.authorAvatar.hashCode()}"
                val cachedAvatar = getMigratedInfo(context, avatarKey)
                val uploadedAvatar = if (cachedAvatar != null) {
                    UploadedMedia(
                        downloadUrl = cachedAvatar.downloadUrl,
                        storagePath = cachedAvatar.storagePath,
                        mimeType = cachedAvatar.mimeType,
                        sizeBytes = cachedAvatar.sizeBytes
                    )
                } else {
                    val targetPath = MediaManager.buildProfileStoragePath(
                        uid = ownerUid,
                        fileId = "migrated_avatar_$ownerUid"
                    )
                    MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = story.authorAvatar,
                        targetStoragePath = targetPath,
                        customMetadata = mapOf("ownerId" to ownerUid)
                    ).getOrThrow()
                }
                nextAuthorAvatar = uploadedAvatar.downloadUrl
                saveMigratedInfo(
                    context,
                    MigratedRecordInfo(
                        recordKey = avatarKey,
                        downloadUrl = uploadedAvatar.downloadUrl,
                        storagePath = uploadedAvatar.storagePath,
                        mimeType = uploadedAvatar.mimeType,
                        sizeBytes = uploadedAvatar.sizeBytes
                    )
                )
            }

            val updatedStory = story.copy(
                photoUrl = nextPhotoUrl,
                mediaUrl = nextMediaUrl.ifBlank { nextPhotoUrl },
                storagePath = nextStoragePath,
                mimeType = nextMimeType,
                sizeBytes = nextSizeBytes,
                authorAvatar = nextAuthorAvatar
            )

            if (firestore != null && story.id.isNotBlank()) {
                firestore.collection("stories")
                    .document(story.id)
                    .set(updatedStory.toFirestoreMap(), SetOptions.merge())
                    .await()
            }
            onPersistToServer?.invoke(updatedStory)

            updatedStory
        }
    }

    /**
     * ترحيل صورة رسالة دردشة قديمة من Base64 إلى Firebase Storage وتحديث وثيقة Firestore.
     */
    suspend fun migrateChatMessageIfLegacy(
        context: Context,
        message: ChatMessage,
        firestore: FirebaseFirestore? = null,
        onPersistToServer: (suspend (ChatMessage) -> Unit)? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val rawCandidate = when {
                MediaManager.isLegacyBase64DataUri(message.mediaUrl) -> message.mediaUrl
                MediaManager.isLegacyBase64DataUri(message.text) -> message.text
                else -> ""
            }
            if (rawCandidate.isBlank()) {
                return@runCatching message
            }

            val recordKey = "chat_msg_${message.id}_${rawCandidate.hashCode()}"
            val cached = getMigratedInfo(context, recordKey)
            val uploaded = if (cached != null) {
                UploadedMedia(
                    downloadUrl = cached.downloadUrl,
                    storagePath = cached.storagePath,
                    mimeType = cached.mimeType,
                    sizeBytes = cached.sizeBytes
                )
            } else {
                val senderUid = message.senderId.ifBlank { "member" }
                val convId = message.conversationId.ifBlank { "general" }
                val targetPath = MediaManager.buildChatStoragePath(
                    conversationId = convId,
                    uid = senderUid,
                    fileId = "migrated_${message.id}"
                )
                MediaManager.uploadLegacyBase64ToStorage(
                    context = context,
                    base64DataUri = rawCandidate,
                    targetStoragePath = targetPath,
                    customMetadata = mapOf(
                        "conversationId" to convId,
                        "senderId" to senderUid,
                        "receiverId" to message.receiverId,
                        "messageId" to message.id
                    )
                ).getOrThrow()
            }

            val updatedMsg = message.copy(
                text = uploaded.downloadUrl,
                mediaUrl = uploaded.downloadUrl,
                storagePath = uploaded.storagePath,
                mimeType = uploaded.mimeType,
                sizeBytes = uploaded.sizeBytes,
                type = "image"
            )

            if (firestore != null && message.id.isNotBlank()) {
                firestore.collection("messages")
                    .document(message.id)
                    .set(updatedMsg.toFirestoreMap(useServerTimestamp = false), SetOptions.merge())
                    .await()
            }
            onPersistToServer?.invoke(updatedMsg)

            saveMigratedInfo(
                context,
                MigratedRecordInfo(
                    recordKey = recordKey,
                    downloadUrl = uploaded.downloadUrl,
                    storagePath = uploaded.storagePath,
                    mimeType = uploaded.mimeType,
                    sizeBytes = uploaded.sizeBytes
                )
            )
            updatedMsg
        }
    }

    /**
     * ترحيل صورة حساب عضو قديمة من Base64 إلى Firebase Storage وتحديث وثيقة users.
     */
    suspend fun migrateMemberAccountIfLegacy(
        context: Context,
        member: MemberAccount,
        firestore: FirebaseFirestore? = null,
        onPersistToServer: (suspend (MemberAccount) -> Unit)? = null
    ): Result<MemberAccount> = withContext(Dispatchers.IO) {
        runCatching {
            if (!MediaManager.isLegacyBase64DataUri(member.avatarUrl)) {
                return@runCatching member
            }
            val uid = member.id.ifBlank { "member" }
            val recordKey = "member_${uid}_${member.avatarUrl.hashCode()}"
            val cached = getMigratedInfo(context, recordKey)
            val uploaded = if (cached != null) {
                UploadedMedia(
                    downloadUrl = cached.downloadUrl,
                    storagePath = cached.storagePath,
                    mimeType = cached.mimeType,
                    sizeBytes = cached.sizeBytes
                )
            } else {
                val targetPath = MediaManager.buildProfileStoragePath(
                    uid = uid,
                    fileId = "avatar_$uid"
                )
                MediaManager.uploadLegacyBase64ToStorage(
                    context = context,
                    base64DataUri = member.avatarUrl,
                    targetStoragePath = targetPath,
                    customMetadata = mapOf("ownerId" to uid)
                ).getOrThrow()
            }

            val updatedMember = member.copy(
                avatarUrl = uploaded.downloadUrl,
                avatarStoragePath = uploaded.storagePath,
                updatedAt = currentIsoTimestamp()
            )
            if (firestore != null && member.id.isNotBlank()) {
                firestore.collection("users")
                    .document(member.id)
                    .set(updatedMember.toFirestoreMap(), SetOptions.merge())
                    .await()
            }
            onPersistToServer?.invoke(updatedMember)

            saveMigratedInfo(
                context,
                MigratedRecordInfo(
                    recordKey = recordKey,
                    downloadUrl = uploaded.downloadUrl,
                    storagePath = uploaded.storagePath,
                    mimeType = uploaded.mimeType,
                    sizeBytes = uploaded.sizeBytes
                )
            )
            updatedMember
        }
    }

    fun getMigratedSuccessIds(context: Context?): Set<String> {
        if (context == null) return emptySet()
        return runCatching {
            prefs(context).all.keys
                .filter { it.startsWith("migrated_") }
                .map { it.removePrefix("migrated_") }
                .toSet()
        }.getOrDefault(emptySet())
    }

    /**
     * تشغيل دورة ترحيل شاملة وآمنة في الخلفية لجميع السجلات القديمة دون إيقاف التطبيق.
     */
    suspend fun migrateBatchSafely(
        context: Context?,
        profiles: List<MarriageProfile>,
        stories: List<StoryItem>,
        messages: List<ChatMessage>,
        currentMember: MemberAccount?,
        firestore: FirebaseFirestore?,
        onProfileMigrated: suspend (MarriageProfile) -> Unit = {},
        onStoryMigrated: suspend (StoryItem) -> Unit = {},
        onMessageMigrated: suspend (ChatMessage) -> Unit = {},
        onMemberMigrated: suspend (MemberAccount) -> Unit = {}
    ) {
        if (context == null) return
        if (!migrationMutex.tryLock()) return
        try {
            if (currentMember != null && MediaManager.isLegacyBase64DataUri(currentMember.avatarUrl)) {
                migrateMemberAccountIfLegacy(context, currentMember, firestore)
                    .onSuccess { onMemberMigrated(it) }
                    .onFailure { Log.w(TAG, "Member avatar migration skipped: ${it.message}") }
            }

            for (profile in profiles) {
                if (MediaManager.isLegacyBase64DataUri(profile.getSafeAvatarUrl())) {
                    migrateProfileIfLegacy(context, profile, firestore)
                        .onSuccess { onProfileMigrated(it) }
                        .onFailure { Log.w(TAG, "Profile #${profile.id} migration skipped: ${it.message}") }
                }
            }

            for (story in stories) {
                if (MediaManager.isLegacyBase64DataUri(story.photoUrl) ||
                    MediaManager.isLegacyBase64DataUri(story.mediaUrl) ||
                    MediaManager.isLegacyBase64DataUri(story.authorAvatar)
                ) {
                    migrateStoryIfLegacy(context, story, firestore)
                        .onSuccess { onStoryMigrated(it) }
                        .onFailure { Log.w(TAG, "Story ${story.id} migration skipped: ${it.message}") }
                }
            }

            for (msg in messages) {
                if (MediaManager.isLegacyBase64DataUri(msg.text) ||
                    MediaManager.isLegacyBase64DataUri(msg.mediaUrl)
                ) {
                    migrateChatMessageIfLegacy(context, msg, firestore)
                        .onSuccess { onMessageMigrated(it) }
                        .onFailure { Log.w(TAG, "Message ${msg.id} migration skipped: ${it.message}") }
                }
            }
        } finally {
            migrationMutex.unlock()
        }
    }
}
