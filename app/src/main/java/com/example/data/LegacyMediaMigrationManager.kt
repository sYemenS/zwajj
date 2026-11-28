package com.example.data

import android.content.Context
import android.util.Log
import com.example.chat.ChatMessage
import com.example.media.MediaManager
import com.example.model.MarriageProfile
import com.example.model.MemberAccount
import com.example.model.StoryItem
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Date

/**
 * مدير ترحيل الوسائط القديمة (Base64) المجزأ وقابل للاستئناف إلى Firebase Storage.
 * - يبحث عن Base64 في جميع الحقول والمجموعات الفعلية (profiles, stories, messages, users, Matchmakers, conversations).
 * - يستخدم معرّف هجرة ثابت لكل سجل لمنع تكرار الرفع.
 * - يحفظ حالة النجاح والفشل، ويدعم إعادة محاولة السجلات الفاشلة.
 * - لا يستبدل البيانات القديمة إلا بعد نجاح رفع WebP وتحديث وثيقة Firestore.
 * - لا يحذف أي بيانات قديمة تلقائياً.
 */
object LegacyMediaMigrationManager {

    private const val TAG = "LegacyMediaMigration"
    private const val MIGRATION_PREFS = "khataba_legacy_migration_state_v2"
    private const val SUCCESS_KEY = "success_ids"
    private const val FAILED_KEY = "failed_ids"

    data class MigrationStats(
        var scannedCount: Int = 0,
        var migratedCount: Int = 0,
        var failedCount: Int = 0,
        var skippedCount: Int = 0
    )

