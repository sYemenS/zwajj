package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MarriageProfile
import com.example.model.getCountryFlag
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily

/**
 * بطاقة الأشخاص وطلبات الزواج بتصميم عصري يبرز الصورة في الجزء العلوي مع تدرج خفيف للاسم والعمر،
 * ويضع المدينة والمعلومات المختصرة وأزرار (فتح الملف + التواصل + المفضلة) في قاعدة أنيقة دون تغطية الصورة.
 */
@Composable
fun ProfileMagicCard(
    profile: MarriageProfile,
    isFavorite: Boolean,
    isAdmin: Boolean = false,
    isPhotoUpdating: Boolean = false,
    onCardClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onMessageClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onAdminChangePhoto: () -> Unit = {},
    onAdminEditClick: () -> Unit = {},
    onAdminDeleteClick: () -> Unit = {}
) {
    val isMatchmakerRequest = profile.isMatchmakerSupervised
    val borderColor = when {
        isMatchmakerRequest -> KhatabaColors.VipGoldBorder.copy(alpha = 0.78f)
        profile.effectiveFemale -> KhatabaColors.FemaleBorder.copy(alpha = 0.65f)
        else -> KhatabaColors.MaleBorder.copy(alpha = 0.65f)
    }

    val safeAvatar = profile.getSafeAvatarUrl()
    val showPublicPhoto = profile.isPublicRealPhoto && safeAvatar.isNotBlank()
    val cardShape = RoundedCornerShape(22.dp)
    val showWhatsAppBtn = (!profile.chatOnly && profile.whatsappNumber.isNotBlank()) ||
        (isMatchmakerRequest && profile.resolveTargetWhatsappPhone().isNotBlank())

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .shadow(
                elevation = 7.dp,
                shape = cardShape,
                ambientColor = borderColor.copy(alpha = 0.30f),
                spotColor = borderColor.copy(alpha = 0.30f)
            )
            .clip(cardShape)
            .background(Color(0xFF160B2B))
            .border(width = 1.2.dp, color = borderColor, shape = cardShape)
            .clickable { onCardClick() }
            .testTag("profile_card_${profile.id}")
    ) {
        // 1. الجزء العلوي (158.dp): الصورة الواضحة مع تدرج خفيف أسفلها لعرض الاسم والعمر فقط دون تغطية الوجه
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .background(KhatabaColors.CardTripleGradient)
        ) {
            if (showPublicPhoto) {
                ProfilePhotoView(
                    avatarUrl = safeAvatar,
                    contentDescription = profile.name,
                    modifier = Modifier.fillMaxSize(),
                    maxDimensionPx = 420
                )
            } else {
                // عرض رمزي أنيق وهادئ عند عدم وجود صورة عامة
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.2.dp, borderColor.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                profile.hasRealPhoto && profile.photoPrivacy == "hidden" -> "🔒"
                                profile.effectiveFemale -> "👰‍♀️"
                                else -> "🤵‍♂️"
                            },
                            fontSize = 24.sp
                        )
                    }
                }
            }

            // تدرج سفلي خفيف أسفل الصورة فقط لإبراز الاسم والعمر بوضوح تام
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xCC120723),
                                Color(0xF5160B2B)
                            )
                        )
                    )
            )

            // الشريط العلوي فوق الصورة: شارة نوع الطلب + زر المفضلة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badgeBg = if (isMatchmakerRequest) KhatabaColors.RoyalGold else Color(0xAA140826)
                val badgeBorder = if (isMatchmakerRequest) KhatabaColors.SoftGold else borderColor.copy(alpha = 0.6f)
                val badgeText = if (isMatchmakerRequest) "👑 طلب خطابة" else "👤 ملف شخصي"
                val badgeTextColor = if (isMatchmakerRequest) Color(0xFF1A0E2E) else Color.White

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(badgeBg)
                        .border(0.8.dp, badgeBorder, RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        fontFamily = CairoFontFamily,
                        color = badgeTextColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (isAdmin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xDD0284C7))
                                .border(0.8.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                .clickable(enabled = !isPhotoUpdating) { onAdminChangePhoto() }
                                .testTag("admin_card_photo_btn_${profile.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPhotoUpdating) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else {
                                Text(text = "📷", fontSize = 12.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xDD7C3AED))
                                .border(0.8.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                .clickable { onAdminEditClick() }
                                .testTag("admin_card_edit_btn_${profile.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "✏️", fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xDDEF4444))
                                .border(0.8.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                                .clickable { onAdminDeleteClick() }
                                .testTag("admin_card_delete_btn_${profile.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "🗑️", fontSize = 11.5.sp)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0x99120723))
                            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable { onFavoriteClick() }
                            .testTag("fav_btn_${profile.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFavorite) "💖" else "🤍",
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // الاسم + التوثيق + العمر على التدرج الخفيف أسفل الصورة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = profile.name,
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (profile.isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(KhatabaColors.VerifiedBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✓",
                                color = Color(0xFF0F172A),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${profile.age} سنة",
                        fontFamily = CairoFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2. القاعدة السفلية للبطاقة (118.dp): الدولة والمدينة + معلومات مختصرة + زر فتح الملف والتواصل
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF160B2B))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                val flag = getCountryFlag(profile.country)
                Text(
                    text = "$flag ${profile.country} • ${profile.region}",
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFE2E8F0),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                // معلومات مختصرة (الحالة الاجتماعية + نوع الزواج أو اسم الخطابة)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = profile.maritalStatus,
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFCBD5E1),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (isMatchmakerRequest) KhatabaColors.RoyalGold.copy(alpha = 0.16f)
                                else KhatabaColors.MagicPurple.copy(alpha = 0.16f)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isMatchmakerRequest && profile.matchmakerName.isNotBlank()) {
                                profile.matchmakerName
                            } else {
                                profile.marriageType
                            },
                            fontFamily = TajawalFontFamily,
                            color = if (isMatchmakerRequest) KhatabaColors.SoftGold else Color(0xFFD8B4FE),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // أزرار البطاقة: زر فتح الملف واضح دائماً + زر المراسلة الداخلية + زر واتساب عند توفره
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(0.8.dp, KhatabaColors.SoftGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .clickable { onCardClick() }
                        .testTag("card_open_profile_btn_${profile.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "فتح الملف",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(10.dp))
                        .clickable { onMessageClick() }
                        .testTag("card_chat_btn_${profile.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "💬",
                        fontSize = 13.sp
                    )
                }

                if (showWhatsAppBtn) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(KhatabaColors.WhatsappGreen.copy(alpha = 0.22f))
                            .border(0.8.dp, KhatabaColors.WhatsappBright.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { onWhatsAppClick() }
                            .testTag("card_whatsapp_btn_${profile.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📱",
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
