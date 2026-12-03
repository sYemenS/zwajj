package com.example.data

import android.content.Context
import android.graphics.Bitmap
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
 * تحتفظ هذه الوحدة بدالة فك تشفير سجلات Base64 القديمة مع تقليل الأبعاد (inSampleSize) والذاكرة المؤقتة.
 */
object ImageUtils {

    private val bitmapCache = object : LruCache<Int, ImageBitmap>(48) {}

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

    private const val MAX_IMAGE_DIMENSION = 720

    fun calculateInSampleSize(outWidth: Int, outHeight: Int, maxDimension: Int): Int {
        var sampleSize = 1
        val safeMax = maxDimension.coerceAtLeast(64)
        if (outHeight > safeMax || outWidth > safeMax) {
            val halfHeight = outHeight / 2
            val halfWidth = outWidth / 2
            while ((halfHeight / sampleSize) >= safeMax || (halfWidth / sampleSize) >= safeMax) {
                sampleSize *= 2
            }
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun cacheKey(dataUri: String, maxDimension: Int): Int {
        return 31 * dataUri.hashCode() + maxDimension
    }

    fun getCachedBitmap(dataUri: String, maxDimension: Int = MAX_IMAGE_DIMENSION): ImageBitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        return bitmapCache.get(cacheKey(dataUri, maxDimension))
    }

    /**
     * فك تشفير سجلات الصور القديمة (data:image/...;base64,...) على مرحلتين باستخدام inSampleSize لتقليل استهلاك الذاكرة.
     */
    fun decodeDataUriToImageBitmap(
        dataUri: String,
        maxDimension: Int = MAX_IMAGE_DIMENSION
    ): ImageBitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val safeMax = maxDimension.coerceAtLeast(64)
        val key = cacheKey(dataUri, safeMax)
        bitmapCache.get(key)?.let { return it }
        return try {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex == -1) return null
            val header = dataUri.substring(0, commaIndex)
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
            val isPng = header.contains("png", ignoreCase = true)
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(rawWidth, rawHeight, safeMax)
                inPreferredConfig = if (isPng) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            }
            val decodedBitmap = BitmapFactory.decodeByteArray(
                decodedBytes,
                0,
                decodedBytes.size,
                decodeOptions
            ) ?: return null

            val finalBitmap = if (decodedBitmap.width > safeMax || decodedBitmap.height > safeMax) {
                val scale = safeMax.toFloat() / maxOf(decodedBitmap.width, decodedBitmap.height)
                val targetWidth = (decodedBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetHeight = (decodedBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decodedBitmap, targetWidth, targetHeight, true)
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
