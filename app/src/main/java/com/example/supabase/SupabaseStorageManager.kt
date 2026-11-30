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

    private fun calculateInSampleSize(outWidth: Int, outHeight: Int, maxDimension: Int): Int {
        var sampleSize = 1
        if (outHeight > maxDimension || outWidth > maxDimension) {
            val halfHeight = outHeight / 2
            val halfWidth = outWidth / 2
            while ((halfHeight / sampleSize) >= maxDimension || (halfWidth / sampleSize) >= maxDimension) {
                sampleSize *= 2
            }
        }
        return sampleSize.coerceAtLeast(1)
    }

    suspend fun compressImageToWebpBytes(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1080,
        quality: Int = 80
    ): ByteArray = withContext(Dispatchers.IO) {
        // المرحلة الأولى: قراءة أبعاد الصورة فقط بدون تحميل البكسلات في الذاكرة
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        val boundsStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream for URI: $uri")
        boundsStream.use { BitmapFactory.decodeStream(it, null, boundsOptions) }

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            throw IllegalArgumentException("Cannot decode image bounds from URI: $uri")
        }

        // المرحلة الثانية: حساب inSampleSize وفك الترميز بأقل استهلاك ممكن للذاكرة
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(rawWidth, rawHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decodeStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open input stream for URI: $uri")
        val originalBitmap = decodeStream.use { BitmapFactory.decodeStream(it, null, decodeOptions) }
            ?: throw IllegalArgumentException("Cannot decode bitmap from URI: $uri")

        var resizedBitmap: Bitmap? = null
        try {
            val width = originalBitmap.width
            val height = originalBitmap.height
            val scale = if (width > maxDimension || height > maxDimension) {
                maxDimension.toFloat() / maxOf(width, height)
            } else {
                1.0f
            }

            val targetWidth = (width * scale).toInt().coerceAtLeast(1)
            val targetHeight = (height * scale).toInt().coerceAtLeast(1)

            val bitmapToCompress = if (targetWidth != width || targetHeight != height) {
                Bitmap.createScaledBitmap(originalBitmap, targetWidth, targetHeight, true).also {
                    resizedBitmap = it
                }
            } else {
                originalBitmap
            }

            val outputStream = ByteArrayOutputStream()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                bitmapToCompress.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality, outputStream)
            } else {
                @Suppress("DEPRECATION")
                bitmapToCompress.compress(Bitmap.CompressFormat.WEBP, quality, outputStream)
            }

            outputStream.toByteArray()
        } finally {
            resizedBitmap?.let {
                if (it !== originalBitmap && !it.isRecycled) {
                    it.recycle()
                }
            }
            if (!originalBitmap.isRecycled) {
                originalBitmap.recycle()
            }
        }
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
        val bytes = compressImageToWebpBytes(context, uri, maxDimension = 1080, quality = 80)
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
