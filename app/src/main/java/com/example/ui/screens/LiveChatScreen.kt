package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.LIVE_CHAT_LINK_FORBIDDEN_MESSAGE
import com.example.model.LiveChatMessage
import com.example.model.containsForbiddenLiveChatLink
import com.example.model.formatLiveChatShortTime
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LIVE_CHAT_EMOJIS = listOf(
    "😊", "😂", "❤️", "🌹", "🤲", "✨", "👍", "💐",
    "💍", "👑", "🎉", "🔥", "😍", "🙏", "🤝", "🌸",
    "🥰", "😎", "🌙", "⭐", "💬", "👋", "💖", "🕌"
)

private val REPORT_REASONS = listOf(
    "محتوى غير لائق أو مسيء",
    "إزعاج أو رسائل متكررة (سبام)",
    "نشر أرقام أو روابط مخالفة",
    "انتحال شخصية أو تضليل"
)

/**
 * شاشة الدردشة المباشرة العامة المرتبطة بجدول `public_chat_messages` و`blocks_reports` في Supabase.
 * تدعم الحروف والأرقام والإيموجي فقط (ممنوع الصور والروابط تماماً)، مع التحديث التلقائي كل 5 ثوانٍ أثناء فتح الشاشة.
 */
@Composable
fun LiveChatScreen(
    messages: List<LiveChatMessage>,
    currentUserId: String,
    currentUserName: String,
    hasLiveChatIdentity: Boolean,
    isQuickGuestUser: Boolean,
    isQuickBannerDismissed: Boolean,
    isAdmin: Boolean,
    isDarkMode: Boolean,
    isLoading: Boolean,
    isSending: Boolean,
    errorMessage: String?,
    snackbarMessage: String?,
    onClearSnackbar: () -> Unit,
    onPollMessages: () -> Unit,
    onManualRefresh: () -> Unit,
    onOpenQuickLogin: () -> Unit,
    onSendMessage: (content: String, replyTo: LiveChatMessage?, onSent: () -> Unit) -> Unit,
    onStartPrivateChat: (LiveChatMessage) -> Unit,
    onReportMessage: (LiveChatMessage, String) -> Unit,
    onBlockUser: (LiveChatMessage) -> Unit,
    onDeleteMessageAdmin: (String) -> Unit,
    onDismissQuickBanner: () -> Unit,
    onGoToCompleteRegistration: () -> Unit
) {
    var messageInput by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<LiveChatMessage?>(null) }
    var showEmojiTray by remember { mutableStateOf(false) }
    var selectedProfileMessage by remember { mutableStateOf<LiveChatMessage?>(null) }
    var reportTargetMessage by remember { mutableStateOf<LiveChatMessage?>(null) }
    var blockTargetMessage by remember { mutableStateOf<LiveChatMessage?>(null) }

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // عرض رسائل Snackbar للأخطاء الحقيقية ومنع الروابط
    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = snackbarMessage,
                duration = SnackbarDuration.Long
            )
            onClearSnackbar()
        }
    }

    // تحديث تلقائي كل 5 ثوانٍ فقط أثناء وجود الشاشة في المقدمة (STARTED) ويتوقف فوراً عند الخروج للخلفية
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            onPollMessages()
            while (true) {
                delay(5000L)
                onPollMessages()
            }
        }
    }

    // تمرير تلقائي سلس لآخر رسالة عند وصول رسائل جديدة أو إرسال رسالة
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            val lastIdx = messages.lastIndex
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastIdx - lastVisible <= 4 || listState.firstVisibleItemIndex == 0) {
                listState.animateScrollToItem(lastIdx)
            }
        }
    }

    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val cardSurface = KhatabaColors.surfaceCardColor(isDarkMode)
    val elevatedSurface = KhatabaColors.elevatedSurfaceColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .testTag("live_chat_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. الترويسة الأنيقة لغرفة الدردشة المباشرة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isDarkMode) Color(0xFF1A0D31) else Color.White)
                    .border(1.dp, subtleBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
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
                            .border(1.2.dp, KhatabaColors.SoftGold.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "💬", fontSize = 18.sp)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                                .border(1.5.dp, if (isDarkMode) Color(0xFF1A0D31) else Color.White, CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "دردشة مباشرة",
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF10B981).copy(alpha = 0.16f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "مباشر",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = if (hasLiveChatIdentity && currentUserName.isNotBlank()) {
                                "متصل باسم: $currentUserName"
                            } else {
                                "اضغط للدخول السريع والمشاركة فوراً"
                            },
                            fontFamily = TajawalFontFamily,
                            color = textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!hasLiveChatIdentity) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(KhatabaColors.MagicPurple)
                                .clickable { onOpenQuickLogin() }
                                .testTag("live_chat_header_quick_login_button")
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "دخول سريع",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "دخول سريع",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { onManualRefresh() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_chat_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "تحديث الرسائل",
                            tint = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            // 2. شريط الخطأ عند انقطاع الإنترنت (دون مسح الرسائل المعروضة)
            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkMode) Color(0xFF3A1624) else Color(0xFFFFF1F2))
                        .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "⚠️ ${errorMessage.orEmpty()}",
                        fontFamily = TajawalFontFamily,
                        color = if (isDarkMode) Color(0xFFFDA4AF) else Color(0xFFBE123C),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KhatabaColors.MagicPurple)
                            .clickable { onManualRefresh() }
                            .testTag("live_chat_retry_button")
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "إعادة المحاولة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 3. قائمة الرسائل
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    isLoading && messages.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = KhatabaColors.MagicPurple,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "جاري تحميل الدردشة المباشرة...",
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    messages.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = "💬", fontSize = 44.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "لا توجد رسائل بعد في الدردشة المباشرة",
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ابدأ المحادثة وشارك تحيتك مع الأعضاء والخطابات الآن",
                                fontFamily = TajawalFontFamily,
                                color = textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("live_chat_messages_list"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = messages,
                                key = { it.id }
                            ) { message ->
                                val isMineMessage = currentUserId.isNotBlank() && message.senderId == currentUserId
                                LiveChatMessageCard(
                                    message = message,
                                    isMine = isMineMessage,
                                    isAdmin = isAdmin,
                                    isDarkMode = isDarkMode,
                                    onOpenProfileClick = {
                                        if (!isMineMessage) {
                                            selectedProfileMessage = message
                                        }
                                    },
                                    onReplyClick = {
                                        if (!hasLiveChatIdentity) {
                                            onOpenQuickLogin()
                                        } else {
                                            replyingTo = message
                                        }
                                    },
                                    onReportClick = { reportTargetMessage = message },
                                    onBlockClick = { blockTargetMessage = message },
                                    onDeleteAdminClick = { onDeleteMessageAdmin(message.id) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. شريط «أكمل تسجيلك الآن» للمستخدم الداخل عبر دخول سريع (قابل للإغلاق)
            AnimatedVisibility(
                visible = isQuickGuestUser && !isQuickBannerDismissed,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkMode) Color(0xFF281449) else Color(0xFFF3E8FF))
                        .border(
                            1.dp,
                            KhatabaColors.MagicPurple.copy(alpha = 0.40f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onGoToCompleteRegistration() }
                        .testTag("live_chat_complete_registration_banner")
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✨ أكمل تسجيلك الآن — احتفظ باسمك واستمتع بجميع المزايا",
                        fontFamily = CairoFontFamily,
                        color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicDeep,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onDismissQuickBanner() },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("live_chat_dismiss_banner_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إغلاق الشريط",
                            tint = textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 5. شريط الرد على رسالة محددة
            AnimatedVisibility(visible = replyingTo != null) {
                val target = replyingTo
                if (target != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(elevatedSurface)
                            .border(1.dp, KhatabaColors.MagicPurple.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(KhatabaColors.MagicPurple)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الرد على ${target.senderName}",
                                fontFamily = CairoFontFamily,
                                color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = target.content,
                                fontFamily = TajawalFontFamily,
                                color = textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { replyingTo = null },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "إلغاء الرد",
                                tint = textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // 6. لوحة الإيموجي السريعة القابلة للطي
            AnimatedVisibility(visible = showEmojiTray) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardSurface)
                        .border(1.dp, subtleBorder, RoundedCornerShape(16.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LIVE_CHAT_EMOJIS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { messageInput += emoji },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 20.sp)
                        }
                    }
                }
            }

            // 7. شريط الإدخال السفلي الأنيق (حروف وأرقام وإيموجي فقط — بدون زر إرفاق صور)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .shadow(4.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (isDarkMode) Color(0xFF1D0F38) else Color.White)
                    .border(1.dp, KhatabaColors.MagicPurple.copy(alpha = 0.30f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // زر الإيموجي
                IconButton(
                    onClick = { showEmojiTray = !showEmojiTray },
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("live_chat_emoji_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEmotions,
                        contentDescription = "إيموجي",
                        tint = if (showEmojiTray) KhatabaColors.MagicPurple else textSecondary,
                        modifier = Modifier.size(23.dp)
                    )
                }

                // حقل الكتابة «اكتب هنا...»
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp, max = 100.dp)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (messageInput.isEmpty()) {
                        Text(
                            text = "اكتب هنا...",
                            fontFamily = TajawalFontFamily,
                            color = textSecondary.copy(alpha = 0.72f),
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = messageInput,
                        onValueChange = { if (it.length <= 600) messageInput = it },
                        enabled = !isSending,
                        textStyle = TextStyle(
                            fontFamily = TajawalFontFamily,
                            fontSize = 14.sp,
                            color = textPrimary,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(KhatabaColors.MagicPurple),
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_chat_message_input")
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // زر الإرسال الدائري البنفسجي
                val canSend = messageInput.trim().isNotEmpty() && !isSending
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend || !hasLiveChatIdentity) KhatabaColors.MagicPurple
                            else KhatabaColors.MagicPurple.copy(alpha = 0.45f)
                        )
                        .clickable(enabled = !isSending) {
                            if (!hasLiveChatIdentity) {
                                onOpenQuickLogin()
                                return@clickable
                            }
                            val textToSend = messageInput.trim()
                            if (textToSend.isEmpty()) return@clickable

                            // منع إرسال الروابط تماماً قبل الإرسال
                            if (containsForbiddenLiveChatLink(textToSend)) {
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = LIVE_CHAT_LINK_FORBIDDEN_MESSAGE,
                                        duration = SnackbarDuration.Long
                                    )
                                }
                                return@clickable
                            }

                            val replyTarget = replyingTo
                            showEmojiTray = false
                            onSendMessage(textToSend, replyTarget) {
                                messageInput = ""
                                replyingTo = null
                            }
                        }
                        .testTag("live_chat_send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "إرسال الرسالة",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // SnackbarHost لعرض أخطاء الإرسال الحقيقية وتنبيه منع الروابط
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 72.dp)
                .testTag("live_chat_snackbar_host")
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = if (isDarkMode) Color(0xFF2E124D) else Color(0xFF1E1035),
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            )
        }
    }

    // نافذة معاينة ملف المرسل المصغرة مع زر «دردشة خاصة»
    if (selectedProfileMessage != null) {
        val target = selectedProfileMessage!!
        LiveChatUserProfileDialog(
            message = target,
            isDarkMode = isDarkMode,
            onDismiss = { selectedProfileMessage = null },
            onStartPrivateChat = {
                selectedProfileMessage = null
                onStartPrivateChat(target)
            },
            onReportClick = {
                selectedProfileMessage = null
                reportTargetMessage = target
            },
            onBlockClick = {
                selectedProfileMessage = null
                blockTargetMessage = target
            }
        )
    }

    // نافذة اختيار سبب الإبلاغ
    if (reportTargetMessage != null) {
        val target = reportTargetMessage!!
        AlertDialog(
            onDismissRequest = { reportTargetMessage = null },
            containerColor = if (isDarkMode) KhatabaColors.DarkSurfaceCard else Color.White,
            title = {
                Text(
                    text = "🚩 إبلاغ عن رسالة ${target.senderName}",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "اختر سبب البلاغ ليتم حفظه ومراجعته فوراً:",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 13.sp
                    )
                    REPORT_REASONS.forEach { reason ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(elevatedSurface)
                                .border(1.dp, subtleBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    reportTargetMessage = null
                                    onReportMessage(target, reason)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = reason,
                                fontFamily = CairoFontFamily,
                                color = textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { reportTargetMessage = null }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = textSecondary)
                }
            }
        )
    }

    // نافذة تأكيد حظر المستخدم
    if (blockTargetMessage != null) {
        val target = blockTargetMessage!!
        AlertDialog(
            onDismissRequest = { blockTargetMessage = null },
            containerColor = if (isDarkMode) KhatabaColors.DarkSurfaceCard else Color.White,
            title = {
                Text(
                    text = "🚫 حظر ${target.senderName}",
                    fontFamily = CairoFontFamily,
                    color = Color(0xFFEF4444),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "سيتم حظر هذا المستخدم وإخفاء جميع رسائله من الدردشة المباشرة فوراً، مع تسجيل الحظر في قاعدة البيانات.",
                    fontFamily = TajawalFontFamily,
                    color = textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        blockTargetMessage = null
                        onBlockUser(target)
                    }
                ) {
                    Text(
                        text = "تأكيد الحظر",
                        fontFamily = CairoFontFamily,
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { blockTargetMessage = null }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = textSecondary)
                }
            }
        )
    }
}

