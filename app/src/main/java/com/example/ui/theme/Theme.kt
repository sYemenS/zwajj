package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * نظام التصميم الموحد لمنصة وتطبيق «خطابة مسيار» بالهوية الملكية الراقية.
 */
object KhatabaTokens {
    val MagicPink = KhatabaColors.MagicPink
    val MagicPurple = KhatabaColors.MagicPurple
    val MagicDeep = KhatabaColors.MagicDeep

    val CardGradientStart = Color(0xFF25104A)
    val CardGradientMid = Color(0xFF3B125E)
    val CardGradientEnd = Color(0xFF4C145C)

    val CardBackgroundBrush: Brush = Brush.linearGradient(
        colors = listOf(CardGradientStart, CardGradientMid, CardGradientEnd)
    )

    val FemaleCardBorder = KhatabaColors.FemaleBorder
    val MaleCardBorder = KhatabaColors.MaleBorder
    val VipMatchmakerCardBorder = KhatabaColors.VipGoldBorder

    val DarkBackground = KhatabaColors.DarkBgTop
    val DarkSurface = KhatabaColors.DarkSurfaceCard
    val DarkOnSurface = KhatabaColors.DarkTextPrimary

    val LightBackground = KhatabaColors.LightBgTop
    val LightSurface = KhatabaColors.LightSurfaceCard
    val LightOnSurface = KhatabaColors.LightTextPrimary

    val FloatingBottomNavRadius = 24.dp
    const val CardTiltNegativeDeg = -1.2f
    const val CardTiltPositiveDeg = 1.2f

    fun cardBorderColor(isFemale: Boolean, isVipMatchmaker: Boolean): Color = when {
        isVipMatchmaker -> VipMatchmakerCardBorder
        isFemale -> FemaleCardBorder
        else -> MaleCardBorder
    }

    fun alternatingCardTilt(index: Int): Float =
        if (index % 2 == 0) CardTiltNegativeDeg else CardTiltPositiveDeg
}

private val KhatabaDarkColorScheme = darkColorScheme(
    primary = KhatabaTokens.MagicPurple,
    secondary = KhatabaTokens.MagicPink,
    tertiary = KhatabaTokens.VipMatchmakerCardBorder,
    background = KhatabaTokens.DarkBackground,
    surface = KhatabaTokens.DarkSurface,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = KhatabaTokens.DarkOnSurface,
    onSurface = KhatabaTokens.DarkOnSurface
)

private val KhatabaLightColorScheme = lightColorScheme(
    primary = KhatabaTokens.MagicPurple,
    secondary = KhatabaTokens.MagicPink,
    tertiary = KhatabaTokens.MagicDeep,
    background = KhatabaTokens.LightBackground,
    surface = KhatabaTokens.LightSurface,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = KhatabaTokens.LightOnSurface,
    onSurface = KhatabaTokens.LightOnSurface
)

@Composable
fun KhatabaMisyarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) KhatabaDarkColorScheme else KhatabaLightColorScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> KhatabaDarkColorScheme
            else -> KhatabaLightColorScheme
        }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
    }
}
