package com.example.profiles

import android.content.Context
import android.net.Uri
import com.example.media.UploadedMedia
import com.example.model.MarriageProfile
import com.example.model.currentIsoTimestamp
import com.example.supabase.SupabaseClient
import com.example.supabase.SupabaseStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * مستودع الملفات الشخصية وإعلانات الزواج باستخدام Supabase PostgreSQL وSupabase Storage.
 */
class ProfilesRepository {
    companion object {
        const val MIN_ADULT_AGE = 18
    }

    fun validateProfile(profile: MarriageProfile): Result<Unit> = runCatching {
        require(profile.name.trim().isNotEmpty()) { "يرجى إدخال الاسم أو اللقب" }
        require(profile.age >= MIN_ADULT_AGE) { "المنصة مخصصة للبالغين 18 سنة فما فوق فقط" }
        require(profile.country.trim().isNotEmpty()) { "يرجى اختيار الدولة" }
    }

    suspend fun saveOrUpdateProfile(
        context: Context,
        profile: MarriageProfile,
        newPhotoUri: Uri? = null
    ): Result<MarriageProfile> = withContext(Dispatchers.IO) {
        runCatching {
            validateProfile(profile).getOrThrow()

            val ownerUid = profile.ownerId.ifBlank { "member_${profile.id}" }
            val oldPathOrUrl = profile.resolvedStoragePath().ifBlank { profile.photoUrl }

            val uploaded: UploadedMedia? = when {
                newPhotoUri != null -> {
                    val fileId = "profile_${profile.id}_${System.currentTimeMillis()}"
                    if (profile.role == "admin") {
                        SupabaseStorageManager.uploadAdminMedia(context, ownerUid, newPhotoUri, fileId).getOrThrow()
                    } else {
                        SupabaseStorageManager.uploadProfilePhoto(context, ownerUid, newPhotoUri, fileId).getOrThrow()
                    }
                }
                else -> null
            }

            val finalPhotoUrl = uploaded?.downloadUrl ?: profile.photoUrl.trim()
            val finalStoragePath = uploaded?.storagePath ?: profile.resolvedStoragePath()
            val finalMimeType = uploaded?.mimeType ?: profile.photoMimeType.ifBlank { "image/webp" }
            val finalSizeBytes = uploaded?.sizeBytes ?: profile.photoSizeBytes

            val nowIso = currentIsoTimestamp()
            val updated = profile.copy(
                photoUrl = finalPhotoUrl,
                avatar = finalPhotoUrl,
                storagePath = finalStoragePath,
                photoMimeType = finalMimeType,
                photoSizeBytes = finalSizeBytes,
                photoVisible = finalPhotoUrl.isNotBlank() && profile.photoPrivacy != "hidden",
                updatedAt = nowIso
            )

            val json = JSONObject().apply {
                put("id", updated.id)
                put("owner_id", updated.ownerId)
                put("name", updated.name)
                put("age", updated.age)
                put("country", updated.country)
                put("city", updated.city)
                put("marital_status", updated.maritalStatus)
                put("marriage_type", updated.marriageType)
                put("description", updated.bio)
                put("phone", updated.whatsappNumber)
                put("whatsapp", updated.whatsappNumber)
                put("photo_url", updated.photoUrl)
                put("storage_path", updated.storagePath)
                put("photo_privacy", updated.photoPrivacy)
                put("chat_only", updated.chatOnly)
                put("photo_visible", updated.photoVisible)
                put("role", updated.role)
                put("status", updated.status)
                put("updated_at", updated.updatedAt)
            }

            SupabaseClient.executeRest(
                method = "POST",
                table = "profiles",
                query = "on_conflict=id",
                jsonBody = json.toString(),
                headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
            ).getOrThrow()

            if (uploaded != null && oldPathOrUrl.isNotBlank()) {
                val resolvedOld = com.example.media.MediaManager.resolveStoragePath(oldPathOrUrl)
                if (resolvedOld.isNotBlank() && resolvedOld != uploaded.storagePath) {
                    runCatching { SupabaseClient.deleteFile("profile-images", resolvedOld) }
                }
            }

            updated
        }
    }

    suspend fun updatePrivacySettings(
        profileId: String,
        photoPrivacy: String,
        chatOnly: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedPrivacy = if (photoPrivacy == "public") "public" else "hidden"
            val json = JSONObject().apply {
                put("photo_privacy", normalizedPrivacy)
                put("photo_visible", normalizedPrivacy == "public")
                put("chat_only", chatOnly)
                put("updated_at", currentIsoTimestamp())
            }
            SupabaseClient.executeRest(
                method = "PATCH",
                table = "profiles",
                query = "id=eq.$profileId",
                jsonBody = json.toString()
            ).getOrThrow()
            Unit
        }
    }

    suspend fun deleteProfile(
        context: Context,
        profileId: String,
        storagePathOrUrl: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            SupabaseClient.executeRest(
                method = "DELETE",
                table = "profiles",
                query = "id=eq.$profileId"
            ).getOrThrow()
            if (!storagePathOrUrl.isNullOrBlank()) {
                val path = com.example.media.MediaManager.resolveStoragePath(storagePathOrUrl)
                if (path.isNotBlank()) {
                    runCatching { SupabaseClient.deleteFile("profile-images", path) }
                }
            }
            Unit
        }
    }
}