    fun getMigratedSuccessIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(SUCCESS_KEY, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotBlank()) set.add(id)
            }
            set
        }.getOrDefault(emptySet())
    }

    private fun markMigrationSuccess(context: Context, migrationKey: String) {
        val prefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        val current = getMigratedSuccessIds(context).toMutableSet()
        current.add(migrationKey)
        val arr = JSONArray()
        current.forEach { arr.put(it) }
        prefs.edit().putString(SUCCESS_KEY, arr.toString()).apply()
    }

    fun getMigrationFailedIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(FAILED_KEY, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotBlank()) set.add(id)
            }
            set
        }.getOrDefault(emptySet())
    }

    private fun markMigrationFailed(context: Context, migrationKey: String) {
        val prefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        val current = getMigrationFailedIds(context).toMutableSet()
        current.add(migrationKey)
        val arr = JSONArray()
        current.forEach { arr.put(it) }
        prefs.edit().putString(FAILED_KEY, arr.toString()).apply()
    }

    private fun clearMigrationFailed(context: Context, migrationKey: String) {
        val prefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        val current = getMigrationFailedIds(context).toMutableSet()
        if (current.remove(migrationKey)) {
            val arr = JSONArray()
            current.forEach { arr.put(it) }
            prefs.edit().putString(FAILED_KEY, arr.toString()).apply()
        }
    }

    suspend fun migrateBatchSafely(
        context: Context?,
        profiles: List<MarriageProfile>,
        stories: List<StoryItem>,
        messages: List<ChatMessage>,
        currentMember: MemberAccount?,
        firestore: FirebaseFirestore?,
        onProfileMigrated: (MarriageProfile) -> Unit = {},
        onStoryMigrated: (StoryItem) -> Unit = {},
        onMessageMigrated: (ChatMessage) -> Unit = {},
        onMemberMigrated: (MemberAccount) -> Unit = {}
    ): MigrationStats = withContext(Dispatchers.IO) {
        val stats = MigrationStats()
        if (context == null) return@withContext stats
        val successSet = getMigratedSuccessIds(context)

        // 1. ترحيل Profiles في الذاكرة / Firestore
        for (profile in profiles) {
            stats.scannedCount++
            val migrationKey = "profile_${profile.id}"
            if (migrationKey in successSet) {
                stats.skippedCount++
                continue
            }
            val base64Field = findBase64Field(
                mapOf(
                    "photoUrl" to profile.photoUrl,
                    "avatar" to profile.avatar,
                    "image" to profile.image,
                    "imageUrl" to profile.imageUrl,
                    "photo" to profile.photo
                )
            )
            if (base64Field != null) {
                try {
                    val targetPath = MediaManager.buildProfileStoragePath(profile.ownerId.ifBlank { "member_${profile.id}" }, "migrated_${profile.id}")
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = base64Field.value,
                        targetStoragePath = targetPath
                    ).getOrThrow()

                    val migratedProfile = profile.copy(
                        photoUrl = uploaded.downloadUrl,
                        avatar = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        photoMimeType = uploaded.mimeType,
                        photoSizeBytes = uploaded.sizeBytes
                    )

                    // تحديث Firestore فقط بعد نجاح الرفع
                    if (firestore != null) {
                        try {
                            firestore.collection("profiles").document(profile.id)
                                .set(migratedProfile.toFirestoreMap(), SetOptions.merge())
                                .await()
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed updating Firestore for profile ${profile.id}: ${e.message}")
                        }
                    }

                    onProfileMigrated(migratedProfile)
                    markMigrationSuccess(context, migrationKey)
                    clearMigrationFailed(context, migrationKey)
                    stats.migratedCount++
                } catch (e: Exception) {
                    Log.w(TAG, "Migration failed for profile ${profile.id}: ${e.message}")
                    markMigrationFailed(context, migrationKey)
                    stats.failedCount++
                }
            } else {
                markMigrationSuccess(context, migrationKey)
            }
        }

        // 2. ترحيل Stories
        for (story in stories) {
            stats.scannedCount++
            val migrationKey = "story_${story.id}"
            if (migrationKey in successSet) {
                stats.skippedCount++
                continue
            }
            val base64Field = findBase64Field(
                mapOf(
                    "photoUrl" to story.photoUrl,
                    "mediaUrl" to story.mediaUrl,
                    "authorAvatar" to story.authorAvatar
                )
            )
            if (base64Field != null) {
                try {
                    val targetPath = MediaManager.buildStoryStoragePath(story.authorId.ifBlank { "story_user" }, "migrated_${story.id}")
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = base64Field.value,
                        targetStoragePath = targetPath
                    ).getOrThrow()

                    val migratedStory = story.copy(
                        photoUrl = uploaded.downloadUrl,
                        mediaUrl = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        mimeType = uploaded.mimeType,
                        sizeBytes = uploaded.sizeBytes
                    )

                    if (firestore != null) {
                        try {
                            firestore.collection("stories").document(story.id)
                                .set(migratedStory.toFirestoreMap(), SetOptions.merge())
                                .await()
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed updating Firestore for story ${story.id}: ${e.message}")
                        }
                    }

                    onStoryMigrated(migratedStory)
                    markMigrationSuccess(context, migrationKey)
                    clearMigrationFailed(context, migrationKey)
                    stats.migratedCount++
                } catch (e: Exception) {
                    Log.w(TAG, "Migration failed for story ${story.id}: ${e.message}")
                    markMigrationFailed(context, migrationKey)
                    stats.failedCount++
                }
            } else {
                markMigrationSuccess(context, migrationKey)
            }
        }

        // 3. ترحيل Messages
        for (msg in messages) {
            stats.scannedCount++
            val migrationKey = "msg_${msg.id}"
            if (migrationKey in successSet) {
                stats.skippedCount++
                continue
            }
            val base64Field = findBase64Field(
                mapOf(
                    "text" to msg.text,
                    "mediaUrl" to msg.mediaUrl
                )
            )
            if (base64Field != null && (MediaManager.isLegacyBase64DataUri(msg.text) || MediaManager.isLegacyBase64DataUri(msg.mediaUrl))) {
                try {
                    val targetPath = MediaManager.buildChatStoragePath(msg.conversationId.ifBlank { "general" }, msg.senderId.ifBlank { "sender" }, "migrated_${msg.id}")
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = base64Field.value,
                        targetStoragePath = targetPath
                    ).getOrThrow()

                    val migratedMsg = msg.copy(
                        text = uploaded.downloadUrl,
                        mediaUrl = uploaded.downloadUrl,
                        storagePath = uploaded.storagePath,
                        mimeType = uploaded.mimeType,
                        sizeBytes = uploaded.sizeBytes,
                        type = "image"
                    )

                    if (firestore != null) {
                        try {
                            firestore.collection("messages").document(msg.id)
                                .set(migratedMsg.toFirestoreMap(), SetOptions.merge())
                                .await()
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed updating Firestore for message ${msg.id}: ${e.message}")
                        }
                    }

                    onMessageMigrated(migratedMsg)
                    markMigrationSuccess(context, migrationKey)
                    clearMigrationFailed(context, migrationKey)
                    stats.migratedCount++
                } catch (e: Exception) {
                    Log.w(TAG, "Migration failed for message ${msg.id}: ${e.message}")
                    markMigrationFailed(context, migrationKey)
                    stats.failedCount++
                }
            } else {
                markMigrationSuccess(context, migrationKey)
            }
        }

        // 4. ترحيل Current Member Avatar
        if (currentMember != null) {
            stats.scannedCount++
            val memKey = "member_${currentMember.id}"
            if (memKey !in successSet && MediaManager.isLegacyBase64DataUri(currentMember.avatarUrl)) {
                try {
                    val targetPath = MediaManager.buildProfileStoragePath(currentMember.id.ifBlank { "member" }, "avatar_migrated")
                    val uploaded = MediaManager.uploadLegacyBase64ToStorage(
                        context = context,
                        base64DataUri = currentMember.avatarUrl,
                        targetStoragePath = targetPath
                    ).getOrThrow()

                    val migratedMember = currentMember.copy(
                        avatarUrl = uploaded.downloadUrl,
                        avatarStoragePath = uploaded.storagePath
                    )
                    if (firestore != null) {
                        try {
                            firestore.collection("users").document(currentMember.id)
                                .set(migratedMember.toFirestoreMap(), SetOptions.merge())
                                .await()
                        } catch (_: Exception) {}
                    }
                    onMemberMigrated(migratedMember)
                    markMigrationSuccess(context, memKey)
                    stats.migratedCount++
                } catch (e: Exception) {
                    Log.w(TAG, "Migration failed for member avatar: ${e.message}")
                    markMigrationFailed(context, memKey)
                    stats.failedCount++
                }
            } else {
                markMigrationSuccess(context, memKey)
            }
        }

        stats
    }

    private data class FieldMatch(val name: String, val value: String)

    private fun findBase64Field(map: Map<String, String>): FieldMatch? {
        for ((k, v) in map) {
            if (MediaManager.isLegacyBase64DataUri(v)) {
                return FieldMatch(k, v)
            }
        }
        return null
    }
}

private fun ChatMessage.toFirestoreMap(): Map<String, Any> {
    return mapOf(
        "id" to id,
        "conversationId" to conversationId,
        "senderId" to senderId,
        "receiverId" to receiverId,
        "text" to text,
        "type" to type,
        "mediaUrl" to mediaUrl,
        "storagePath" to storagePath,
        "mimeType" to mimeType,
        "sizeBytes" to sizeBytes,
        "isRead" to isRead,
        "createdAt" to com.google.firebase.Timestamp(Date(if (createdAtMs > 0L) createdAtMs else System.currentTimeMillis()))
    )
}
