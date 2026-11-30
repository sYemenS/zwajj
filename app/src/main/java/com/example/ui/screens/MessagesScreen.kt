package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.model.ChatConversation
import com.example.model.ChatMessage
import com.example.model.MarriageProfile
import com.example.ui.components.ExternalActions
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MessagesScreen(
    conversations: List<ChatConversation>,
    allProfiles: List<MarriageProfile>,
    activeConversationId: String?,
    currentUserId: String,
    currentUserName: String,
    currentUserAliases: Set<String>,
    chatFilterTab: String,
    isDarkMode: Boolean,
    onSelectFilterTab: (String) -> Unit,
    onSelectConversation: (String?) -> Unit,
    onMarkRead: (String) -> Unit = {},
    onSendMessage: (String, String) -> Unit,
    onCompressPhoto: (suspend (android.net.Uri) -> String?)? = null,
    onToggleBlock: (String) -> Unit,
    onReportConversation: (String) -> Unit,
    onOpenListingCard: (String) -> Unit,
    onRetrySync: () -> Unit = {}
) {
    // تحديث تلقائي كل 5 ثوانٍ فقط أثناء وجود الشاشة في المقدمة (STARTED) ويتوقف فوراً عند الخروج للخلفية
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, activeConversationId) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            onRetrySync()
            while (true) {
                delay(5000L)
                onRetrySync()
            }
        }
    }

    val activeConv = conversations.firstOrNull {
        it.id == activeConversationId || (activeConversationId != null && activeConversationId in it.allKnownConvIds())
    }
    if (activeConv != null) {
        val listingCode = activeConv.listingCode.ifBlank { activeConv.listingId }
        val linkedProfile = remember(allProfiles, listingCode) {
            allProfiles.firstOrNull { it.id == listingCode }
        }
        ChatThreadView(
            conversation = activeConv,
            linkedProfile = linkedProfile,
            currentUserId = currentUserId,
            currentUserName = currentUserName,
            currentUserAliases = currentUserAliases,
            isDarkMode = isDarkMode,
            onBack = { onSelectConversation(null) },
            onMarkRead = { onMarkRead(activeConv.id) },
            onSend = { text -> onSendMessage(activeConv.id, text) },
            onCompressPhoto = onCompressPhoto,
            onToggleBlock = { onToggleBlock(activeConv.id) },
            onReport = { onReportConversation(activeConv.id) },
            onOpenListingCard = { code -> onOpenListingCard(code) }
        )
    } else {
        ConversationsListView(
            conversations = conversations,
            allProfiles = allProfiles,
            currentUserId = currentUserId,
            currentUserAliases = currentUserAliases,
            chatFilterTab = chatFilterTab,
            isDarkMode = isDarkMode,
            onSelectFilterTab = onSelectFilterTab,
            onSelectConversation = { id -> onSelectConversation(id) },
            onRetrySync = onRetrySync
        )
    }
}

private fun isIdentifierMine(id: String, email: String, name: String, aliases: Set<String>, fallbackUserId: String): Boolean {
    if (id.isNotBlank() && id.equals(fallbackUserId, ignoreCase = true)) return true
    if (id.isNotBlank() && id.trim().lowercase(Locale.ROOT) in aliases) return true
    if (email.isNotBlank() && email.trim().lowercase(Locale.ROOT) in aliases) return true
    if (name.isNotBlank() && name.trim().lowercase(Locale.ROOT) in aliases) return true
    return false
}

