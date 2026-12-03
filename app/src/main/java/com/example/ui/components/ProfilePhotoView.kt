package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size
import com.example.data.ImageUtils
import com.example.model.MarriageProfile
import com.example.ui.theme.KhatabaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

@Composable
fun ProfilePhotoView(
    avatarUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxDimensionPx: Int = 512
) {
    val rawTrimmed = avatarUrl.trim()
    if (rawTrimmed.isBlank()) return

    val cleanUrl = remember(rawTrimmed) {
        when {
            rawTrimmed.startsWith("data:image/", ignoreCase = true) -> rawTrimmed
            rawTrimmed.startsWith("https://", ignoreCase = true) ||
                rawTrimmed.startsWith("http://", ignoreCase = true) ||
                rawTrimmed.startsWith("content://", ignoreCase = true) ||
                rawTrimmed.startsWith("file://", ignoreCase = true) -> rawTrimmed
            rawTrimmed.startsWith("/9j/") -> "data:image/jpeg;base64,$rawTrimmed"
            rawTrimmed.startsWith("iVBOR") -> "data:image/png;base64,$rawTrimmed"
            rawTrimmed.startsWith("UklGR") -> "data:image/webp;base64,$rawTrimmed"
            rawTrimmed.contains("/") -> com.example.media.MediaManager.buildPublicUrlFromStoragePath(rawTrimmed)
            else -> rawTrimmed
        }
    }
    if (cleanUrl.isBlank()) return

    val safeMaxDim = maxDimensionPx.coerceAtLeast(96)

    if (cleanUrl.startsWith("data:image/", ignoreCase = true)) {
        val initialCached = remember(cleanUrl, safeMaxDim) {
            ImageUtils.getCachedBitmap(cleanUrl, safeMaxDim)
        }
        val decodedBitmap by produceState(initialValue = initialCached, key1 = cleanUrl, key2 = safeMaxDim) {
            if (value == null) {
                value = withContext(Dispatchers.Default) {
                    ImageUtils.decodeDataUriToImageBitmap(cleanUrl, maxDimension = safeMaxDim)
                }
            }
        }
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap!!,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        } else {
            Box(
                modifier = modifier.background(Color(0xFF1F1137)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = KhatabaColors.SoftGold,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    } else if (
        cleanUrl.startsWith("https://", ignoreCase = true) ||
            cleanUrl.startsWith("http://", ignoreCase = true) ||
            cleanUrl.startsWith("content://", ignoreCase = true) ||
            cleanUrl.startsWith("file://", ignoreCase = true)
    ) {
        val context = LocalContext.current
        val imageRequest = remember(cleanUrl, safeMaxDim, context) {
            ImageRequest.Builder(context)
                .data(cleanUrl)
                .diskCacheKey(cleanUrl)
                .memoryCacheKey("${cleanUrl}_$safeMaxDim")
                .size(Size(safeMaxDim, safeMaxDim))
                .precision(Precision.INEXACT)
                .scale(Scale.FILL)
                .allowRgb565(true)
                .apply {
                    if (cleanUrl.contains(".supabase.co/storage/", ignoreCase = true)) {
                        addHeader("apikey", com.example.supabase.SupabaseClient.supabaseAnonKey)
                    }
                }
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .build()
        }

        var painterState by remember(cleanUrl, safeMaxDim) {
            mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
        }

        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onState = { painterState = it },
                modifier = Modifier.fillMaxSize()
            )
            when (painterState) {
                is AsyncImagePainter.State.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1F1137)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = KhatabaColors.SoftGold,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                is AsyncImagePainter.State.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1F1137)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "👤",
                            fontSize = 22.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

object ExternalActions {
    const val SUPPORT_WHATSAPP_NUMBER = "966556164209"
    const val SUPPORT_WHATSAPP_DISPLAY = "00966556164209"

    fun openWhatsAppForProfileInquiry(context: Context, profile: MarriageProfile) {
        val targetPhone = profile.resolveTargetWhatsappPhone()
        if (targetPhone.isBlank()) return
        val message = "مرحباً، أود الاستفسار عن الطلب رقم: [#${profile.id}] - (${profile.genderTitle}) - الحالة: ${profile.maritalStatus} - العمر: ${profile.age} سنة - الدولة: ${profile.country} - المنطقة: ${profile.region}"
        openWhatsAppUrl(context, targetPhone, message)
    }

    fun openWhatsAppForPhotoPermission(context: Context, profile: MarriageProfile) {
        val targetPhone = profile.resolveTargetWhatsappPhone()
        if (targetPhone.isBlank()) return
        val message = "مرحباً، أود طلب الإذن بعرض الصورة الشخصية للطلب رقم #${profile.id} (${profile.name})"
        openWhatsAppUrl(context, targetPhone, message)
    }

    fun openWhatsAppUrl(context: Context, phoneDigits: String, textMessage: String) {
        try {
            val cleanPhone = phoneDigits.replace(Regex("[^0-9]"), "").removePrefix("00").ifBlank { SUPPORT_WHATSAPP_NUMBER }
            val encodedText = URLEncoder.encode(textMessage, "UTF-8")
            val url = "https://wa.me/$cleanPhone?text=$encodedText"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun shareOrCopyProfile(context: Context, profile: MarriageProfile) {
        val shareText = """
            💍 منصة خطابة مسيار ومعلن 👑
            الطلب رقم: #${profile.id} (${profile.genderTitle})
            الاسم: ${profile.name}
            العمر: ${profile.age} سنة | الحالة: ${profile.maritalStatus}
            الدولة: ${profile.country} - ${profile.region}
            نوع الزواج: ${profile.marriageType}
            المواصفات: ${profile.bio}
            الرابط الرسمي: https://khataba-misyar.ai.studio
        """.trimIndent()
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            context.startActivity(Intent.createChooser(sendIntent, "مشاركة الطلب #${profile.id}"))
        } catch (_: Exception) {}
    }

    fun openGooglePlayStoreReview(context: Context) {
        val packageId = context.packageName
        try {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageId")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$packageId")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
            } catch (_: Exception) {}
        }
    }
}
