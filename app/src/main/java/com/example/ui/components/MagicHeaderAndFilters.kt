package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ARAB_COUNTRIES_19
import com.example.ui.HeaderQuickTab
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily

/**
 * رأس الصفحة المندمج مع الخلفية العامة بدون أي مستطيل أو صندوق منفصل.
 */
@Composable
fun MagicHeader(
    activeProfileCount: Int,
    isDarkMode: Boolean,
    isAccountActive: Boolean = false,
    showQuickTabs: Boolean = true,
    unreadNotificationsCount: Int = 0,
    selectedQuickTab: HeaderQuickTab,
    userGreetingName: String = "",
    userAvatarUrl: String = "",
    onAddRequestClick: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onNotificationsClick: () -> Unit = {},
    onAccountClick: () -> Unit,
    onSelectQuickTab: (HeaderQuickTab) -> Unit
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val glassSurface = if (isDarkMode) Color.White.copy(alpha = 0.07f) else KhatabaColors.MagicPurple.copy(alpha = 0.08f)
    val glassBorder = if (isDarkMode) Color.White.copy(alpha = 0.14f) else KhatabaColors.MagicPurple.copy(alpha = 0.18f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = statusBarTop + 8.dp, bottom = 6.dp, start = 16.dp, end = 16.dp)
    ) {
        // السطر العلوي: مندمج تماماً مع الخلفية العامة (شعار صغير أنيق + اسم التطبيق + ترحيب شخصي بسيط + أزرار الإشعارات والوضع والحساب)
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
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.2.dp, KhatabaColors.SoftGold.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "💍", fontSize = 18.sp)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "خطابة مسيار",
                        fontFamily = CairoFontFamily,
                        color = textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val greetingLine = if (userGreetingName.isNotBlank()) {
                        "مرحباً بك، $userGreetingName ✨"
                    } else {
                        "مرحباً بك • $activeProfileCount ملف وطلب موثق"
                    }
                    Text(
                        text = greetingLine,
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // أزرار الهيدر الهادئة والمتناسقة
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable { onAddRequestClick() }
                        .padding(horizontal = 12.dp)
                        .testTag("header_add_request_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+ أضف طلبك",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                HeaderGlassIconButton(
                    emoji = "🔔",
                    badgeCount = unreadNotificationsCount,
                    isActive = unreadNotificationsCount > 0,
                    glassSurface = glassSurface,
                    glassBorder = glassBorder,
                    onClick = onNotificationsClick,
                    tag = "header_notifications_button"
                )

                HeaderGlassIconButton(
                    emoji = if (isDarkMode) "☀️" else "🌙",
                    badgeCount = 0,
                    isActive = false,
                    glassSurface = glassSurface,
                    glassBorder = glassBorder,
                    onClick = onToggleDarkMode,
                    tag = "header_theme_button"
                )

                // صورة المستخدم الشخصية أو أيقونة الحساب
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isAccountActive) KhatabaColors.MagicPurple else glassSurface
                        )
                        .border(
                            width = 1.2.dp,
                            color = if (isAccountActive) KhatabaColors.SoftGold else glassBorder,
                            shape = CircleShape
                        )
                        .clickable { onAccountClick() }
                        .testTag("header_account_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (userAvatarUrl.isNotBlank()) {
                        ProfilePhotoView(
                            avatarUrl = userAvatarUrl,
                            contentDescription = "حسابي",
                            modifier = Modifier.fillMaxSize(),
                            maxDimensionPx = 160
                        )
                    } else {
                        Text(text = "👤", fontSize = 15.sp)
                    }
                }
            }
        }

        if (showQuickTabs) {
            Spacer(modifier = Modifier.height(12.dp))

            // شرائح أقسام التطبيق القابلة للتمرير أفقياً بانتقال بصري ناعم
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickTabPill(
                    title = "الكل",
                    selected = selectedQuickTab == HeaderQuickTab.SUGGESTED,
                    isDarkMode = isDarkMode,
                    onClick = { onSelectQuickTab(HeaderQuickTab.SUGGESTED) }
                )
                QuickTabPill(
                    title = "طلبات الخطابات",
                    selected = selectedQuickTab == HeaderQuickTab.MATCHMAKER_REQUESTS,
                    isDarkMode = isDarkMode,
                    onClick = { onSelectQuickTab(HeaderQuickTab.MATCHMAKER_REQUESTS) }
                )
                QuickTabPill(
                    title = "ملفات الأعضاء",
                    selected = selectedQuickTab == HeaderQuickTab.MEMBER_REQUESTS,
                    isDarkMode = isDarkMode,
                    onClick = { onSelectQuickTab(HeaderQuickTab.MEMBER_REQUESTS) }
                )
                QuickTabPill(
                    title = "بالصور الشخصية",
                    selected = selectedQuickTab == HeaderQuickTab.LATEST_WITH_PHOTOS,
                    isDarkMode = isDarkMode,
                    onClick = { onSelectQuickTab(HeaderQuickTab.LATEST_WITH_PHOTOS) }
                )
            }
        }
    }
}

