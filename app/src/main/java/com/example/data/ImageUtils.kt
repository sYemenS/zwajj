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

    /**
     * فك تشفير سجلات الصور القديمة (data:image/...;base64,...) لعرضها في الواجهة.
     */
    fun decodeDataUriToImageBitmap(dataUri: String): ImageBitmap? {
        if (!dataUri.startsWith("data:image/")) return null
        val key = dataUri.hashCode()
        bitmapCache.get(key)?.let { return it }
        return try {
            val commaIndex = dataUri.indexOf(',')
            if (commaIndex == -1) return null
            val base64Part = dataUri.substring(commaIndex + 1)
            val decodedBytes = Base64.decode(base64Part, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size) ?: return null
            val imgBitmap = bitmap.asImageBitmap()
            bitmapCache.put(key, imgBitmap)
            imgBitmap
        } catch (_: Exception) {
            null
        }
    }
}
