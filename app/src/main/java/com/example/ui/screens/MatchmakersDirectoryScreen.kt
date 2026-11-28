package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ARAB_COUNTRIES_19
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.ui.components.ExternalActions
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily

@Composable
fun MatchmakersDirectoryScreen(
    matchmakers: List<MatchmakerAccount>,
    allProfiles: List<MarriageProfile>,
    followedMatchmakers: Set<String> = emptySet(),
    isDarkMode: Boolean,
    onSelectMatchmakerRequests: (String) -> Unit,
    onToggleFollowMatchmaker: (String) -> Unit = {},
    onOpenInternalChatWithMatchmaker: ((MatchmakerAccount, MarriageProfile?) -> Unit)? = null,
    onOpenMatchmakerLogin: () -> Unit,
    onRequireAuthBeforeAction: ((() -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val surfaceColor = KhatabaColors.surfaceCardColor(isDarkMode)
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    var searchQuery by remember { mutableStateOf("") }
    var selectedCountryFilter by remember { mutableStateOf("") }
    var showOnlyFollowed by remember { mutableStateOf(false) }

    val distinctMatchmakers = remember(matchmakers, allProfiles, searchQuery, selectedCountryFilter, showOnlyFollowed, followedMatchmakers) {
        val base = matchmakers.distinctBy { it.cleanId }
        base.filter { mm ->
            val mmProfiles = allProfiles.filter {
                it.matchmakerUsername.equals(mm.cleanId, ignoreCase = true) ||
                    it.matchmakerName.equals(mm.displayName, ignoreCase = true)
            }
            val matchesSearch = searchQuery.isBlank() ||
                mm.displayName.contains(searchQuery.trim(), ignoreCase = true) ||
                mm.cleanId.contains(searchQuery.trim(), ignoreCase = true) ||
                mmProfiles.any {
                    it.country.contains(searchQuery.trim(), ignoreCase = true) ||
                        it.region.contains(searchQuery.trim(), ignoreCase = true)
                }

            val matchesCountry = selectedCountryFilter.isBlank() ||
                mmProfiles.any { it.country == selectedCountryFilter }

            val matchesFollowed = !showOnlyFollowed || (mm.cleanId in followedMatchmakers)

            matchesSearch && matchesCountry && matchesFollowed
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. ترويسة دليل الخطابات الأنيقة وغير المزدحمة
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(KhatabaColors.CardTripleGradient)
                    .border(1.2.dp, KhatabaColors.VipGoldBorder.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(KhatabaColors.RoyalGold.copy(alpha = 0.18f))
                                .border(1.2.dp, KhatabaColors.SoftGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "👑", fontSize = 21.sp)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "دليل الخطابات المعتمدات",
                                fontFamily = CairoFontFamily,
                                color = KhatabaColors.SoftGold,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${distinctMatchmakers.size} خطابة ووسيطة موثقة في المنصة",
                                fontFamily = TajawalFontFamily,
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KhatabaColors.RoyalGold)
                            .clickable { onOpenMatchmakerLogin() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🔑 بوابة الخطابات",
                            fontFamily = CairoFontFamily,
                            color = Color(0xFF1E1035),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                            .clickable {
                                ExternalActions.openWhatsAppUrl(
                                    context,
                                    "966556164209",
                                    "السلام عليكم، أرغب في الانضمام كخطابة معتمدة في منصة خطابة مسيار والاتفاق مع الإدارة لإصدار اسم مستخدم وكلمة مرور خاصة بي."
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "📲 طلب اعتماد خطابة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. البحث وفلاتر الخطابات (الدولة + المتابَعات)
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(surfaceColor)
                        .border(1.dp, subtleBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔍", fontSize = 14.5.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "ابحث باسم الخطابة أو الدولة أو المدينة...",
                                    fontFamily = TajawalFontFamily,
                                    color = textSecondary.copy(alpha = 0.72f),
                                    fontSize = 12.5.sp
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = TajawalFontFamily,
                                    color = textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(KhatabaColors.MagicPink),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = KhatabaColors.MagicPink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { searchQuery = "" }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selectedCountryFilter.isEmpty() && !showOnlyFollowed) KhatabaColors.MagicPurple else surfaceColor)
                            .border(1.dp, subtleBorder, RoundedCornerShape(50))
                            .clickable {
                                selectedCountryFilter = ""
                                showOnlyFollowed = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "الكل",
                            fontFamily = CairoFontFamily,
                            color = if (selectedCountryFilter.isEmpty() && !showOnlyFollowed) Color.White else textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (followedMatchmakers.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (showOnlyFollowed) KhatabaColors.MagicPink else surfaceColor)
                                .border(1.dp, subtleBorder, RoundedCornerShape(50))
                                .clickable { showOnlyFollowed = !showOnlyFollowed }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "🔔 المتابَعات",
                                fontFamily = CairoFontFamily,
                                color = if (showOnlyFollowed) Color.White else textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    for (c in ARAB_COUNTRIES_19) {
                        val isSel = selectedCountryFilter == c.name
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isSel) KhatabaColors.MagicPurple else surfaceColor)
                                .border(1.dp, subtleBorder, RoundedCornerShape(50))
                                .clickable { selectedCountryFilter = if (isSel) "" else c.name }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = c.labelWithFlag,
                                fontFamily = TajawalFontFamily,
                                color = if (isSel) Color.White else textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (distinctMatchmakers.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(surfaceColor)
                        .border(1.dp, subtleBorder, RoundedCornerShape(20.dp))
                        .padding(vertical = 36.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "👑", fontSize = 36.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (searchQuery.isNotBlank() || selectedCountryFilter.isNotBlank() || showOnlyFollowed) {
                            "لا توجد خطابة مطابقة للفلتر المحدد"
                        } else {
                            "لا توجد حسابات خطابات مسجلة للعرض حالياً"
                        },
                        fontFamily = CairoFontFamily,
                        color = textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "يمكنك طلب اعتماد حساب خطابة جديدة أو إعادة ضبط الفلتر.",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 3. بطاقات الخطابات الاحترافية (الصورة، الاسم، الدولة/المدن، النبذة المختصرة، عدد الحالات، عرض الملفات، والتواصل)
        items(distinctMatchmakers, key = { it.cleanId }) { mm ->
            val mmProfiles = remember(mm, allProfiles) {
                allProfiles.filter {
                    it.matchmakerUsername.equals(mm.cleanId, ignoreCase = true) ||
                        it.matchmakerName.equals(mm.displayName, ignoreCase = true)
                }
            }
            val requestCount = mmProfiles.size
            val topLocations = remember(mmProfiles) {
                mmProfiles.map { "${it.country} (${it.region})" }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(2)
                    .joinToString(" • ")
            }
            val previewAvatar = remember(mmProfiles) {
                mmProfiles.firstOrNull { it.isPublicRealPhoto && it.getSafeAvatarUrl().isNotBlank() }?.getSafeAvatarUrl() ?: ""
            }
            val briefBio = remember(mm, mmProfiles, topLocations) {
                if (topLocations.isNotBlank()) {
                    "خطابة معتمدة تشرف على التوفيق الشرعي في $topLocations."
                } else {
                    "خطابة ووسيطة زواج معتمدة وموثقة لدى إدارة المنصة."
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(surfaceColor)
                    .border(1.dp, KhatabaColors.VipGoldBorder.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(KhatabaColors.MagicHeaderBrush)
                                .border(1.5.dp, KhatabaColors.SoftGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (previewAvatar.isNotBlank()) {
                                ProfilePhotoView(
                                    avatarUrl = previewAvatar,
                                    contentDescription = mm.displayName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(text = "👑", fontSize = 23.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = mm.displayName,
                                    fontFamily = CairoFontFamily,
                                    color = textPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(KhatabaColors.VerifiedBlue),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("✓", color = Color(0xFF0F172A), fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Text(
                                text = if (topLocations.isNotBlank()) "📍 $topLocations" else "خطابة معتمدة • @${mm.cleanId}",
                                fontFamily = TajawalFontFamily,
                                color = textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // شارة عدد الطلبات + زر المتابعة
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(KhatabaColors.RoyalGold.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "$requestCount طلب",
                                fontFamily = CairoFontFamily,
                                color = if (isDarkMode) KhatabaColors.SoftGold else Color(0xFF92400E),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val isFollowed = mm.cleanId in followedMatchmakers
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isFollowed) KhatabaColors.MagicPurple
                                    else Color.Transparent
                                )
                                .border(
                                    1.dp,
                                    if (isFollowed) KhatabaColors.SoftGold else subtleBorder,
                                    RoundedCornerShape(50)
                                )
                                .clickable { onToggleFollowMatchmaker(mm.cleanId) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isFollowed) "✓ متابَعة" else "+ متابعة",
                                fontFamily = CairoFontFamily,
                                color = if (isFollowed) Color.White else textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = briefBio,
                    fontFamily = TajawalFontFamily,
                    color = textSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KhatabaColors.ChatButtonGradient)
                            .clickable { onSelectMatchmakerRequests(mm.displayName) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "عرض الملف والطلبات",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (onOpenInternalChatWithMatchmaker != null && mmProfiles.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isDarkMode) Color.White.copy(alpha = 0.08f)
                                    else KhatabaColors.LightElevatedSurface
                                )
                                .border(1.dp, subtleBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onOpenInternalChatWithMatchmaker(mm, mmProfiles.firstOrNull())
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "💬 مراسلة",
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KhatabaColors.WhatsappGreen)
                            .clickable {
                                val action = {
                                    ExternalActions.openWhatsAppUrl(
                                        context,
                                        mm.phone.ifBlank { ExternalActions.SUPPORT_WHATSAPP_NUMBER },
                                        "مرحباً ${mm.displayName}، أتواصل معك من تطبيق خطابة مسيار للاستفسار عن طلبات الزواج المعتمدة."
                                    )
                                }
                                if (onRequireAuthBeforeAction != null) {
                                    onRequireAuthBeforeAction(action)
                                } else {
                                    action()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "واتساب ↗",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