@Composable
private fun HeaderGlassIconButton(
    emoji: String,
    badgeCount: Int,
    isActive: Boolean,
    glassSurface: Color,
    glassBorder: Color,
    onClick: () -> Unit,
    tag: String
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (isActive) KhatabaColors.MagicPurple.copy(alpha = 0.28f) else glassSurface)
            .border(
                width = 1.dp,
                color = if (isActive) KhatabaColors.SoftGold else glassBorder,
                shape = CircleShape
            )
            .clickable { onClick() }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(text = emoji, fontSize = 14.5.sp)
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(KhatabaColors.MagicPink)
            )
        }
    }
}

@Composable
private fun QuickTabPill(
    title: String,
    selected: Boolean,
    isDarkMode: Boolean,
    onClick: () -> Unit
) {
    val animatedBg by animateColorAsState(
        targetValue = when {
            selected -> KhatabaColors.MagicPurple
            isDarkMode -> Color.White.copy(alpha = 0.06f)
            else -> KhatabaColors.LightElevatedSurface
        },
        animationSpec = tween(durationMillis = 220),
        label = "quickTabBg"
    )
    val animatedBorder by animateColorAsState(
        targetValue = when {
            selected -> KhatabaColors.SoftGold.copy(alpha = 0.85f)
            isDarkMode -> Color.White.copy(alpha = 0.12f)
            else -> KhatabaColors.MagicPurple.copy(alpha = 0.18f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "quickTabBorder"
    )
    val textColor = when {
        selected -> Color.White
        isDarkMode -> Color(0xFFE2E8F0)
        else -> KhatabaColors.LightTextPrimary
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(animatedBg)
            .border(width = 1.dp, color = animatedBorder, shape = RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 15.dp, vertical = 7.dp)
    ) {
        Text(
            text = title,
            fontFamily = CairoFontFamily,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun FiltersAndSearchSection(
    searchQuery: String,
    genderFilter: String,
    selectedCountry: String,
    selectedCity: String,
    selectedMatchmakerFilter: String,
    maritalStatusFilter: String = "all",
    marriageTypeFilter: String = "all",
    ageRangeFilter: String = "all",
    isDarkMode: Boolean,
    onSearchChange: (String) -> Unit,
    onGenderChange: (String) -> Unit,
    onCountryChange: (String) -> Unit,
    onCityChange: (String) -> Unit,
    onMaritalStatusChange: (String) -> Unit = {},
    onMarriageTypeChange: (String) -> Unit = {},
    onAgeRangeChange: (String) -> Unit = {},
    onClearMatchmakerFilter: () -> Unit
) {
    val surfaceBg = if (isDarkMode) Color(0xFF1B0E33).copy(alpha = 0.88f) else Color.White
    val textColor = KhatabaColors.primaryTextColor(isDarkMode)
    val secondaryColor = KhatabaColors.secondaryTextColor(isDarkMode)
    var showAdvancedFilters by remember { mutableStateOf(false) }
    val hasActiveAdvanced = maritalStatusFilter != "all" || marriageTypeFilter != "all" || ageRangeFilter != "all"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // شارة تصفية الخطابة النشطة إن وجدت
        if (selectedMatchmakerFilter.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(KhatabaColors.RoyalGold.copy(alpha = 0.14f))
                    .border(1.dp, KhatabaColors.RoyalGold.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "👑 طلبات الخطابة: $selectedMatchmakerFilter",
                    fontFamily = CairoFontFamily,
                    color = if (isDarkMode) KhatabaColors.SoftGold else Color(0xFF92400E),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "إلغاء ✕",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.MagicPink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onClearMatchmakerFilter() }
                )
            }
        }

        // 1. شريط البحث المدمج مع زر الفلاتر المتقدمة في سطر واحد أنيق وغير مزدحم
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(surfaceBg)
                    .border(
                        1.dp,
                        if (searchQuery.isNotBlank()) KhatabaColors.MagicPink else KhatabaColors.subtleBorderColor(isDarkMode),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "🔍", fontSize = 14.5.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "ابحث بالاسم، المدينة، أو المواصفات...",
                                fontFamily = TajawalFontFamily,
                                color = secondaryColor.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = TajawalFontFamily,
                                color = textColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(KhatabaColors.MagicPink),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input_field")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(KhatabaColors.MagicPink.copy(alpha = 0.16f))
                                .clickable { onSearchChange("") }
                                .testTag("clear_search_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = KhatabaColors.MagicPink,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // زر الفلاتر المتقدمة الأنيق بجانب البحث
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (showAdvancedFilters || hasActiveAdvanced) KhatabaColors.MagicPurple
                        else surfaceBg
                    )
                    .border(
                        1.dp,
                        if (hasActiveAdvanced) KhatabaColors.SoftGold
                        else KhatabaColors.subtleBorderColor(isDarkMode),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { showAdvancedFilters = !showAdvancedFilters }
                    .padding(horizontal = 12.dp)
                    .testTag("toggle_advanced_search_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "⚙️ تصفية",
                        fontFamily = CairoFontFamily,
                        color = if (showAdvancedFilters || hasActiveAdvanced) Color.White else textColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (hasActiveAdvanced) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(KhatabaColors.SoftGold)
                        )
                    }
                }
            }
        }

        // 2. شريط موحد غير مزدحم يجمع فلتر الفئة (الكل / عرائس / عرسان) مع الدول العربية
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GenderFilterChip(
                label = "الكل",
                selected = genderFilter == "all",
                activeColor = KhatabaColors.MagicPurple,
                isDarkMode = isDarkMode,
                onClick = { onGenderChange("all") }
            )
            GenderFilterChip(
                label = "عرائس",
                selected = genderFilter == "female",
                activeColor = KhatabaColors.MagicPink,
                isDarkMode = isDarkMode,
                onClick = { onGenderChange("female") }
            )
            GenderFilterChip(
                label = "عرسان",
                selected = genderFilter == "male",
                activeColor = KhatabaColors.MaleBorder,
                isDarkMode = isDarkMode,
                onClick = { onGenderChange("male") }
            )

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(1.dp)
                    .height(20.dp)
                    .background(KhatabaColors.subtleBorderColor(isDarkMode))
            )

            CountryChipItem(
                label = "كل الدول",
                selected = selectedCountry == "all",
                isDarkMode = isDarkMode,
                onClick = { onCountryChange("all") }
            )
            for (country in ARAB_COUNTRIES_19) {
                CountryChipItem(
                    label = country.labelWithFlag,
                    selected = selectedCountry == country.name,
                    isDarkMode = isDarkMode,
                    onClick = { onCountryChange(country.name) }
                )
            }
        }

        // 3. شريط المدن يظهر بنعومة عند تحديد دولة معينة
        val activeCountryObj = ARAB_COUNTRIES_19.firstOrNull { it.name == selectedCountry }
        AnimatedVisibility(visible = activeCountryObj != null) {
            if (activeCountryObj != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CityChipItem(
                        label = "كل مدن ${activeCountryObj.name}",
                        selected = selectedCity == "all",
                        isDarkMode = isDarkMode,
                        onClick = { onCityChange("all") }
                    )
                    for (city in activeCountryObj.cities) {
                        CityChipItem(
                            label = city,
                            selected = selectedCity == city,
                            isDarkMode = isDarkMode,
                            onClick = { onCityChange(city) }
                        )
                    }
                }
            }
        }

        // 4. لوحة التصفية المتقدمة (العمر • الحالة الاجتماعية • نوع الزواج) بتصميم زجاجي مرتب
        AnimatedVisibility(visible = showAdvancedFilters) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(surfaceBg)
                    .border(1.dp, KhatabaColors.subtleBorderColor(isDarkMode), RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "خيارات التصفية الدقيقة",
                        fontFamily = CairoFontFamily,
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (hasActiveAdvanced) {
                        Text(
                            text = "إعادة ضبط الفلاتر",
                            fontFamily = CairoFontFamily,
                            color = KhatabaColors.MagicPink,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                onAgeRangeChange("all")
                                onMaritalStatusChange("all")
                                onMarriageTypeChange("all")
                            }
                        )
                    }
                }

                // فلتر الفئة العمرية
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("العمر:", fontFamily = CairoFontFamily, color = secondaryColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    val ageOptions = listOf(
                        "all" to "الكل",
                        "18-28" to "18 - 28",
                        "29-38" to "29 - 38",
                        "39-50" to "39 - 50",
                        "51+" to "51+"
                    )
                    for ((code, label) in ageOptions) {
                        CityChipItem(
                            label = label,
                            selected = ageRangeFilter == code,
                            isDarkMode = isDarkMode,
                            onClick = { onAgeRangeChange(code) }
                        )
                    }
                }

                // فلتر الحالة الاجتماعية
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الحالة:", fontFamily = CairoFontFamily, color = secondaryColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    val maritalOptions = listOf(
                        "all" to "الكل",
                        "single" to "أعزب / عزباء",
                        "divorced" to "مطلق / مطلقة",
                        "widowed" to "أرمل / أرملة",
                        "married" to "متزوج"
                    )
                    for ((code, label) in maritalOptions) {
                        CityChipItem(
                            label = label,
                            selected = maritalStatusFilter == code,
                            isDarkMode = isDarkMode,
                            onClick = { onMaritalStatusChange(code) }
                        )
                    }
                }

                // فلتر نوع الزواج
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("النوع:", fontFamily = CairoFontFamily, color = secondaryColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    val typeOptions = listOf(
                        "all" to "الكل",
                        "misyar" to "زواج مسيار",
                        "declared" to "زواج معلن"
                    )
                    for ((code, label) in typeOptions) {
                        CityChipItem(
                            label = label,
                            selected = marriageTypeFilter == code,
                            isDarkMode = isDarkMode,
                            onClick = { onMarriageTypeChange(code) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenderFilterChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) activeColor else if (isDarkMode) Color.White.copy(alpha = 0.06f) else Color.White
    val txt = if (selected) Color.White else KhatabaColors.primaryTextColor(isDarkMode)

    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) activeColor else KhatabaColors.subtleBorderColor(isDarkMode),
                shape = RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = CairoFontFamily,
            color = txt,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun CountryChipItem(
    label: String,
    selected: Boolean,
    isDarkMode: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) KhatabaColors.MagicPurple else if (isDarkMode) Color.White.copy(alpha = 0.05f) else Color.White
    val txt = if (selected) Color.White else KhatabaColors.primaryTextColor(isDarkMode)

    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) KhatabaColors.SoftGold.copy(alpha = 0.7f) else KhatabaColors.subtleBorderColor(isDarkMode),
                shape = RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = TajawalFontFamily,
            color = txt,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun CityChipItem(
    label: String,
    selected: Boolean,
    isDarkMode: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) KhatabaColors.MagicPurple else if (isDarkMode) Color.White.copy(alpha = 0.06f) else KhatabaColors.LightElevatedSurface
    val txt = if (selected) Color.White else KhatabaColors.primaryTextColor(isDarkMode)

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) KhatabaColors.SoftGold.copy(alpha = 0.6f) else KhatabaColors.subtleBorderColor(isDarkMode),
                shape = RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontFamily = TajawalFontFamily,
            color = txt,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
