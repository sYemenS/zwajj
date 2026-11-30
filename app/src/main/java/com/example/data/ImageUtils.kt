package com.example.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.media.MediaManager
import com.example.media.UploadedMedia

/**
 * أدوات معالجة الصور المساعدة.
 * جميع عمليات ضغط ورفع الصور الجديدة تمر عبر [MediaManager] إلى Supabase Storage بصيغة WebP.
 * تحتفظ هذه الوحدة بدالة فك تشفير سجلات Base64 القديمة لعرضها بسلاسة.
 */
object ImageUtils {

    private val bitmapCache = object : LruCache<Int, ImageBitmap>(40) {}

    /**
     * ضغط ورفع صورة ملف شخصي مباشرة إلى Supabase Storage وإرجاع رابط HTTPS الحقيقي.
     */
    suspend fun uploadUriToFirebaseStorage(
        context: Context,
        uri: Uri,
        uid: String
    ): Result<UploadedMedia> {
        return MediaManager.uploadProfilePhoto(
            context = context,
            uid = uid.ifBlank { "member" },
            imageUri = uri
        )
    }

    private const val MAX_IMAGE_DIMENSION = 1080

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

    /**
     * فك تشفير سجلات الصور القديمة (data:image/...;base64,...) على مرحلتين باستخدام inSampleSize لتقليل استهلاك الذاكرة.
     */
    fun decodeDataUriToImageBitmap(
        dataUri: String,
        maxDimension: Int = MAX_IMAGE_DIMENSION
    ): ImageBitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val key = dataUri.hashCode()
        bitmapCache.get(key)?.let { return it }
        return try {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex == -1) return null
            val base64Part = dataUri.substring(commaIndex + 1)
            val decodedBytes = Base64.decode(base64Part, Base64.DEFAULT)
            if (decodedBytes.isEmpty()) return null

            // المرحلة الأولى: قراءة الأبعاد فقط دون حجز ذاكرة للصورة الكاملة
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size, boundsOptions)
            val rawWidth = boundsOptions.outWidth
            val rawHeight = boundsOptions.outHeight
            if (rawWidth <= 0 || rawHeight <= 0) return null

            // المرحلة الثانية: فك الترميز باستخدام inSampleSize المناسب
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(rawWidth, rawHeight, maxDimension)
            }
            val decodedBitmap = BitmapFactory.decodeByteArray(
                decodedBytes,
                0,
                decodedBytes.size,
                decodeOptions
            ) ?: return null

            val finalBitmap = if (decodedBitmap.width > maxDimension || decodedBitmap.height > maxDimension) {
                val scale = maxDimension.toFloat() / maxOf(decodedBitmap.width, decodedBitmap.height)
                val targetWidth = (decodedBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetHeight = (decodedBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = android.graphics.Bitmap.createScaledBitmap(decodedBitmap, targetWidth, targetHeight, true)
                if (scaled !== decodedBitmap && !decodedBitmap.isRecycled) {
                    decodedBitmap.recycle()
                }
                scaled
            } else {
                decodedBitmap
            }

            val imgBitmap = finalBitmap.asImageBitmap()
            bitmapCache.put(key, imgBitmap)
            imgBitmap
        } catch (_: Throwable) {
            null
        }
    }
}
