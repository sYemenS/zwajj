package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.MarriageProfile
import com.example.model.getCountryFlag
import com.example.ui.components.ExternalActions
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily

@Composable
fun ProfileSpotlightScreen(
    profile: MarriageProfile,
    isFavorite: Boolean,
    isDarkMode: Boolean,
    canEditOrDelete: Boolean,
    isAdmin: Boolean = false,
    isPhotoUpdating: Boolean = false,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenInternalChat: () -> Unit,
    onRequireAuthBeforeAction: (() -> Unit) -> Unit,
    onReportProfile: (String) -> Unit,
    onEditProfile: () -> Unit,
    onDeleteProfile: () -> Unit,
    onQuickChangePhoto: (Uri) -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onTogglePhotoPrivacy: () -> Unit = {},
    onToggleVerification: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var showPhotoZoomDialog by remember { mutableStateOf(false) }
    var showPhotoPermissionModal by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onQuickChangePhoto(uri)
        }
    }

    val safeAvatar = profile.getSafeAvatarUrl()
    val isPublicPhoto = profile.isPublicRealPhoto && safeAvatar.isNotBlank()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val surfaceColor = KhatabaColors.surfaceCardColor(isDarkMode)
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    val heroBorderColor = when {
        profile.isMatchmakerSupervised -> KhatabaColors.VipGoldBorder.copy(alpha = 0.8f)
        profile.effectiveFemale -> KhatabaColors.FemaleBorder.copy(alpha = 0.7f)
        else -> KhatabaColors.MaleBorder.copy(alpha = 0.7f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KhatabaColors.screenBackgroundBrush(isDarkMode))
    ) {
        // 1. الشريط العلوي المندمج: زر رجوع أنيق + أزرار الحفظ والمشاركة والإبلاغ
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTop + 10.dp, start = 16.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (isDarkMode) Color.White.copy(alpha = 0.08f)
                        else KhatabaColors.MagicPurple.copy(alpha = 0.12f)
                    )
                    .border(1.dp, subtleBorder, RoundedCornerShape(50))
                    .clickable { onBack() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("spotlight_back_button")
            ) {
                Text(
                    text = "← رجوع",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SpotlightTopCircleAction(
                    emoji = if (isFavorite) "💖" else "🤍",
                    isDarkMode = isDarkMode,
                    onClick = onToggleFavorite,
                    tag = "spotlight_fav_button"
                )
                SpotlightTopCircleAction(
                    emoji = "📤",
                    isDarkMode = isDarkMode,
                    onClick = { ExternalActions.shareOrCopyProfile(context, profile) },
                    tag = "spotlight_share_button"
                )
                SpotlightTopCircleAction(
                    emoji = "🚩",
                    isDarkMode = isDarkMode,
                    onClick = { showReportDialog = true },
                    tag = "spotlight_report_button"
                )
            }
        }

        // 2. مساحة المحتوى القابلة للتمرير (لا يغطيها شريط التواصل الثابت في الأسفل)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            // أ. الصورة الشخصية في الأعلى بحجم مناسب مع الاسم والموقع تحتها مباشرة
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(surfaceColor)
                    .border(1.3.dp, heroBorderColor, RoundedCornerShape(24.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(KhatabaColors.CardTripleGradient)
                ) {
                    if (isPublicPhoto) {
                        ProfilePhotoView(
                            avatarUrl = safeAvatar,
                            contentDescription = profile.name,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { showPhotoZoomDialog = true },
                            maxDimensionPx = 960
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC120723))
                                    )
                                )
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(1.5.dp, heroBorderColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (profile.photoPrivacy == "hidden") "🔒" else if (profile.effectiveFemale) "👰‍♀️" else "🤵‍♂️",
                                    fontSize = 34.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (profile.photoPrivacy == "hidden") {
                                    if (profile.isMatchmakerSupervised) "الصورة محفوظة لدى الخاطبة المعتمدة وتُعرض للجادين"
                                    else "الصورة محمية ومخفية بناءً على رغبة صاحب الملف"
                                } else {
                                    profile.genderTitle
                                },
                                fontFamily = TajawalFontFamily,
                                color = KhatabaColors.SoftGold,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // شارات الترويسة العلوية
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.52f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "ملف #${profile.id}",
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (profile.isMatchmakerSupervised) KhatabaColors.RoyalGold else KhatabaColors.MagicPurple)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (profile.isMatchmakerSupervised) "👑 طلب خطابة معتمدة" else "👤 ملف عضو شخصي",
                                fontFamily = CairoFontFamily,
                                color = if (profile.isMatchmakerSupervised) Color(0xFF1E1035) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // زر تغيير الصورة الفوري للإدارة أو صاحب الملف في الزاوية المقابلة
                    if (canEditOrDelete) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xDD0284C7))
                                .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(50))
                                .clickable(enabled = !isPhotoUpdating) {
                                    quickPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("spotlight_quick_change_photo_button")
                        ) {
                            if (isPhotoUpdating) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "جاري الرفع...",
                                        fontFamily = CairoFontFamily,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Text(
                                    text = "📷 تغيير الصورة",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // زر تكبير الصورة أو طلب الاطلاع عليها في زاوية الصورة
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(
                                1.dp,
                                if (isPublicPhoto) Color.White.copy(alpha = 0.35f)
                                else KhatabaColors.SoftGold.copy(alpha = 0.65f),
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                if (isPublicPhoto) {
                                    showPhotoZoomDialog = true
                                } else {
                                    onRequireAuthBeforeAction {
                                        showPhotoPermissionModal = true
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("spotlight_photo_action_button")
                    ) {
                        Text(
                            text = if (isPublicPhoto) "🖼️ تكبير الصورة" else "🔒 طلب عرض الصورة",
                            fontFamily = CairoFontFamily,
                            color = if (isPublicPhoto) Color.White else KhatabaColors.SoftGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // الاسم والعمر والدولة تحت الصورة مباشرة بوضوح وفخامة
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = profile.name,
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (profile.isVerified) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(KhatabaColors.VerifiedBlue),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "✓",
                                        color = Color(0xFF0F172A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(KhatabaColors.MagicPurple.copy(alpha = 0.16f))
                                .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${profile.age} سنة",
                                fontFamily = CairoFontFamily,
                                color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    val flag = getCountryFlag(profile.country)
                    Text(
                        text = "$flag ${profile.country} • ${profile.region}",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ب. المجموعة الأولى: المعلومات الأساسية بعناوين صغيرة وأيقونات بسيطة
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(surfaceColor)
                    .border(1.dp, subtleBorder, RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "✨", fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "المعلومات الأساسية",
                        fontFamily = CairoFontFamily,
                        color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProfileFactItem(
                        icon = "💍",
                        label = "نوع الزواج",
                        value = profile.marriageType,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileFactItem(
                        icon = "👤",
                        label = "الحالة الاجتماعية",
                        value = profile.maritalStatus,
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProfileFactItem(
                        icon = "📏",
                        label = "الطول والوزن",
                        value = "${profile.height} سم • ${profile.weight} كجم",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileFactItem(
                        icon = "🛡️",
                        label = "الجهة الناشرة",
                        value = if (profile.isMatchmakerSupervised) {
                            profile.matchmakerName.ifBlank { "خطابة معتمدة" }
                        } else {
                            "عضو مسجل"
                        },
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = subtleBorder
                )

                // ج. المجموعة الثانية: المواصفات والنبذة الشخصية
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "📝", fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "المواصفات والنبذة الشخصية",
                        fontFamily = CairoFontFamily,
                        color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = profile.bio.ifBlank { "طلب زواج شرعي موثق ومعتمد، التواصل للجادين فقط." },
                    fontFamily = TajawalFontFamily,
                    color = textPrimary,
                    fontSize = 14.5.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            if (canEditOrDelete) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isDarkMode) Color(0xFF1D0F36) else Color(0xFFF5F3FF))
                        .border(1.dp, KhatabaColors.RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isAdmin) "🛡️ تحكم الإدارة الكامل بهذا الطلب" else "⚙️ إدارة طلبك",
                        fontFamily = CairoFontFamily,
                        color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0284C7).copy(alpha = 0.2f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .clickable(enabled = !isPhotoUpdating) {
                                    quickPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("spotlight_bar_change_photo_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isPhotoUpdating) "جاري رفع الصورة..." else "📷 تغيير الصورة",
                                fontFamily = CairoFontFamily,
                                color = if (isDarkMode) Color(0xFF7DD3FC) else Color(0xFF0369A1),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF7C3AED).copy(alpha = 0.2f))
                                .border(1.dp, Color(0xFFA78BFA).copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .clickable { onEditProfile() }
                                .testTag("spotlight_edit_profile_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✏️ تعديل كامل",
                                fontFamily = CairoFontFamily,
                                color = if (isDarkMode) Color(0xFFDDD6FE) else Color(0xFF5B21B6),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .clickable { onTogglePhotoPrivacy() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (profile.photoPrivacy == "hidden") "🖼️ إظهار الصورة" else "🔒 تمويه الصورة",
                                    fontFamily = CairoFontFamily,
                                    color = if (isDarkMode) Color(0xFFFCD34D) else Color(0xFFB45309),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (safeAvatar.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF94A3B8).copy(alpha = 0.16f))
                                        .border(1.dp, Color(0xFF94A3B8).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isPhotoUpdating) { onRemovePhoto() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "🚫 إزالة الصورة",
                                        fontFamily = CairoFontFamily,
                                        color = if (isDarkMode) Color(0xFFE2E8F0) else Color(0xFF334155),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF10B981).copy(alpha = 0.16f))
                                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                        .clickable { onToggleVerification() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (profile.isVerified) "إلغاء التوثيق" else "✓ توثيق",
                                        fontFamily = CairoFontFamily,
                                        color = Color(0xFF34D399),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .clickable { showDeleteConfirmDialog = true }
                            .testTag("spotlight_delete_profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🗑️ حذف الطلب نهائياً",
                            fontFamily = CairoFontFamily,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // 3. شريط التواصل الثابت في أسفل الشاشة (لا يغطي المحتوى أبداً)
        val targetPhone = profile.resolveTargetWhatsappPhone()
        val showWhatsappBtn = targetPhone.isNotBlank() && (!profile.chatOnly || profile.isMatchmakerSupervised)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isDarkMode) Color(0xFF130824) else Color.White)
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = subtleBorder, thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .shadow(4.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { onOpenInternalChat() }
                        .testTag("spotlight_internal_chat_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "💬 بدء المحادثة",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showWhatsappBtn) {
                    Box(
                        modifier = Modifier
                            .weight(0.95f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KhatabaColors.WhatsappGreen)
                            .clickable {
                                ExternalActions.openWhatsAppForProfileInquiry(context, profile)
                            }
                            .testTag("spotlight_whatsapp_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📱 واتساب",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showPhotoZoomDialog && isPublicPhoto) {
        Dialog(onDismissRequest = { showPhotoZoomDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF140726))
                    .border(1.2.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ProfilePhotoView(
                    avatarUrl = safeAvatar,
                    contentDescription = profile.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    maxDimensionPx = 1080
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { showPhotoZoomDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = KhatabaColors.MagicPurple)
                ) {
                    Text("إغلاق", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPhotoPermissionModal) {
        Dialog(onDismissRequest = { showPhotoPermissionModal = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF170B2C))
                    .border(1.2.dp, KhatabaColors.RoyalGold.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(KhatabaColors.RoyalGold.copy(alpha = 0.16f))
                        .border(1.5.dp, KhatabaColors.RoyalGold, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🔒", fontSize = 28.sp)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "صورة شخصية محمية",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (profile.isMatchmakerSupervised) {
                        "حفاظاً على الخصوصية الشرعية، الصورة محفوظة لدى الخاطبة المعتمدة ويتم عرضها للجادين فقط عبر الواتساب"
                    } else {
                        "حفاظاً على الخصوصية، قام صاحب الطلب بإخفاء الصورة الشخصية. يمكنك التواصل معه عبر المراسلة الداخلية."
                    },
                    fontFamily = TajawalFontFamily,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    lineHeight = 22.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                val targetPhoneForPhoto = profile.resolveTargetWhatsappPhone()
                if (targetPhoneForPhoto.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KhatabaColors.WhatsappGreen)
                            .clickable {
                                showPhotoPermissionModal = false
                                ExternalActions.openWhatsAppForPhotoPermission(context, profile)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📱 طلب الإذن بعرض الصورة عبر واتساب",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                TextButton(onClick = { showPhotoPermissionModal = false }) {
                    Text("إغلاق", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1))
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text("🗑️ حذف الطلب #${profile.id}", fontFamily = CairoFontFamily, color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل تريد حذف الطلب #${profile.id} (${profile.name}) نهائياً من قاعدة البيانات؟",
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFE2E8F0)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("تأكيد الحذف", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = Color.White)
                }
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text("🚩 إبلاغ عن الملف #${profile.id}", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل تود إرسال بلاغ للإدارة لمراجعة بيانات هذا الملف؟",
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFE2E8F0)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReportDialog = false
                        onReportProfile("إبلاغ عن مخالفة في الطلب #${profile.id}")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("إرسال البلاغ", fontFamily = CairoFontFamily, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun SpotlightTopCircleAction(
    emoji: String,
    isDarkMode: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (isDarkMode) Color.White.copy(alpha = 0.08f) else Color.White)
            .border(1.dp, KhatabaColors.subtleBorderColor(isDarkMode), CircleShape)
            .clickable { onClick() }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(text = emoji, fontSize = 15.sp)
    }
}

@Composable
private fun ProfileFactItem(
    icon: String,
    label: String,
    value: String,
    textPrimary: Color,
    textSecondary: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = icon, fontSize = 11.5.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontFamily = TajawalFontFamily,
                color = textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            fontFamily = CairoFontFamily,
            color = textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
