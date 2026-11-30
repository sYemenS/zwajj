package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.BottomNavTab
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors

/**
 * شريط التنقل السفلي بتصميم زجاجي ملكي أنيق، ثابت ومريح على جميع أحجام الشاشات.
 */
@Composable
fun FloatingBottomBar(
    activeTab: BottomNavTab,
    unreadMessagesCount: Int,
    isDarkMode: Boolean,
    onSelectTab: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val barBg = if (isDarkMode) Color(0xF2150A28) else Color(0xF8FFFFFF)
    val inactiveText = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF6B21A8)
    val barBorder = if (isDarkMode) Color.White.copy(alpha = 0.12f) else KhatabaColors.MagicPurple.copy(alpha = 0.22f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(14.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(barBg)
                .border(
                    width = 1.dp,
                    color = barBorder,
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            // (1) الرئيسية / العروض
            BottomNavItem(
                emoji = "💍",
                label = "الرئيسية",
                selected = activeTab == BottomNavTab.OFFERS,
                badgeCount = 0,
                inactiveTextColor = inactiveText,
                isDarkMode = isDarkMode,
                onClick = { onSelectTab(BottomNavTab.OFFERS) },
                tag = "nav_offers_tab",
                modifier = Modifier.weight(0.95f)
            )

            // (2) الخطابات
            BottomNavItem(
                emoji = "👑",
                label = "الخطابات",
                selected = activeTab == BottomNavTab.MATCHMAKERS,
                badgeCount = 0,
                inactiveTextColor = inactiveText,
                isDarkMode = isDarkMode,
                onClick = { onSelectTab(BottomNavTab.MATCHMAKERS) },
                tag = "nav_matchmakers_tab",
                modifier = Modifier.weight(0.95f)
            )

            // (3) دردشة مباشرة (مباشرة بجانب الخطابات، متاحة للجميع والزوار)
            BottomNavItem(
                emoji = null,
                iconVector = if (activeTab == BottomNavTab.LIVE_CHAT) Icons.Rounded.Forum else Icons.Outlined.Forum,
                showLiveDot = true,
                label = "دردشة مباشرة",
                selected = activeTab == BottomNavTab.LIVE_CHAT,
                badgeCount = 0,
                inactiveTextColor = inactiveText,
                isDarkMode = isDarkMode,
                onClick = { onSelectTab(BottomNavTab.LIVE_CHAT) },
                tag = "nav_live_chat_tab",
                modifier = Modifier.weight(1.22f)
            )

            // (4) زر إضافة طلب بتصميم متناسق وغير ضخم
            Box(
                modifier = Modifier.weight(0.78f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .shadow(8.dp, CircleShape, ambientColor = KhatabaColors.MagicPurple, spotColor = KhatabaColors.MagicPurple)
                        .clip(CircleShape)
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.5.dp, KhatabaColors.SoftGold.copy(alpha = 0.75f), CircleShape)
                        .clickable { onSelectTab(BottomNavTab.ADD) }
                        .testTag("nav_center_add_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // (5) المراسلات
            BottomNavItem(
                emoji = "💬",
                label = "المراسلات",
                selected = activeTab == BottomNavTab.MESSAGES,
                badgeCount = unreadMessagesCount,
                inactiveTextColor = inactiveText,
                isDarkMode = isDarkMode,
                onClick = { onSelectTab(BottomNavTab.MESSAGES) },
                tag = "nav_messages_tab",
                modifier = Modifier.weight(0.95f)
            )

            // (6) حسابي
            BottomNavItem(
                emoji = "👤",
                label = "حسابي",
                selected = activeTab == BottomNavTab.ACCOUNT,
                badgeCount = 0,
                inactiveTextColor = inactiveText,
                isDarkMode = isDarkMode,
                onClick = { onSelectTab(BottomNavTab.ACCOUNT) },
                tag = "nav_account_tab",
                modifier = Modifier.weight(0.88f)
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    emoji: String?,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    inactiveTextColor: Color,
    isDarkMode: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    iconVector: ImageVector? = null,
    showLiveDot: Boolean = false
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) {
            if (isDarkMode) KhatabaColors.MagicPurple.copy(alpha = 0.25f)
            else KhatabaColors.MagicPurple.copy(alpha = 0.14f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "navPillBg"
    )

    val labelColor = if (selected) {
        if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple
    } else {
        inactiveTextColor
    }

    Box(
        modifier = modifier
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(pillBg)
            .clickable { onClick() }
            .padding(vertical = 5.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (iconVector != null) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = label,
                        tint = labelColor,
                        modifier = Modifier.size(if (selected) 21.dp else 19.dp)
                    )
                } else if (!emoji.isNullOrBlank()) {
                    Text(text = emoji, fontSize = if (selected) 17.sp else 15.5.sp)
                }
                if (showLiveDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-3).dp, y = (-2).dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981))
                    )
                }
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-6).dp, y = (-3).dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(KhatabaColors.MagicPink),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99" else badgeCount.toString(),
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontFamily = CairoFontFamily,
                color = labelColor,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
