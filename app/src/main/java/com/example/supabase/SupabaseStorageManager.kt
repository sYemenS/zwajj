package com.example.supabase

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.media.UploadedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object SupabaseStorageManager {

    suspend fun compressImageToWebpBytes(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1200,
        quality: Int = 80
    ): ByteArray = withContext(Dispatchers.IO) {
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream for URI: $uri")
        val originalBitmap = inputStream.use { BitmapFactory.decodeStream(it) }
            ?: throw IllegalArgumentException("Cannot decode bitmap from URI: $uri")

        val width = originalBitmap.width
        val height = originalBitmap.height
        val scale = if (width > maxDimension || height > maxDimension) {
            maxDimension.toFloat() / maxOf(width, height)
        } else {
            1.0f
        }

        val targetWidth = (width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (height * scale).toInt().coerceAtLeast(1)

        val resizedBitmap = if (targetWidth != width || targetHeight != height) {
            Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true)
        } else {
            originalBitmap
        }

        val outputStream = ByteArrayOutputStream()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            resizedBitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, outputStream)
        } else {
            @Suppress("DEPRECATION")
            resizedBitmap.compress(Bitmap.CompressFormat.WEBP, quality, outputStream)
        }

        if (resizedBitmap != originalBitmap) {
            resizedBitmap.recycle()
        }
        originalBitmap.recycle()

        outputStream.toByteArray()
    }

    suspend fun uploadProfilePhoto(
        context: Context,
        uid: String,
        uri: Uri,
        fileId: String
    ): Result<UploadedMedia> = runCatching {
        val bytes = compressImageToWebpBytes(context, uri)
        val path = "profiles/$uid/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("profile-images", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = path,
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun uploadMarriageAdMedia(
        context: Context,
        uid: String,
        adId: String,
        uri: Uri,
        fileId: String
    ): Result<UploadedMedia> = runCatching {
        val bytes = compressImageToWebpBytes(context, uri)
        val path = "ads/$uid/$adId/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("marriage-ads", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = path,
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun uploadStoryMedia(
        context: Context,
        uid: String,
        storyId: String,
        uri: Uri,
        fileId: String
    ): Result<UploadedMedia> = runCatching {
        val bytes = compressImageToWebpBytes(context, uri)
        val path = "stories/$uid/$storyId/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("story-media", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = path,
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun uploadChatMedia(
        context: Context,
        conversationId: String,
        uid: String,
        uri: Uri,
        fileId: String
    ): Result<UploadedMedia> = runCatching {
        val bytes = compressImageToWebpBytes(context, uri)
        val path = "chat/$conversationId/$uid/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("chat-media", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = path,
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun uploadAdminMedia(
        context: Context,
        uid: String,
        uri: Uri,
        fileId: String
    ): Result<UploadedMedia> = runCatching {
        val bytes = compressImageToWebpBytes(context, uri)
        val path = "admin/$uid/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("admin-media", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = path,
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }

    suspend fun uploadLiveChatMedia(
        context: Context,
        uid: String,
        uri: Uri,
        fileId: String = "live_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}"
    ): Result<UploadedMedia> = runCatching {
        val safeUid = uid.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "guest" }
        val bytes = compressImageToWebpBytes(context, uri, maxDimension = 1200, quality = 80)
        val path = "chats/$safeUid/$fileId.webp"
        val downloadUrl = SupabaseClient.uploadFile("media", path, bytes, "image/webp").getOrThrow()
        UploadedMedia(
            downloadUrl = downloadUrl,
            storagePath = "media/$path",
            mimeType = "image/webp",
            sizeBytes = bytes.size.toLong()
        )
    }
}
