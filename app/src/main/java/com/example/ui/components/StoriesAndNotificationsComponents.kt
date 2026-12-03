package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.ARAB_COUNTRIES_19
import com.example.model.AppNotificationItem
import com.example.model.StoryItem
import com.example.ui.screens.FormTextField
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * شريط القصص والحالات بتصميم اجتماعي راقٍ ومندمج مع الخلفية بدون ذكر أي قواعد داخلية لانتهاء المدة.
 */
@Composable
fun StoriesStripSection(
    stories: List<StoryItem>,
    isDarkMode: Boolean,
    currentUserId: String = "",
    onAddStoryClick: () -> Unit,
    onOpenStory: (Int) -> Unit
) {
    val textPrimary = KhatabaColors.primaryTextColor(isDarkMode)
    val textSecondary = KhatabaColors.secondaryTextColor(isDarkMode)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "الحالات والقصص",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                if (stories.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KhatabaColors.MagicPurple.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${stories.size}",
                            fontFamily = CairoFontFamily,
                            color = if (isDarkMode) KhatabaColors.SoftGold else KhatabaColors.MagicPurple,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = "+ إضافة قصة",
                fontFamily = CairoFontFamily,
                color = KhatabaColors.MagicPink,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { onAddStoryClick() }
                    .testTag("add_story_quick_link")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // زر إضافة قصة/حالة جديدة بتصميم دائري أنيق
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onAddStoryClick() }
                    .testTag("add_story_circle_button")
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDarkMode) Color(0xFF21113B) else KhatabaColors.LightElevatedSurface
                            )
                            .border(
                                width = 1.5.dp,
                                color = KhatabaColors.MagicPurple.copy(alpha = 0.45f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("💍", fontSize = 24.sp)
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(KhatabaColors.MagicHeaderBrush)
                            .border(1.5.dp, if (isDarkMode) KhatabaColors.DarkBgTop else Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "إضافة قصة",
                    fontFamily = CairoFontFamily,
                    color = textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            stories.forEachIndexed { index, story ->
                val isMatchmaker = story.authorRole == "matchmaker"
                val isViewedByCurrentUser = currentUserId.isNotBlank() && currentUserId in story.viewers

                // تمييز القصص الجديدة بإطار متدرج ملكي أو ذهبي، والقصص المشاهَدة بإطار هادئ رفيع
                val ringBrush: Brush = when {
                    isViewedByCurrentUser -> SolidColor(
                        if (isDarkMode) Color.White.copy(alpha = 0.22f)
                        else Color(0xFF94A3B8).copy(alpha = 0.45f)
                    )
                    isMatchmaker -> Brush.linearGradient(
                        listOf(KhatabaColors.RoyalGold, KhatabaColors.SoftGold, KhatabaColors.MagicPink)
                    )
                    else -> Brush.linearGradient(
                        listOf(KhatabaColors.MagicPink, KhatabaColors.MagicPurple)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clickable { onOpenStory(index) }
                        .testTag("story_item_${story.id}")
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isViewedByCurrentUser) 1.5.dp else 2.2.dp,
                                    brush = ringBrush,
                                    shape = CircleShape
                                )
                                .padding(3.5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF231140)),
                            contentAlignment = Alignment.Center
                        ) {
                            val previewImg = story.resolvedPhotoUrl().ifBlank { story.authorAvatar }
                            if (previewImg.isNotBlank()) {
                                ProfilePhotoView(
                                    avatarUrl = previewImg,
                                    contentDescription = story.authorName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = if (isMatchmaker) "👑" else "💍",
                                    fontSize = 23.sp
                                )
                            }
                        }

                        if (isMatchmaker) {
                            Box(
                                modifier = Modifier
                                    .offset(x = 1.dp, y = 1.dp)
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(KhatabaColors.RoyalGold)
                                    .border(1.2.dp, if (isDarkMode) KhatabaColors.DarkBgTop else Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "👑",
                                    fontSize = 9.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = story.authorName,
                        fontFamily = CairoFontFamily,
                        color = if (isViewedByCurrentUser) textSecondary else textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (isViewedByCurrentUser) FontWeight.Medium else FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = story.country,
                        fontFamily = TajawalFontFamily,
                        color = textSecondary.copy(alpha = 0.8f),
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun StoryViewerDialog(
    stories: List<StoryItem>,
    initialIndex: Int,
    canDeleteStory: (StoryItem) -> Boolean,
    onViewStory: (StoryItem) -> Unit,
    onDeleteStory: (StoryItem) -> Unit,
    onContactStoryAuthor: (StoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    if (stories.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember(initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (stories.size - 1).coerceAtLeast(0)))
    }
    val safeIndex = currentIndex.coerceIn(0, (stories.size - 1).coerceAtLeast(0))
    if (safeIndex != currentIndex) {
        currentIndex = safeIndex
    }
    val currentStory = stories.getOrNull(safeIndex) ?: run {
        onDismiss()
        return
    }

    var isPaused by remember(currentStory.id) { mutableStateOf(false) }

    val advanceToNextStoryOrDismiss: () -> Unit = {
        if (safeIndex < stories.size - 1) {
            currentIndex = safeIndex + 1
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(currentStory.id) {
        onViewStory(currentStory)
    }

    LaunchedEffect(currentStory.id, isPaused, stories.size) {
        if (!isPaused) {
            delay(7000)
            advanceToNextStoryOrDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val storyTapInteractionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0E051C), Color(0xFF1E0B38), Color(0xFF0B0414))
                    )
                )
                .clickable(
                    interactionSource = storyTapInteractionSource,
                    indication = null,
                    onClick = advanceToNextStoryOrDismiss
                )
                .testTag("story_viewer_tap_area")
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // أعلى القصة: أشرطة التقدم + معلومات الناشر + زر الإغلاق
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        stories.forEachIndexed { idx, _ ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        when {
                                            idx < currentIndex -> Color.White
                                            idx == currentIndex -> KhatabaColors.SoftGold
                                            else -> Color.White.copy(alpha = 0.24f)
                                        }
                                    )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .border(1.5.dp, KhatabaColors.SoftGold.copy(alpha = 0.8f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (currentStory.authorAvatar.isNotBlank()) {
                                    ProfilePhotoView(
                                        avatarUrl = currentStory.authorAvatar,
                                        contentDescription = currentStory.authorName,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(if (currentStory.authorRole == "matchmaker") "👑" else "💍", fontSize = 20.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = currentStory.authorName,
                                        fontFamily = CairoFontFamily,
                                        color = Color.White,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(KhatabaColors.RoyalGold.copy(alpha = 0.18f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (currentStory.authorRole == "matchmaker") "👑 خطابة معتمدة" else "عضو موثق",
                                            fontFamily = CairoFontFamily,
                                            color = KhatabaColors.SoftGold,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = "📍 ${currentStory.country} • 👁️ ${currentStory.viewsCount} مشاهدة",
                                    fontFamily = TajawalFontFamily,
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .clickable { isPaused = !isPaused }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isPaused) "▶️ تشغيل" else "⏸️ إيقاف",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (canDeleteStory(currentStory)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFEF4444).copy(alpha = 0.22f))
                                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            onDeleteStory(currentStory)
                                            if (stories.size <= 1) onDismiss()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "حذف",
                                        fontFamily = CairoFontFamily,
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable { onDismiss() }
                                    .testTag("story_viewer_close_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✕", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // وسط القصة: الصورة أو النص بتصميم هادئ وأنيق (النقر في أي مكان ينقل فوراً للقصة التالية)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF1A0D30))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val storyPhoto = currentStory.resolvedPhotoUrl()
                    if (storyPhoto.isNotBlank()) {
                        ProfilePhotoView(
                            avatarUrl = storyPhoto,
                            contentDescription = currentStory.text,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (currentStory.text.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color(0xCC0D051B))
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = currentStory.text,
                                    fontFamily = TajawalFontFamily,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("💍", fontSize = 44.sp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = currentStory.text,
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                lineHeight = 28.sp
                            )
                        }
                    }
                }

                // أسفل القصة: التنقل بين القصص + زر مراسلة صاحب القصة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentIndex > 0) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { currentIndex-- }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("السابق", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(KhatabaColors.MagicHeaderBrush)
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .clickable {
                                onDismiss()
                                onContactStoryAuthor(currentStory)
                            }
                            .testTag("story_contact_author_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "💬 مراسلة صاحب القصة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (currentIndex < stories.size - 1) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { currentIndex++ }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("التالي", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddStoryDialog(
    defaultCountry: String = "السعودية",
    isPublishing: Boolean = false,
    onCompressPhoto: suspend (android.net.Uri) -> String?,
    onUploadPhotoResult: (suspend (android.net.Uri) -> Result<String>)? = null,
    onPublishStory: (text: String, photoBase64: String, country: String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var storyText by remember { mutableStateOf("") }
    var storyCountry by remember { mutableStateOf(defaultCountry.ifBlank { "السعودية" }) }
    var photoBase64 by remember { mutableStateOf("") }
    var isCompressing by remember { mutableStateOf(false) }
    var photoUploadError by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressing = true
            photoUploadError = null
            scope.launch {
                if (onUploadPhotoResult != null) {
                    onUploadPhotoResult(uri)
                        .onSuccess { uploadedUrl ->
                            photoBase64 = uploadedUrl
                            photoUploadError = null
                        }
                        .onFailure { err ->
                            photoUploadError = err.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: err.message?.takeIf { it.isNotBlank() }
                                ?: "تعذر رفع صورة القصة إلى Supabase Storage، يرجى المحاولة مجدداً."
                        }
                } else {
                    val b64 = onCompressPhoto(uri)
                    if (!b64.isNullOrBlank()) {
                        photoBase64 = b64
                        photoUploadError = null
                    } else {
                        photoUploadError = "تعذر رفع صورة القصة إلى Supabase Storage، يرجى المحاولة مجدداً."
                    }
                }
                isCompressing = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF170B2C))
                .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "✨ إضافة قصة جديدة",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "شارك نبذة مختصرة أو صورة في شريط القصص",
                        fontFamily = TajawalFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 11.5.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 1. اختيار الدولة
            Text(
                text = "📍 الدولة:",
                fontFamily = CairoFontFamily,
                color = KhatabaColors.SoftGold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (c in ARAB_COUNTRIES_19) {
                    val selected = storyCountry == c.name
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) KhatabaColors.MagicPurple else Color(0xFF241342))
                            .border(
                                1.dp,
                                if (selected) KhatabaColors.SoftGold.copy(alpha = 0.7f) else Color.Transparent,
                                RoundedCornerShape(50)
                            )
                            .clickable { storyCountry = c.name }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = c.labelWithFlag,
                            fontFamily = TajawalFontFamily,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. محتوى القصة النصي
            Text(
                text = "✍️ محتوى القصة:",
                fontFamily = CairoFontFamily,
                color = KhatabaColors.SoftGold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            FormTextField(
                value = storyText,
                onValueChange = { if (it.length <= 350) storyText = it },
                label = "نص القصة أو النبذة المختصرة (${storyText.length}/350) *",
                placeholder = "اكتب نبذة مختصرة أو مواصفاتك للزواج...",
                singleLine = false,
                minHeightDp = 96
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 3. الصورة المرفقة ومعاينة قبل النشر
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1F0E3A))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "📸 صورة القصة (اختياري)",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "اختر صورة واضحة وستظهر معاينتها قبل النشر",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFBBAED3),
                            fontSize = 11.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF28134A))
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable(enabled = !isCompressing) {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (isCompressing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "جاري التحضير...",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Text(
                                text = if (photoBase64.isBlank()) "اختيار صورة" else "تغيير الصورة",
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (photoUploadError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = photoUploadError!!,
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "إعادة المحاولة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                    }
                }

                if (photoBase64.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "معاينة القصة قبل النشر:",
                        fontFamily = CairoFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(165.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    ) {
                        ProfilePhotoView(
                            avatarUrl = photoBase64,
                            contentDescription = "معاينة صورة القصة",
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable { photoBase64 = "" }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "حذف الصورة ✕",
                                fontFamily = CairoFontFamily,
                                color = Color(0xFFFCA5A5),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(KhatabaColors.MagicHeaderBrush)
                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !isPublishing && !isCompressing) {
                        onPublishStory(storyText.trim(), photoBase64, storyCountry)
                    }
                    .testTag("publish_story_submit_button"),
                contentAlignment = Alignment.Center
            ) {
                if (isPublishing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "جاري نشر القصة...",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        text = "نشر القصة الآن",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsCenterDialog(
    notifications: List<AppNotificationItem>,
    onNotificationClick: (AppNotificationItem) -> Unit,
    onDismiss: () -> Unit
) {
    var filterTab by remember { mutableStateOf("all") }
    val unreadCount = remember(notifications) { notifications.count { it.isUnread } }
    val displayedNotifications = remember(notifications, filterTab) {
        if (filterTab == "unread") notifications.filter { it.isUnread } else notifications
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF170B2C))
                .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "🔔 مركز الإشعارات",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (unreadCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(KhatabaColors.MagicPink)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$unreadCount جديد",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = "مرتبة حسب الأحدث لمتابعة الرسائل والطلبات والقصص",
                        fontFamily = TajawalFontFamily,
                        color = Color(0xFFBBAED3),
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // تبويبات تصفية الإشعارات (الكل / غير المقروءة)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF120722))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (filterTab == "all") KhatabaColors.MagicPurple else Color.Transparent)
                        .clickable { filterTab = "all" }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "الكل (${notifications.size})",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (filterTab == "unread") KhatabaColors.MagicPurple else Color.Transparent)
                        .clickable { filterTab = "unread" }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "غير المقروءة ($unreadCount)",
                        fontFamily = CairoFontFamily,
                        color = if (unreadCount > 0) KhatabaColors.SoftGold else Color(0xFFCBD5E1),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (displayedNotifications.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔔", fontSize = 26.sp)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (filterTab == "unread") "لا توجد إشعارات غير مقروءة" else "لا توجد إشعارات حالياً",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ستظهر هنا تنبيهات الرسائل الجديدة وطلبات الخطابات المتابَعات فور وصولها.",
                        fontFamily = TajawalFontFamily,
                        color = Color(0xFFBBAED3),
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (item in displayedNotifications) {
                        val categoryLabel = when (item.type) {
                            "message" -> "رسالة جديدة"
                            "matchmaker" -> "طلب خطابة"
                            "story" -> "قصة جديدة"
                            else -> "إشعار"
                        }
                        val formattedTime = remember(item.timestamp) {
                            val raw = item.timestamp.trim()
                            if (raw.contains("T") && raw.length >= 16) {
                                raw.substring(0, 10) + " • " + raw.substring(11, 16)
                            } else {
                                raw
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (item.isUnread) Color(0xFF28134A) else Color(0xFF1E0E38))
                                .border(
                                    width = if (item.isUnread) 1.2.dp else 0.8.dp,
                                    color = if (item.isUnread) KhatabaColors.SoftGold.copy(alpha = 0.7f)
                                    else Color.White.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    onDismiss()
                                    onNotificationClick(item)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (item.isUnread) KhatabaColors.MagicPurple.copy(alpha = 0.35f)
                                        else Color.White.copy(alpha = 0.07f)
                                    )
                                    .border(
                                        1.dp,
                                        if (item.isUnread) KhatabaColors.SoftGold.copy(alpha = 0.5f)
                                        else Color.White.copy(alpha = 0.12f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (item.type) {
                                        "message" -> "💬"
                                        "story" -> "✨"
                                        "matchmaker" -> "👑"
                                        else -> "💍"
                                    },
                                    fontSize = 18.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (item.isUnread) KhatabaColors.RoyalGold.copy(alpha = 0.20f)
                                                else Color.White.copy(alpha = 0.08f)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = categoryLabel,
                                            fontFamily = CairoFontFamily,
                                            color = if (item.isUnread) KhatabaColors.SoftGold else Color(0xFFBBAED3),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (formattedTime.isNotBlank()) {
                                        Text(
                                            text = formattedTime,
                                            fontFamily = TajawalFontFamily,
                                            color = Color(0xFF94A3B8),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.title,
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.subtitle,
                                    fontFamily = TajawalFontFamily,
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.isUnread) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(KhatabaColors.MagicPink)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