@Composable
private fun ConversationsListView(
    conversations: List<ChatConversation>,
    allProfiles: List<MarriageProfile>,
    currentUserId: String,
    currentUserAliases: Set<String>,
    chatFilterTab: String,
    isDarkMode: Boolean,
    onSelectFilterTab: (String) -> Unit,
    onSelectConversation: (String) -> Unit,
    onRetrySync: () -> Unit
) {
    val surfaceColor = KhatabaColors.surfaceCardColor(isDarkMode)
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)
    val profilesById = remember(allProfiles) { allProfiles.associateBy { it.id } }
    var convSearchQuery by remember { mutableStateOf("") }

    val sortedAndFiltered = remember(conversations, chatFilterTab, currentUserId, currentUserAliases, convSearchQuery) {
        val byTab = when (chatFilterTab) {
            "incoming" -> conversations.filter {
                !isIdentifierMine(it.participantAId, it.participantAEmail, it.participantAName, currentUserAliases, currentUserId)
            }
            "outgoing" -> conversations.filter {
                isIdentifierMine(it.participantAId, it.participantAEmail, it.participantAName, currentUserAliases, currentUserId)
            }
            else -> conversations
        }
        val q = convSearchQuery.trim()
        val matched = if (q.isEmpty()) byTab else byTab.filter { c ->
            c.participantAName.contains(q, ignoreCase = true) ||
                c.participantBName.contains(q, ignoreCase = true) ||
                c.listingTitle.contains(q, ignoreCase = true) ||
                c.listingCode.contains(q, ignoreCase = true) ||
                c.lastMessage.contains(q, ignoreCase = true)
        }
        matched.sortedByDescending { it.lastTimestamp }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // 1. عنوان واضح للمراسلات + زر تحديث لطيف
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "المراسلات",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "تواصل مباشر وموثق مع الأعضاء والخطابات",
                    fontFamily = TajawalFontFamily,
                    color = textSecondary,
                    fontSize = 11.5.sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isDarkMode) Color.White.copy(alpha = 0.06f) else KhatabaColors.LightElevatedSurface)
                    .border(1.dp, subtleBorder, RoundedCornerShape(50))
                    .clickable { onRetrySync() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "🔄 تحديث",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. مربع بحث أنيق داخل المحادثات
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(surfaceColor)
                .border(1.dp, subtleBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔍", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (convSearchQuery.isEmpty()) {
                        Text(
                            text = "ابحث في المحادثات بالاسم أو الرسالة...",
                            fontFamily = TajawalFontFamily,
                            color = textSecondary.copy(alpha = 0.72f),
                            fontSize = 12.5.sp
                        )
                    }
                    BasicTextField(
                        value = convSearchQuery,
                        onValueChange = { convSearchQuery = it },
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
                if (convSearchQuery.isNotEmpty()) {
                    Text(
                        text = "✕",
                        color = KhatabaColors.MagicPink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { convSearchQuery = "" }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3. شرائح الفلترة (الكل / الواردة / الصادرة)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChatFilterChip(
                title = "الكل (${conversations.size})",
                selected = chatFilterTab == "all",
                isDarkMode = isDarkMode,
                modifier = Modifier.weight(1f),
                onClick = { onSelectFilterTab("all") }
            )
            ChatFilterChip(
                title = "الواردة",
                selected = chatFilterTab == "incoming",
                isDarkMode = isDarkMode,
                modifier = Modifier.weight(1f),
                onClick = { onSelectFilterTab("incoming") }
            )
            ChatFilterChip(
                title = "الصادرة",
                selected = chatFilterTab == "outgoing",
                isDarkMode = isDarkMode,
                modifier = Modifier.weight(1f),
                onClick = { onSelectFilterTab("outgoing") }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (sortedAndFiltered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Text("💬", fontSize = 44.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (convSearchQuery.isNotBlank()) "لا توجد محادثات مطابقة لبحثك" else "لا توجد محادثات بعد",
                        fontFamily = CairoFontFamily,
                        color = textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "اضغط على زر (💬 تواصل) في أي ملف شخصي أو طلب زواج لبدء محادثة جديدة",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KhatabaColors.MagicHeaderBrush)
                            .clickable { onRetrySync() }
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "تحديث المحادثات",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            // 4. قائمة المحادثات كصفوف أنيقة ومتناسقة مع فواصل خفيفة (بدون بطاقات ضخمة)
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(surfaceColor)
                    .border(1.dp, subtleBorder, RoundedCornerShape(20.dp)),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(sortedAndFiltered, key = { it.id }) { conv ->
                    val isMeA = isIdentifierMine(conv.participantAId, conv.participantAEmail, conv.participantAName, currentUserAliases, currentUserId)
                    val listingCode = conv.listingCode.ifBlank { conv.listingId }
                    val linkedProfile = profilesById[listingCode]

                    val genericNames = setOf("صاحب الطلب", "الطرف الآخر", "زائر المنصة", "عضو مسجل", "مستخدم", "")
                    val rawOtherName = if (isMeA) conv.participantBName else conv.participantAName
                    val fromMessagesName = conv.messages.firstOrNull {
                        !isIdentifierMine(it.senderId, it.senderEmail, it.senderName, currentUserAliases, currentUserId) &&
                            it.senderName.trim() !in genericNames
                    }?.senderName
                    val otherPartyName = when {
                        rawOtherName.trim() !in genericNames -> rawOtherName.trim()
                        !fromMessagesName.isNullOrBlank() -> fromMessagesName.trim()
                        isMeA && linkedProfile != null -> {
                            if (linkedProfile.isMatchmakerSupervised && linkedProfile.matchmakerName.isNotBlank()) {
                                linkedProfile.matchmakerName
                            } else {
                                linkedProfile.name
                            }
                        }
                        else -> "عضو مسجل"
                    }

                    val otherPartyPhoto = if (isMeA) {
                        conv.participantBPhoto.ifBlank { linkedProfile?.getSafeAvatarUrl() ?: "" }
                    } else {
                        conv.participantAPhoto
                    }

                    val isOtherMatchmaker = if (isMeA) {
                        conv.participantBRole == "matchmaker" || linkedProfile?.isMatchmakerSupervised == true || conv.participantBId.startsWith("mm_")
                    } else {
                        conv.participantARole == "matchmaker" || conv.participantAId.startsWith("mm_")
                    }

                    val hasUnread = conv.unreadCount > 0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (hasUnread) KhatabaColors.MagicPurple.copy(alpha = 0.08f)
                                else Color.Transparent
                            )
                            .clickable { onSelectConversation(conv.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .border(
                                        1.4.dp,
                                        if (isOtherMatchmaker) KhatabaColors.SoftGold
                                        else if (hasUnread) KhatabaColors.MagicPink
                                        else Color.White.copy(alpha = 0.2f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (otherPartyPhoto.isNotBlank()) {
                                    ProfilePhotoView(
                                        avatarUrl = otherPartyPhoto,
                                        contentDescription = otherPartyName,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(if (isOtherMatchmaker) "👑" else "👤", fontSize = 21.sp)
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = otherPartyName,
                                            fontFamily = CairoFontFamily,
                                            color = textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = if (hasUnread) FontWeight.ExtraBold else FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isOtherMatchmaker) {
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("👑", fontSize = 12.sp)
                                        }
                                    }

                                    Text(
                                        text = formatShortTime(conv.lastTimestamp),
                                        fontFamily = TajawalFontFamily,
                                        color = if (hasUnread) KhatabaColors.MagicPink else textSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal
                                    )
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val rawLastMsg = conv.lastMessage.trim()
                                    val previewText = when {
                                        rawLastMsg.startsWith("data:image/") ||
                                            (rawLastMsg.startsWith("https://") &&
                                                (rawLastMsg.contains("firebasestorage.googleapis.com") ||
                                                    rawLastMsg.contains(".firebasestorage.app") ||
                                                    rawLastMsg.substringBefore("?").endsWith(".webp", ignoreCase = true))) -> "📸 صورة مرفقة"
                                        rawLastMsg.isBlank() -> "ابدأ المحادثة الآن..."
                                        else -> rawLastMsg
                                    }
                                    Text(
                                        text = previewText,
                                        fontFamily = TajawalFontFamily,
                                        color = if (hasUnread) textPrimary else textSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (hasUnread) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    if (hasUnread) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(KhatabaColors.MagicPink)
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = conv.unreadCount.toString(),
                                                fontFamily = CairoFontFamily,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (listingCode.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "بخصوص الطلب #$listingCode${linkedProfile?.name?.let { " • $it" } ?: ""}",
                                        fontFamily = TajawalFontFamily,
                                        color = if (isDarkMode) KhatabaColors.SoftGold.copy(alpha = 0.85f) else KhatabaColors.MagicPurple,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(start = 76.dp, end = 14.dp),
                            color = subtleBorder
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatThreadView(
    conversation: ChatConversation,
    linkedProfile: MarriageProfile?,
    currentUserId: String,
    currentUserName: String,
    currentUserAliases: Set<String>,
    isDarkMode: Boolean,
    onBack: () -> Unit,
    onMarkRead: () -> Unit,
    onSend: (String) -> Unit,
    onCompressPhoto: (suspend (android.net.Uri) -> String?)? = null,
    onToggleBlock: () -> Unit,
    onReport: () -> Unit,
    onOpenListingCard: (String) -> Unit
) {
    BackHandler { onBack() }

    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var isUploadingChatPhoto by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val chatPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && onCompressPhoto != null) {
            isUploadingChatPhoto = true
            scope.launch {
                val b64 = onCompressPhoto(uri)
                if (!b64.isNullOrBlank()) {
                    onSend(b64)
                }
                isUploadingChatPhoto = false
            }
        }
    }
    val surfaceColor = KhatabaColors.surfaceCardColor(isDarkMode)
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    val isMeA = remember(conversation, currentUserId, currentUserAliases) {
        isIdentifierMine(conversation.participantAId, conversation.participantAEmail, conversation.participantAName, currentUserAliases, currentUserId)
    }

    val listingCode = conversation.listingCode.ifBlank { conversation.listingId }

    val genericNames = remember { setOf("صاحب الطلب", "الطرف الآخر", "زائر المنصة", "عضو مسجل", "مستخدم", "") }
    val otherPartyName = remember(conversation, linkedProfile, isMeA) {
        val raw = if (isMeA) conversation.participantBName else conversation.participantAName
        val fromMessages = conversation.messages.firstOrNull {
            !isIdentifierMine(it.senderId, it.senderEmail, it.senderName, currentUserAliases, currentUserId) &&
                it.senderName.trim() !in genericNames
        }?.senderName

        when {
            raw.trim() !in genericNames -> raw.trim()
            !fromMessages.isNullOrBlank() -> fromMessages.trim()
            isMeA && linkedProfile != null -> {
                if (linkedProfile.isMatchmakerSupervised && linkedProfile.matchmakerName.isNotBlank()) {
                    linkedProfile.matchmakerName
                } else {
                    linkedProfile.name
                }
            }
            else -> "عضو مسجل"
        }
    }

    val otherPartyPhoto = remember(conversation, linkedProfile, isMeA) {
        val rawPhoto = if (isMeA) conversation.participantBPhoto else conversation.participantAPhoto
        rawPhoto.ifBlank { linkedProfile?.getSafeAvatarUrl() ?: "" }
    }

    val isOtherMatchmaker = remember(conversation, linkedProfile, isMeA) {
        if (isMeA) {
            conversation.participantBRole == "matchmaker" ||
                linkedProfile?.isMatchmakerSupervised == true ||
                conversation.participantBId.startsWith("mm_")
        } else {
            conversation.participantARole == "matchmaker" ||
                conversation.participantAId.startsWith("mm_")
        }
    }

    // الحفاظ على موضع القراءة للمستخدم عند تصفح الرسائل القديمة، والتمرير التلقائي للأسفل فقط عند البداية أو إذا كان قريباً من آخر الرسائل
    val listState = rememberLazyListState()
    var previousMsgCount by remember(conversation.id) { mutableIntStateOf(0) }
    LaunchedEffect(conversation.id, conversation.messages.size) {
        val total = conversation.messages.size
        if (total > 0) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: (total - 1)
            val isNearBottom = previousMsgCount == 0 || (previousMsgCount - 1 - lastVisible) <= 2
            if (isNearBottom) {
                listState.animateScrollToItem(total - 1)
            }
            previousMsgCount = total
            onMarkRead()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .navigationBarsPadding()
    ) {
        // 1. رأس المحادثة الأنيق وغير المزدحم: (زر الرجوع + صورة الطرف الآخر واسمه + زر فتح الملف الشخصي + قائمة خيارات خفيفة)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor)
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
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isDarkMode) Color.White.copy(alpha = 0.08f) else KhatabaColors.LightElevatedSurface)
                        .clickable { onBack() }
                        .testTag("chat_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("→", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(
                            1.2.dp,
                            if (isOtherMatchmaker) KhatabaColors.SoftGold else KhatabaColors.MagicPink,
                            CircleShape
                        )
                        .clickable {
                            if (listingCode.isNotBlank()) onOpenListingCard(listingCode)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (otherPartyPhoto.isNotBlank()) {
                        ProfilePhotoView(
                            avatarUrl = otherPartyPhoto,
                            contentDescription = otherPartyName,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(if (isOtherMatchmaker) "👑" else "👤", fontSize = 19.sp)
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            if (listingCode.isNotBlank()) onOpenListingCard(listingCode)
                        }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = otherPartyName,
                            fontFamily = CairoFontFamily,
                            color = textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isOtherMatchmaker) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("👑", fontSize = 12.sp)
                        }
                    }

                    Text(
                        text = when {
                            conversation.isBlocked -> "🚫 المحادثة محظورة"
                            listingCode.isNotBlank() -> "الطلب #$listingCode"
                            isOtherMatchmaker -> "خطابة معتمدة"
                            else -> "دردشة خاصة"
                        },
                        fontFamily = TajawalFontFamily,
                        color = if (conversation.isBlocked) Color(0xFFEF4444) else textSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // زر فتح الملف الشخصي بوضوح
                if (listingCode.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KhatabaColors.MagicPurple.copy(alpha = 0.16f))
                            .border(1.dp, KhatabaColors.MagicPurple.copy(alpha = 0.4f), RoundedCornerShape(50))
                            .clickable { onOpenListingCard(listingCode) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                            .testTag("chat_header_linked_listing_bar")
                    ) {
                        Text(
                            text = "الملف الشخصي",
                            fontFamily = CairoFontFamily,
                            color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // قائمة خيارات خفيفة للحفاظ على نظافة رأس المحادثة
                Box {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isDarkMode) Color.White.copy(alpha = 0.06f) else KhatabaColors.LightElevatedSurface)
                            .clickable { showMoreMenu = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⋮", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    val context = LocalContext.current
                    val hasWhatsApp = isMeA && linkedProfile != null &&
                        linkedProfile.resolveTargetWhatsappPhone().isNotBlank() &&
                        (!linkedProfile.chatOnly || linkedProfile.isMatchmakerSupervised)

                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        modifier = Modifier.background(Color(0xFF1B0E33))
                    ) {
                        if (hasWhatsApp) {
                            DropdownMenuItem(
                                text = {
                                    Text("📱 التواصل عبر واتساب", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.5.sp)
                                },
                                onClick = {
                                    showMoreMenu = false
                                    ExternalActions.openWhatsAppForProfileInquiry(context, linkedProfile!!)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (conversation.isBlocked) "فك حظر المحادثة" else "🚫 حظر المستخدم",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 12.5.sp
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                onToggleBlock()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text("🚩 إبلاغ عن مخالفة", fontFamily = CairoFontFamily, color = KhatabaColors.SoftGold, fontSize = 12.5.sp)
                            },
                            onClick = {
                                showMoreMenu = false
                                onReport()
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = subtleBorder)

        // 2. مساحة الرسائل الواسعة والمريحة
        if (conversation.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("💬", fontSize = 40.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "ابدأ المحادثة مع $otherPartyName",
                        fontFamily = CairoFontFamily,
                        color = textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "يمكنك كتابة رسالتك بالأسفل أو اختيار إحدى الرسائل الترحيبية الجاهزة.",
                        fontFamily = TajawalFontFamily,
                        color = textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(conversation.messages, key = { it.id }) { msg ->
                    val isMine = isIdentifierMine(
                        id = msg.senderId,
                        email = msg.senderEmail,
                        name = msg.senderName,
                        aliases = currentUserAliases,
                        fallbackUserId = currentUserId
                    )
                    ChatMessageBubble(
                        message = msg,
                        isMine = isMine,
                        isDarkMode = isDarkMode
                    )
                }
            }
        }

        // 3. مساحة الكتابة السفلية الثابتة
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(surfaceColor)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (!conversation.isBlocked) {
                val codeLabel = if (listingCode.isNotBlank()) "رقم #$listingCode " else ""
                val quickTemplates = remember(listingCode) {
                    listOf(
                        "👋 تعارف جاد" to "👋 السلام عليكم، أرغب في التعارف الجاد بخصوص الطلب ${codeLabel}بنية الزواج الشرعي.",
                        "❓ هل الطلب متاح؟" to "❓ السلام عليكم، هل الطلب ${codeLabel}ما زال متاحاً للتواصل حالياً؟",
                        "✅ توافق المواصفات" to "✅ قرأت تفاصيل الطلب ${codeLabel}وأرى توافقاً كبيراً في المواصفات، يسعدني التواصل معكم."
                    )
                }

                // شريط قوالب سريعة لطيف عند بداية المحادثة
                if (conversation.messages.size <= 2) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((label, fullMsg) in quickTemplates) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isDarkMode) Color.White.copy(alpha = 0.06f) else KhatabaColors.LightElevatedSurface)
                                    .border(1.dp, subtleBorder, RoundedCornerShape(50))
                                    .clickable { onSend(fullMsg) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = CairoFontFamily,
                                    color = textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val inputContainer = if (isDarkMode) Color(0xFF130824) else Color(0xFFF5F0FF)

                    if (onCompressPhoto != null) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (isDarkMode) Color.White.copy(alpha = 0.07f) else KhatabaColors.LightElevatedSurface)
                                .border(1.dp, subtleBorder, CircleShape)
                                .clickable(enabled = !isUploadingChatPhoto) {
                                    chatPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("chat_attach_photo_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUploadingChatPhoto) {
                                CircularProgressIndicator(
                                    color = KhatabaColors.MagicPink,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text("📸", fontSize = 18.sp)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = TextStyle(
                            fontFamily = TajawalFontFamily,
                            color = textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        placeholder = {
                            Text(
                                text = "اكتب رسالتك هنا...",
                                fontFamily = TajawalFontFamily,
                                fontSize = 13.sp,
                                color = textSecondary
                            )
                        },
                        singleLine = false,
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = textPrimary,
                            unfocusedTextColor = textPrimary,
                            focusedContainerColor = inputContainer,
                            unfocusedContainerColor = inputContainer,
                            focusedBorderColor = KhatabaColors.MagicPurple,
                            unfocusedBorderColor = subtleBorder,
                            cursorColor = KhatabaColors.MagicPink
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp, max = 116.dp)
                            .testTag("chat_message_input")
                    )

                    val canSend = inputText.isNotBlank()
                    Box(
                        modifier = Modifier
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(
                                if (canSend) KhatabaColors.MagicHeaderBrush
                                else SolidColor(Color.Gray.copy(alpha = 0.28f))
                            )
                            .clickable(enabled = canSend) {
                                onSend(inputText)
                                inputText = ""
                            }
                            .padding(horizontal = 16.dp)
                            .testTag("chat_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "إرسال",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🚫 هذه المحادثة محظورة حالياً",
                        fontFamily = CairoFontFamily,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "فك الحظر",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFEF4444))
                            .clickable { onToggleBlock() }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isDarkMode: Boolean
) {
    val isMessageRead = message.isRead || message.status == "read"
    val statusIcon = when {
        isMessageRead -> "✓✓"
        message.status == "delivered" -> "✓✓"
        else -> "✓"
    }

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 4.dp else 18.dp,
        bottomEnd = if (isMine) 18.dp else 4.dp
    )

    val isPhotoMessage = message.isImageMessage()
    val resolvedPhotoUrl = message.resolvedImageUrl()

    val incomingBg = if (isDarkMode) Color(0xFF23123F) else Color.White
    val incomingText = if (isDarkMode) Color.White else KhatabaColors.LightTextPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 96.dp, max = 285.dp)
                .clip(bubbleShape)
                .background(
                    if (isMine) KhatabaColors.MagicHeaderBrush
                    else SolidColor(incomingBg)
                )
                .border(
                    width = 1.dp,
                    color = if (isMine) KhatabaColors.SoftGold.copy(alpha = 0.28f)
                    else KhatabaColors.subtleBorderColor(isDarkMode),
                    shape = bubbleShape
                )
                .padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            if (isPhotoMessage && resolvedPhotoUrl.isNotBlank()) {
                ProfilePhotoView(
                    avatarUrl = resolvedPhotoUrl,
                    contentDescription = "صورة مرفقة",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text(
                    text = message.text,
                    fontFamily = TajawalFontFamily,
                    color = if (isMine) Color.White else incomingText,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = formatShortTime(message.timestamp),
                    fontFamily = TajawalFontFamily,
                    color = if (isMine) Color.White.copy(alpha = 0.72f) else incomingText.copy(alpha = 0.6f),
                    fontSize = 9.5.sp
                )
                if (isMine) {
                    Text(
                        text = statusIcon,
                        color = if (isMessageRead) KhatabaColors.SoftGold else Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatFilterChip(
    title: String,
    selected: Boolean,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) KhatabaColors.MagicPurple else KhatabaColors.surfaceCardColor(isDarkMode)
    val txt = if (selected) Color.White else KhatabaColors.primaryTextColor(isDarkMode)

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(
                1.dp,
                if (selected) KhatabaColors.SoftGold.copy(alpha = 0.7f) else KhatabaColors.subtleBorderColor(isDarkMode),
                RoundedCornerShape(50)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontFamily = CairoFontFamily,
            color = txt,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun formatShortTime(iso: String): String {
    if (iso.isBlank()) return "الآن"
    return try {
        val parser = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val clean = iso.substringBefore(".").removeSuffix("Z")
        val date = parser.parse(clean)
        if (date != null) {
            val out = java.text.SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar"))
            out.timeZone = java.util.TimeZone.getDefault()
            out.format(date)
        } else {
            iso
        }
    } catch (_: Exception) {
        if (iso.length >= 16 && iso.contains("T")) {
            iso.substring(11, 16)
        } else iso
    }
}