@Composable
private fun LiveChatMessageCard(
    message: LiveChatMessage,
    isMine: Boolean,
    isAdmin: Boolean,
    isDarkMode: Boolean,
    onOpenProfileClick: () -> Unit,
    onReplyClick: () -> Unit,
    onReportClick: () -> Unit,
    onBlockClick: () -> Unit,
    onDeleteAdminClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val roleAccent = when (message.normalizedRole) {
        "admin" -> KhatabaColors.MagicPink
        "matchmaker" -> KhatabaColors.RoyalGold
        else -> KhatabaColors.MagicPurple
    }

    val roleBadgeBg = when (message.normalizedRole) {
        "admin" -> KhatabaColors.MagicPink.copy(alpha = 0.18f)
        "matchmaker" -> KhatabaColors.RoyalGold.copy(alpha = 0.20f)
        else -> KhatabaColors.MagicPurple.copy(alpha = if (isDarkMode) 0.24f else 0.12f)
    }

    val roleBadgeText = when (message.normalizedRole) {
        "admin" -> if (isDarkMode) Color(0xFFF5D0FE) else Color(0xFF86198F)
        "matchmaker" -> if (isDarkMode) KhatabaColors.SoftGold else Color(0xFFB45309)
        else -> if (isDarkMode) Color(0xFFDDD6FE) else KhatabaColors.MagicPurple
    }

    val cardBg = when {
        isMine && isDarkMode -> Color(0xFF261447)
        isMine && !isDarkMode -> Color(0xFFF5EEFF)
        isDarkMode -> KhatabaColors.DarkSurfaceCard
        else -> Color.White
    }

    val cardBorder = if (isMine) {
        KhatabaColors.MagicPurple.copy(alpha = 0.48f)
    } else {
        KhatabaColors.subtleBorderColor(isDarkMode)
    }

    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val timeLabel = remember(message.createdAt) { formatLiveChatShortTime(message.createdAt) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(if (isDarkMode) 3.dp else 4.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp)
                .testTag("live_chat_msg_card_${message.id}"),
            verticalAlignment = Alignment.Top
        ) {
            // على اليمين: صورة رمزية دائرية بإطار ملون وشارة صغيرة (قابلة للنقر لمعاينة ملف المرسل)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isMine) { onOpenProfileClick() }
                    .testTag("live_chat_avatar_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                if (message.senderAvatar.isNotBlank()) {
                    ProfilePhotoView(
                        avatarUrl = message.senderAvatar,
                        contentDescription = message.senderName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(2.dp, roleAccent, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(roleAccent, KhatabaColors.MagicDeep)
                                )
                            )
                            .border(2.dp, roleAccent.copy(alpha = 0.85f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = message.avatarInitial,
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(roleAccent)
                        .border(1.5.dp, cardBg, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (message.normalizedRole) {
                            "admin" -> "★"
                            "matchmaker" -> "♛"
                            else -> "●"
                        },
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // في الوسط: الاسم + شارة الرتبة + الاقتباس إن وجد + النص
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message.senderName,
                        fontFamily = CairoFontFamily,
                        color = textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isMine) { onOpenProfileClick() }
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                            .testTag("live_chat_sender_name_${message.id}")
                    )

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(roleBadgeBg)
                            .padding(horizontal = 7.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = message.roleArabicLabel,
                            fontFamily = CairoFontFamily,
                            color = roleBadgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = timeLabel,
                            fontFamily = TajawalFontFamily,
                            color = textSecondary.copy(alpha = 0.72f),
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }

                // اقتباس الرسالة المردود عليها إن كانت رداً
                if (message.hasReply) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isDarkMode) Color.White.copy(alpha = 0.06f)
                                else Color(0xFFF3E8FF).copy(alpha = 0.75f)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(26.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(KhatabaColors.MagicPurple)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (message.replyToSender.isNotBlank()) {
                                Text(
                                    text = message.replyToSender,
                                    fontFamily = CairoFontFamily,
                                    color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (message.replyToText.isNotBlank()) {
                                Text(
                                    text = message.replyToText,
                                    fontFamily = TajawalFontFamily,
                                    color = textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // نص الرسالة (حروف وأرقام وإيموجي فقط)
                if (message.content.isNotBlank()) {
                    Text(
                        text = message.content,
                        fontFamily = TajawalFontFamily,
                        color = textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }

                if (message.isPending) {
                    Text(
                        text = "جاري الإرسال...",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary.copy(alpha = 0.7f),
                        fontSize = 10.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // على اليسار: زر الرد الدائري (↩) + زر الخيارات (⋮)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isDarkMode) KhatabaColors.MagicPurple.copy(alpha = 0.22f)
                            else Color(0xFFF3E8FF)
                        )
                        .clickable { onReplyClick() }
                        .testTag("live_chat_reply_btn_${message.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "رد على الرسالة",
                        tint = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true }
                            .testTag("live_chat_more_btn_${message.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "خيارات الرسالة",
                            tint = textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(if (isDarkMode) KhatabaColors.DarkElevatedSurface else Color.White)
                    ) {
                        if (!isMine) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "💬 دردشة خاصة",
                                        fontFamily = CairoFontFamily,
                                        color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenProfileClick()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "🚩 إبلاغ عن الرسالة",
                                    fontFamily = CairoFontFamily,
                                    color = textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onReportClick()
                            }
                        )
                        if (!isMine) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "🚫 حظر المستخدم",
                                        fontFamily = CairoFontFamily,
                                        color = Color(0xFFEF4444),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onBlockClick()
                                }
                            )
                        }
                        if (isAdmin) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "🗑️ حذف الرسالة (إدارة)",
                                        fontFamily = CairoFontFamily,
                                        color = Color(0xFFEF4444),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteAdminClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * نافذة معاينة مصغرة أنيقة لملف مرسل الرسالة في الدردشة المباشرة
 * تعرض صورته الرمزية واسمه ورتبته وزر «دردشة خاصة» العريض مع خيارات إبلاغ/حظر مدمجة.
 */
@Composable
private fun LiveChatUserProfileDialog(
    message: LiveChatMessage,
    isDarkMode: Boolean,
    onDismiss: () -> Unit,
    onStartPrivateChat: () -> Unit,
    onReportClick: () -> Unit,
    onBlockClick: () -> Unit
) {
    val roleAccent = when (message.normalizedRole) {
        "admin" -> KhatabaColors.MagicPink
        "matchmaker" -> KhatabaColors.RoyalGold
        else -> KhatabaColors.MagicPurple
    }
    val roleBadgeBg = when (message.normalizedRole) {
        "admin" -> KhatabaColors.MagicPink.copy(alpha = 0.18f)
        "matchmaker" -> KhatabaColors.RoyalGold.copy(alpha = 0.20f)
        else -> KhatabaColors.MagicPurple.copy(alpha = if (isDarkMode) 0.25f else 0.12f)
    }
    val roleBadgeText = when (message.normalizedRole) {
        "admin" -> if (isDarkMode) Color(0xFFF5D0FE) else Color(0xFF86198F)
        "matchmaker" -> if (isDarkMode) KhatabaColors.SoftGold else Color(0xFFB45309)
        else -> if (isDarkMode) Color(0xFFDDD6FE) else KhatabaColors.MagicPurple
    }

    val dialogBg = if (isDarkMode) KhatabaColors.DarkSurfaceCard else Color.White
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    Dialog(onDismissRequest = onDismiss) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp))
                    .background(dialogBg)
                    .border(1.dp, KhatabaColors.MagicPurple.copy(alpha = 0.28f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .testTag("live_chat_user_profile_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // شريط علوي بزر الإغلاق
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ملف المشارك",
                        fontFamily = CairoFontFamily,
                        color = textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_chat_profile_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إغلاق",
                            tint = textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // الصورة الرمزية الدائرية الكبيرة مع الإطار والشارة
                Box(
                    modifier = Modifier.size(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (message.senderAvatar.isNotBlank()) {
                        ProfilePhotoView(
                            avatarUrl = message.senderAvatar,
                            contentDescription = message.senderName,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(2.5.dp, roleAccent, CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(roleAccent, KhatabaColors.MagicDeep)
                                    )
                                )
                                .border(2.5.dp, roleAccent.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = message.avatarInitial,
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(roleAccent)
                            .border(2.dp, dialogBg, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (message.normalizedRole) {
                                "admin" -> "★"
                                "matchmaker" -> "♛"
                                else -> "●"
                            },
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // الاسم الذي أدخله المستخدم في الدخول السريع أو اسم حسابه
                Text(
                    text = message.senderName,
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                // شارة الرتبة (عضو / خطابة / إدارة) والدولة إن توفرت
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(roleBadgeBg)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = message.roleArabicLabel,
                            fontFamily = CairoFontFamily,
                            color = roleBadgeText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (message.senderCountry.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isDarkMode) Color.White.copy(alpha = 0.08f)
                                    else Color(0xFFF3F4F6)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = message.senderCountry,
                                fontFamily = TajawalFontFamily,
                                color = textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // زر «دردشة خاصة» العريض والواضح
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(4.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(KhatabaColors.MagicPurple)
                        .clickable { onStartPrivateChat() }
                        .testTag("live_chat_profile_private_chat_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = "دردشة خاصة",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "دردشة خاصة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // خيارات مدمجة للإبلاغ أو الحظر أسفل الزر الرئيسي
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isDarkMode) Color.White.copy(alpha = 0.06f)
                                else Color(0xFFF8FAFC)
                            )
                            .border(1.dp, subtleBorder, RoundedCornerShape(12.dp))
                            .clickable { onReportClick() }
                            .testTag("live_chat_profile_report_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🚩 إبلاغ",
                            fontFamily = CairoFontFamily,
                            color = textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = if (isDarkMode) 0.14f else 0.08f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                            .clickable { onBlockClick() }
                            .testTag("live_chat_profile_block_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🚫 حظر",
                            fontFamily = CairoFontFamily,
                            color = Color(0xFFEF4444),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

