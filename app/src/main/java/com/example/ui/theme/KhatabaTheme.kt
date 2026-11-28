package com.example.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object KhatabaColors {
    // الهوية البصرية الجديدة: البنفسجي الملكي والأرجواني العميق مع لمسات ذهبية ناعمة ووردية راقية
    val MagicPink = Color(0xFFD946EF)      // أرجواني وردي راقٍ وهادئ
    val MagicPurple = Color(0xFF7C3AED)    // بنفسجي ملكي أنيق
    val MagicDeep = Color(0xFF3B0764)      // بنفسجي عميق فاخر
    val RoyalGold = Color(0xFFEAB308)      // ذهبي ملكي ناعم
    val SoftGold = Color(0xFFFDE68A)       // ذهبي فاتح ناعم للنصوص والشارات
    val RoseSoft = Color(0xFFF472B6)       // وردي ناعم

    // ألوان إطارات البطاقات الراقية
    val FemaleBorder = Color(0xFFE879F9)
    val MaleBorder = Color(0xFF818CF8)
    val VipGoldBorder = Color(0xFFF59E0B)

    // ألوان الأزرار والشارات
    val SkyChatButton = Color(0xFF38BDF8)
    val VerifiedBlue = Color(0xFF38BDF8)
    val WhatsappGreen = Color(0xFF059669)
    val WhatsappBright = Color(0xFF10B981)

    // الوضع الداكن الملكي المتدرج (هادئ ومريح للعين)
    val DarkBgTop = Color(0xFF0D061A)
    val DarkBgMid = Color(0xFF160B2B)
    val DarkBgBottom = Color(0xFF0A0414)
    val DarkTextPrimary = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFFCBD5E1)
    val DarkSurfaceCard = Color(0xFF1B0E33)
    val DarkElevatedSurface = Color(0xFF241342)

    // الوضع الفاتح اللؤلؤي المتناسق
    val LightBgTop = Color(0xFFFAF5FF)
    val LightBgMid = Color(0xFFF5F0FF)
    val LightBgBottom = Color(0xFFFDF4FF)
    val LightTextPrimary = Color(0xFF1E1035)
    val LightTextSecondary = Color(0xFF5B21B6)
    val LightSurfaceCard = Color(0xFFFFFFFF)
    val LightElevatedSurface = Color(0xFFF3E8FF)

    // تدرج البطاقات الملكي الهادئ
    val CardTripleGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF25104A),
            Color(0xFF3B125E),
            Color(0xFF4C145C)
        ),
        start = Offset(0f, 0f),
        end = Offset(600f, 800f)
    )

    // تدرج الأزرار والعناصر الملكية البارزة
    val MagicHeaderBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF9333EA),
            Color(0xFF7E22CE),
            Color(0xFF581C87)
        ),
        start = Offset(0f, 0f),
        end = Offset(900f, 900f)
    )

    // تدرج زر المراسلة الراقي
    val ChatButtonGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFA855F7),
            Color(0xFF6D28D9)
        )
    )

    // تدرج ذهبي ناعم للخطابات والتمييز
    val GoldAccentBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFF59E0B),
            Color(0xFFD97706)
        )
    )

    // طبقة تعتيم متدرجة ناعمة فوق صور البطاقات لضمان وضوح النص العربي
    val CardPhotoBottomScrim = Brush.verticalGradient(
        0.0f to Color(0x180A0414),
        0.42f to Color(0x550D061A),
        0.74f to Color(0xCC110722),
        1.0f to Color(0xF20D051B)
    )

    fun screenBackgroundBrush(isDark: Boolean): Brush {
        return if (isDark) {
            Brush.verticalGradient(listOf(DarkBgTop, DarkBgMid, DarkBgBottom))
        } else {
            Brush.verticalGradient(listOf(LightBgTop, LightBgMid, LightBgBottom))
        }
    }

    fun surfaceCardColor(isDark: Boolean): Color =
        if (isDark) DarkSurfaceCard else LightSurfaceCard

    fun elevatedSurfaceColor(isDark: Boolean): Color =
        if (isDark) DarkElevatedSurface else LightElevatedSurface

    fun primaryTextColor(isDark: Boolean): Color =
        if (isDark) DarkTextPrimary else LightTextPrimary

    fun secondaryTextColor(isDark: Boolean): Color =
        if (isDark) DarkTextSecondary else LightTextSecondary

    fun subtleBorderColor(isDark: Boolean): Color =
        if (isDark) Color.White.copy(alpha = 0.10f) else MagicPurple.copy(alpha = 0.16f)
}
