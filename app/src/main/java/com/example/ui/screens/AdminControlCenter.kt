package com.example.ui.screens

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.auth.AdminAuthSecurity
import com.example.model.AdminPlatformSettings
import com.example.model.AdminReportItem
import com.example.model.ChatConversation
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.model.StoryItem
import com.example.ui.KhatabaViewModel
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.launch

private enum class AdminControlTab(val label: String) {
    OVERVIEW("📊 عام وإعدادات"),
    PROFILES("📋 العروض"),
    MATCHMAKERS("👑 الخطابات"),
    STORIES("✨ القصص"),
    CONVERSATIONS("💬 المحادثات"),
    REPORTS("🚨 البلاغات")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminControlCenter(
    allProfiles: List<MarriageProfile>,
    allMatchmakers: List<MatchmakerAccount>,
    viewModel: KhatabaViewModel,
    onOpenAddStory: () -> Unit = {}
) {
    val allStories by viewModel.stories.collectAsState()
    val allConversations by viewModel.conversations.collectAsState()
    val allReports by viewModel.reports.collectAsState()
    val platformSettings by viewModel.platformSettings.collectAsState()
    val adminEmail by viewModel.adminSessionEmail.collectAsState()

    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(AdminControlTab.OVERVIEW) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var backupJsonText by remember { mutableStateOf("") }

    var pendingConfirmTitle by remember { mutableStateOf<String?>(null) }
    var pendingConfirmMessage by remember { mutableStateOf("") }
    var pendingConfirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun requestConfirm(title: String, message: String, action: () -> Unit) {
        pendingConfirmTitle = title
        pendingConfirmMessage = message
        pendingConfirmAction = action
    }

    LaunchedEffect(Unit) {
        viewModel.repository.fetchReportsFromSupabase()
        viewModel.repository.fetchPlatformSettingsFromSupabase()
        viewModel.repository.fetchChatStateFromServer()
    }

    val pendingReportsCount = remember(allReports) {
        allReports.count { !it.status.equals("resolved", ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1B0E33))
            .border(1.2.dp, KhatabaColors.RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("admin_control_center")
    ) {
        // الترويسة العليا مع البريد الرسمي وأزرار التحديث والخروج
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "🛡️ مركز التحكم والإدارة الشاملة",
                    color = KhatabaColors.SoftGold,
                    fontFamily = CairoFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "صلاحيات كاملة • ${adminEmail.ifBlank { AdminAuthSecurity.PRIMARY_ADMIN_EMAIL }}",
                    color = Color(0xFFBBAED3),
                    fontFamily = TajawalFontFamily,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { viewModel.refreshAdminData() }
                        .testTag("admin_refresh_all_button")
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("🔄", fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { viewModel.repository.logoutAll() }
                        .testTag("admin_logout_button")
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        "خروج",
                        color = Color(0xFFFCA5A5),
                        fontFamily = CairoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // مؤشرات إحصائية حية لكل مكونات التطبيق
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdminStatBadge("العروض", allProfiles.size.toString(), Color(0xFF38BDF8)) {
                selectedTab = AdminControlTab.PROFILES
            }
            AdminStatBadge("الخطابات", allMatchmakers.size.toString(), KhatabaColors.SoftGold) {
                selectedTab = AdminControlTab.MATCHMAKERS
            }
            AdminStatBadge("القصص", allStories.size.toString(), Color(0xFFC084FC)) {
                selectedTab = AdminControlTab.STORIES
            }
            AdminStatBadge("المحادثات", allConversations.size.toString(), Color(0xFF34D399)) {
                selectedTab = AdminControlTab.CONVERSATIONS
            }
            AdminStatBadge(
                label = "البلاغات",
                value = if (pendingReportsCount > 0) "$pendingReportsCount جديد" else allReports.size.toString(),
                accent = if (pendingReportsCount > 0) Color(0xFFF43F5E) else Color(0xFF94A3B8)
            ) {
                selectedTab = AdminControlTab.REPORTS
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // شريط تبويبات الإدارة الشاملة
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (tab in AdminControlTab.entries) {
                val active = selectedTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) KhatabaColors.RoyalGold else Color(0xFF281548))
                        .border(
                            width = 1.dp,
                            color = if (active) KhatabaColors.SoftGold else Color.White.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { selectedTab = tab }
                        .testTag("admin_tab_${tab.name.lowercase()}")
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) Color(0xFF1A0E2E) else Color.White,
                        fontFamily = CairoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            AdminControlTab.OVERVIEW -> {
                AdminOverviewAndSettingsTab(
                    platformSettings = platformSettings,
                    viewModel = viewModel,
                    onOpenAddStory = onOpenAddStory,
                    onOpenBackup = {
                        backupJsonText = viewModel.repository.exportProfilesJsonBackup()
                        showBackupDialog = true
                    },
                    onRequestConfirm = ::requestConfirm
                )
            }

            AdminControlTab.PROFILES -> {
                AdminProfilesTab(
                    allProfiles = allProfiles,
                    viewModel = viewModel,
                    onRequestConfirm = ::requestConfirm
                )
            }

            AdminControlTab.MATCHMAKERS -> {
                AdminMatchmakersTab(
                    allMatchmakers = allMatchmakers,
                    allProfiles = allProfiles,
                    viewModel = viewModel,
                    onRequestConfirm = ::requestConfirm
                )
            }

            AdminControlTab.STORIES -> {
                AdminStoriesTab(
                    allStories = allStories,
                    viewModel = viewModel,
                    onOpenAddStory = onOpenAddStory,
                    onRequestConfirm = ::requestConfirm
                )
            }

            AdminControlTab.CONVERSATIONS -> {
                AdminConversationsTab(
                    allConversations = allConversations,
                    viewModel = viewModel,
                    onRequestConfirm = ::requestConfirm
                )
            }

            AdminControlTab.REPORTS -> {
                AdminReportsTab(
                    allReports = allReports,
                    allProfiles = allProfiles,
                    viewModel = viewModel,
                    onRequestConfirm = ::requestConfirm
                )
            }
        }
    }

    // نافذة تأكيد الإجراءات الحساسة والحذف النهائي
    if (pendingConfirmTitle != null) {
        AlertDialog(
            onDismissRequest = {
                pendingConfirmTitle = null
                pendingConfirmAction = null
            },
            containerColor = Color(0xFF170B2C),
            title = {
                Text(
                    text = pendingConfirmTitle.orEmpty(),
                    color = Color(0xFFFCA5A5),
                    fontFamily = CairoFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = pendingConfirmMessage,
                    color = Color(0xFFE2E8F0),
                    fontFamily = TajawalFontFamily,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val action = pendingConfirmAction
                        pendingConfirmTitle = null
                        pendingConfirmAction = null
                        action?.invoke()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("تأكيد التنفيذ", color = Color.White, fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingConfirmTitle = null
                        pendingConfirmAction = null
                    }
                ) {
                    Text("إلغاء", color = Color(0xFFCBD5E1), fontFamily = CairoFontFamily)
                }
            }
        )
    }

    if (showBackupDialog) {
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text(
                    text = "📦 تصدير / استعادة النسخة الاحتياطية JSON",
                    color = Color.White,
                    fontFamily = CairoFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column {
                    Text(
                        text = "يمكنك نسخ بيانات الطلبات الكاملة أو لصق ملف JSON لاستعادته إلى Supabase:",
                        color = Color(0xFFBBAED3),
                        fontFamily = TajawalFontFamily,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FormTextField(
                        value = backupJsonText,
                        onValueChange = { backupJsonText = it },
                        label = "بيانات JSON",
                        singleLine = false,
                        minHeightDp = 150
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(backupJsonText))
                            viewModel.showToast("تم نسخ النسخة الاحتياطية JSON للحافظة ✓")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = KhatabaColors.MagicPurple)
                    ) {
                        Text("نسخ JSON", color = Color.White, fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val res = viewModel.repository.importProfilesJsonBackup(backupJsonText)
                                res.onSuccess { count ->
                                    showBackupDialog = false
                                    viewModel.showToast("تمت استعادة $count طلب إلى Supabase ✓")
                                }.onFailure {
                                    viewModel.showToast("صيغة ملف JSON غير صالحة")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Text("استعادة JSON", color = Color.White, fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) {
                    Text("إغلاق", color = Color(0xFFBBAED3), fontFamily = TajawalFontFamily)
                }
            }
        )
    }
}

@Composable
private fun AdminOverviewAndSettingsTab(
    platformSettings: AdminPlatformSettings,
    viewModel: KhatabaViewModel,
    onOpenAddStory: () -> Unit,
    onOpenBackup: () -> Unit,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    var bannerText by remember(platformSettings.announcementBanner) {
        mutableStateOf(platformSettings.announcementBanner)
    }
    var supportWhatsApp by remember(platformSettings.supportWhatsApp) {
        mutableStateOf(platformSettings.supportWhatsApp)
    }
    var allowNewPosts by remember(platformSettings.allowNewPosts) {
        mutableStateOf(platformSettings.allowNewPosts)
    }

    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }

    Text(
        text = "⚡ إجراءات الإدارة الفورية والشاملة",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AdminActionButton(
            text = "+ إضافة عرض زواج",
            background = KhatabaColors.MagicHeaderBrush,
            modifier = Modifier.weight(1f),
            testTag = "admin_add_profile_button"
        ) {
            viewModel.openAddRequestModal(null)
        }
        AdminActionButton(
            text = "+ نشر قصة إدارية",
            backgroundColor = Color(0xFF7C3AED),
            modifier = Modifier.weight(1f),
            testTag = "admin_add_story_button"
        ) {
            onOpenAddStory()
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AdminActionButton(
            text = "✓ توثيق كل العروض",
            backgroundColor = Color(0xFF10B981),
            modifier = Modifier.weight(1f),
            testTag = "admin_approve_all_button"
        ) {
            viewModel.approveAllProfilesBulk()
        }
        AdminActionButton(
            text = "📦 نسخ/استعادة JSON",
            backgroundColor = KhatabaColors.MagicPurple,
            modifier = Modifier.weight(1f),
            testTag = "admin_json_backup_button"
        ) {
            onOpenBackup()
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AdminActionButton(
            text = "🖼️ إظهار كل الصور",
            backgroundColor = Color(0xFF0284C7),
            modifier = Modifier.weight(1f)
        ) {
            onRequestConfirm(
                "إظهار جميع الصور",
                "هل تريد جعل صور جميع العروض مرئية للجميع؟"
            ) {
                viewModel.setAllPhotosPrivacyBulk(hideAll = false)
            }
        }
        AdminActionButton(
            text = "🔒 تمويه كل الصور",
            backgroundColor = Color(0xFFD97706),
            modifier = Modifier.weight(1f)
        ) {
            onRequestConfirm(
                "تمويه جميع الصور",
                "هل تريد إخفاء/تمويه صور جميع العروض دفعة واحدة؟"
            ) {
                viewModel.setAllPhotosPrivacyBulk(hideAll = true)
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    val isMigrating by viewModel.isMigratingToSupabase.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(KhatabaColors.RoyalGold)
            .clickable(enabled = !isMigrating) { viewModel.migrateFirestoreDataToSupabase() }
            .testTag("admin_migrate_firestore_button"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMigrating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color(0xFF1A0E2E),
                    strokeWidth = 2.dp
                )
            }
            Text(
                text = if (isMigrating) "جاري ترحيل البيانات إلى Supabase..." else "🔄 ترحيل البيانات من Firestore إلى Supabase",
                color = Color(0xFF1A0E2E),
                fontFamily = CairoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
    Spacer(modifier = Modifier.height(14.dp))

    // التحكم الحي بإعدادات المنصة وإعلان الشاشة الرئيسية
    Text(
        text = "⚙️ إعدادات المنصة الحية (Supabase)",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    FormTextField(
        value = bannerText,
        onValueChange = { bannerText = it },
        label = "شريط إعلان/تنبيه علوي لجميع المستخدمين (اتركه فارغاً لإخفائه)",
        singleLine = false,
        minHeightDp = 70
    )
    Spacer(modifier = Modifier.height(8.dp))
    FormTextField(
        value = supportWhatsApp,
        onValueChange = { supportWhatsApp = it.filter { c -> c.isDigit() } },
        label = "رقم واتساب الإدارة والدعم الفني",
        keyboardType = KeyboardType.Phone
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF241342))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "السماح للأعضاء بنشر عروض جديدة",
            color = Color.White,
            fontFamily = CairoFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Switch(
            checked = allowNewPosts,
            onCheckedChange = { allowNewPosts = it },
            colors = SwitchDefaults.colors(checkedThumbColor = KhatabaColors.RoyalGold)
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    AdminActionButton(
        text = "💾 حفظ وتطبيق إعدادات المنصة للجميع",
        backgroundColor = Color(0xFF10B981),
        modifier = Modifier.fillMaxWidth(),
        testTag = "admin_save_platform_settings_button"
    ) {
        viewModel.savePlatformSettings(
            platformSettings.copy(
                announcementBanner = bannerText.trim(),
                supportWhatsApp = supportWhatsApp.trim().ifBlank { "966556164209" },
                allowNewPosts = allowNewPosts
            )
        )
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
    Spacer(modifier = Modifier.height(14.dp))

    // أمان حساب الإدارة وتغيير كلمة المرور
    Text(
        text = "🔐 أمان حساب الإدارة (${AdminAuthSecurity.PRIMARY_ADMIN_EMAIL})",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))
    FormTextField(
        value = currentPass,
        onValueChange = { currentPass = it },
        label = "كلمة المرور الحالية",
        isPassword = true
    )
    Spacer(modifier = Modifier.height(8.dp))
    FormTextField(
        value = newPass,
        onValueChange = { newPass = it },
        label = "كلمة المرور الجديدة (6 أحرف على الأقل)",
        isPassword = true
    )
    Spacer(modifier = Modifier.height(10.dp))
    AdminActionButton(
        text = "🔐 تحديث كلمة مرور الإدارة",
        backgroundColor = Color(0xFF6366F1),
        modifier = Modifier.fillMaxWidth(),
        testTag = "admin_update_password_button"
    ) {
        viewModel.updateAdminPassword(currentPass, newPass) {
            currentPass = ""
            newPass = ""
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminProfilesTab(
    allProfiles: List<MarriageProfile>,
    viewModel: KhatabaViewModel,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") }
    var visibleLimit by remember(searchQuery, filterMode) { mutableStateOf(30) }
    var pendingPhotoTargetProfile by remember { mutableStateOf<MarriageProfile?>(null) }
    val updatingPhotoProfileId by viewModel.updatingPhotoProfileId.collectAsState()

    val adminPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = pendingPhotoTargetProfile
        pendingPhotoTargetProfile = null
        if (uri != null && target != null) {
            viewModel.replaceProfilePhotoDirect(target, uri)
        }
    }

    val filtered = remember(allProfiles, searchQuery, filterMode) {
        val q = searchQuery.trim()
        allProfiles.filter { p ->
            val modeOk = when (filterMode) {
                "unverified" -> !p.isVerified
                "hidden_photo" -> p.photoPrivacy == "hidden" || !p.photoVisible
                "chat_only" -> p.chatOnly
                else -> true
            }
            val qOk = q.isBlank() ||
                p.id.contains(q, ignoreCase = true) ||
                p.name.contains(q, ignoreCase = true) ||
                p.country.contains(q, ignoreCase = true) ||
                p.region.contains(q, ignoreCase = true) ||
                p.matchmakerName.contains(q, ignoreCase = true)
            modeOk && qOk
        }
    }
    val displayed = remember(filtered, visibleLimit) { filtered.take(visibleLimit) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "📋 إدارة العروض والصور (${filtered.size} / ${allProfiles.size})",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        AdminChipAction("+ عرض جديد", Color(0xFF38BDF8)) {
            viewModel.openAddRequestModal(null)
        }
    }
    Spacer(modifier = Modifier.height(8.dp))

    FormTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = "🔍 بحث برقم العرض أو الاسم أو الدولة أو المدينة..."
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val filters = listOf(
            "all" to "الكل",
            "unverified" to "غير موثق",
            "hidden_photo" to "صور مخفية",
            "chat_only" to "شات فقط"
        )
        for ((key, label) in filters) {
            val active = filterMode == key
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) KhatabaColors.SoftGold else Color(0xFF281548))
                    .clickable { filterMode = key }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = label,
                    color = if (active) Color(0xFF1A0E2E) else Color.White,
                    fontFamily = CairoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (filtered.isEmpty()) {
        AdminEmptyState("لا توجد عروض مطابقة للفلتر الحالي")
    } else {
        for (p in displayed) {
            val isUpdatingThisPhoto = updatingPhotoProfileId == p.id
            val avatarUrl = p.getSafeAvatarUrl()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // معاينة مصغرة لصورة الطلب (اضغط عليها لتغيير الصورة مباشرة)
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0D33))
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .clickable(enabled = !isUpdatingThisPhoto) {
                                pendingPhotoTargetProfile = p
                                adminPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isUpdatingThisPhoto) {
                            CircularProgressIndicator(
                                color = KhatabaColors.SoftGold,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else if (avatarUrl.isNotBlank()) {
                            ProfilePhotoView(
                                avatarUrl = avatarUrl,
                                contentDescription = p.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = if (p.effectiveFemale) "👰‍♀️" else "🤵‍♂️",
                                fontSize = 22.sp
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#${p.id} • ${p.name}",
                            color = Color.White,
                            fontFamily = CairoFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${p.country} - ${p.region} • ${p.age} سنة • ${p.maritalStatus}",
                            color = Color(0xFFBBAED3),
                            fontFamily = TajawalFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (p.isVerified) "✓ موثق" else "معلق",
                        color = if (p.isVerified) Color(0xFF38BDF8) else KhatabaColors.SoftGold,
                        fontFamily = CairoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminChipAction(
                        text = if (isUpdatingThisPhoto) "⏳ جاري الرفع..." else "📷 تغيير الصورة",
                        color = Color(0xFF0EA5E9)
                    ) {
                        if (!isUpdatingThisPhoto) {
                            pendingPhotoTargetProfile = p
                            adminPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    }
                    AdminChipAction("✏️ تعديل كامل", Color(0xFF38BDF8)) {
                        viewModel.openAddRequestModal(p)
                    }
                    AdminChipAction(
                        text = if (p.photoPrivacy == "hidden") "🖼️ إظهار الصورة" else "🔒 تمويه الصورة",
                        color = Color(0xFFF59E0B)
                    ) { viewModel.toggleProfilePhotoPrivacy(p) }
                    if (avatarUrl.isNotBlank()) {
                        AdminChipAction("🚫 إزالة الصورة", Color(0xFF94A3B8)) {
                            onRequestConfirm(
                                "إزالة صورة العرض",
                                "هل تريد إزالة الصورة الشخصية من العرض #${p.id} (${p.name})؟"
                            ) {
                                viewModel.removeProfilePhotoDirect(p)
                            }
                        }
                    }
                    AdminChipAction(
                        text = if (p.isVerified) "إلغاء التوثيق" else "✓ توثيق",
                        color = Color(0xFF10B981)
                    ) { viewModel.toggleProfileVerification(p) }
                    AdminChipAction(
                        text = if (p.chatOnly) "📱 فتح واتساب" else "💬 شات فقط",
                        color = Color(0xFFC084FC)
                    ) { viewModel.toggleProfileChatOnly(p) }
                    AdminChipAction("👁️ فتح", Color(0xFFCBD5E1)) {
                        viewModel.openProfileSpotlight(p)
                    }
                    AdminChipAction("🗑️ حذف", Color(0xFFEF4444)) {
                        onRequestConfirm(
                            "حذف العرض نهائياً",
                            "هل تريد حذف العرض #${p.id} (${p.name}) نهائياً من قاعدة البيانات؟"
                        ) {
                            viewModel.deleteProfile(p.id)
                        }
                    }
                }
            }
        }

        if (filtered.size > visibleLimit) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KhatabaColors.MagicPurple.copy(alpha = 0.25f))
                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable { visibleLimit += 30 }
                    .testTag("admin_load_more_profiles_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "عرض المزيد (${displayed.size} من ${filtered.size})",
                    color = KhatabaColors.SoftGold,
                    fontFamily = CairoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminMatchmakersTab(
    allMatchmakers: List<MatchmakerAccount>,
    allProfiles: List<MarriageProfile>,
    viewModel: KhatabaViewModel,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var newMmUsername by remember { mutableStateOf("") }
    var newMmDisplayName by remember { mutableStateOf("") }
    var newMmPhone by remember { mutableStateOf("966") }
    var newMmPassword by remember { mutableStateOf("") }

    Text(
        text = "👑 إضافة أو تعديل حساب خطابة معتمدة",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormTextField(
            value = newMmUsername,
            onValueChange = { newMmUsername = it },
            label = "اليوزر (بدون @)",
            modifier = Modifier.weight(1f)
        )
        FormTextField(
            value = newMmDisplayName,
            onValueChange = { newMmDisplayName = it },
            label = "اسم الخطابة",
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FormTextField(
            value = newMmPhone,
            onValueChange = { newMmPhone = it.filter { c -> c.isDigit() } },
            label = "رقم واتساب الخطابة",
            keyboardType = KeyboardType.Phone,
            modifier = Modifier.weight(1f)
        )
        FormTextField(
            value = newMmPassword,
            onValueChange = { newMmPassword = it },
            label = "كلمة المرور",
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(KhatabaColors.RoyalGold)
            .clickable {
                if (newMmUsername.isBlank()) {
                    viewModel.showToast("يرجى إدخال اسم المستخدم للخطابة")
                } else {
                    scope.launch {
                        viewModel.repository.saveOrUpdateMatchmaker(
                            MatchmakerAccount(
                                username = newMmUsername,
                                displayName = newMmDisplayName.ifBlank { "الخطابة $newMmUsername" },
                                phone = newMmPhone,
                                password = newMmPassword.trim()
                            )
                        )
                        newMmUsername = ""
                        newMmDisplayName = ""
                        newMmPassword = ""
                        viewModel.showToast("تم حفظ وتفعيل حساب الخطابة في Supabase بنجاح ✓")
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "+ حفظ وتفعيل حساب الخطابة",
            color = Color(0xFF1A0E2E),
            fontFamily = CairoFontFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }

    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "📜 جميع الخطابات المسجلات (${allMatchmakers.size})",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    if (allMatchmakers.isEmpty()) {
        AdminEmptyState("لا توجد حسابات خطابات مسجلة حالياً")
    } else {
        for (mm in allMatchmakers) {
            val count = allProfiles.count {
                it.matchmakerUsername.equals(mm.cleanId, ignoreCase = true) ||
                    it.matchmakerName.equals(mm.displayName, ignoreCase = true)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${mm.displayName} (@${mm.cleanId})",
                            color = Color.White,
                            fontFamily = CairoFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "واتساب: ${mm.phone.ifBlank { "غير محدد" }} • العروض: $count",
                            color = Color(0xFFBBAED3),
                            fontFamily = TajawalFontFamily,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = if (mm.isArchived) "موقوفة" else "✓ نشطة",
                        color = if (mm.isArchived) Color(0xFFFCA5A5) else Color(0xFF34D399),
                        fontFamily = CairoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminChipAction("✏️ تعديل", Color(0xFF38BDF8)) {
                        newMmUsername = mm.cleanId
                        newMmDisplayName = mm.displayName
                        newMmPhone = mm.phone
                    }
                    AdminChipAction("📋 عروضها", KhatabaColors.SoftGold) {
                        viewModel.filterByMatchmaker(mm.cleanId)
                    }
                    AdminChipAction(
                        text = if (mm.isArchived) "✓ تفعيل" else "⏸️ إيقاف",
                        color = Color(0xFFF59E0B)
                    ) {
                        viewModel.toggleMatchmakerArchive(mm)
                    }
                    AdminChipAction("🗑️ حذف", Color(0xFFEF4444)) {
                        onRequestConfirm(
                            "حذف حساب الخطابة",
                            "هل تريد حذف الخطابة ${mm.displayName} (@${mm.cleanId}) نهائياً من Supabase؟"
                        ) {
                            viewModel.deleteMatchmaker(mm.cleanId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStoriesTab(
    allStories: List<StoryItem>,
    viewModel: KhatabaViewModel,
    onOpenAddStory: () -> Unit,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "✨ إدارة جميع القصص والحالات (${allStories.size})",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        AdminChipAction("+ نشر قصة", Color(0xFFC084FC)) {
            onOpenAddStory()
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    if (allStories.isEmpty()) {
        AdminEmptyState("لا توجد قصص أو حالات منشورة حالياً")
    } else {
        for (s in allStories) {
            val mediaPreview = s.resolvedPhotoUrl()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mediaPreview.isNotBlank()) {
                    ProfilePhotoView(
                        avatarUrl = mediaPreview,
                        contentDescription = s.authorName,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${s.authorName.ifBlank { "عضو" }} • ${if (mediaPreview.isNotBlank()) "📷 صورة" else "📝 نص"}",
                        color = Color.White,
                        fontFamily = CairoFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (s.text.isNotBlank()) {
                        Text(
                            text = s.text,
                            color = Color(0xFFD8D0EC),
                            fontFamily = TajawalFontFamily,
                            fontSize = 11.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "المشاهدات: ${s.viewsCount} • الدولة: ${s.country.ifBlank { "-" }}",
                        color = Color(0xFF94A3B8),
                        fontFamily = TajawalFontFamily,
                        fontSize = 10.5.sp
                    )
                }
                AdminChipAction("🗑️ حذف", Color(0xFFEF4444)) {
                    onRequestConfirm(
                        "حذف القصة نهائياً",
                        "هل تريد حذف قصة (${s.authorName}) نهائياً من Supabase؟"
                    ) {
                        viewModel.deleteStory(s.id)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminConversationsTab(
    allConversations: List<ChatConversation>,
    viewModel: KhatabaViewModel,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    Text(
        text = "💬 الإشراف على جميع المحادثات (${allConversations.size})",
        color = KhatabaColors.SoftGold,
        fontFamily = CairoFontFamily,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(10.dp))

    if (allConversations.isEmpty()) {
        AdminEmptyState("لا توجد محادثات مسجلة حالياً")
    } else {
        for (c in allConversations) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                val participantsTitle = listOf(c.participantAName, c.participantBName)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" ↔ ")
                    .ifBlank { c.id }
                Text(
                    text = "$participantsTitle (${c.messages.size} رسالة)",
                    color = Color.White,
                    fontFamily = CairoFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = c.lastMessage.ifBlank { "بدون رسائل نصية" },
                    color = Color(0xFFBBAED3),
                    fontFamily = TajawalFontFamily,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminChipAction("💬 فتح والرد", Color(0xFF38BDF8)) {
                        viewModel.openAdminConversation(c.id)
                    }
                    AdminChipAction(
                        text = if (c.isBlocked) "🔓 فك الحظر" else "🚫 حظر",
                        color = Color(0xFFF59E0B)
                    ) {
                        viewModel.toggleBlockConversation(c.id)
                    }
                    AdminChipAction("🗑️ حذف نهائي", Color(0xFFEF4444)) {
                        onRequestConfirm(
                            "حذف المحادثة نهائياً",
                            "سيتم حذف المحادثة وجميع رسائلها نهائياً من Supabase. هل تريد المتابعة؟"
                        ) {
                            viewModel.deleteConversationAdmin(c.id)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminReportsTab(
    allReports: List<AdminReportItem>,
    allProfiles: List<MarriageProfile>,
    viewModel: KhatabaViewModel,
    onRequestConfirm: (String, String, () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "🚨 البلاغات الواردة (${allReports.size})",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        AdminChipAction("🔄 تحديث", Color(0xFF38BDF8)) {
            scope.launch { viewModel.repository.fetchReportsFromSupabase() }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))

    if (allReports.isEmpty()) {
        AdminEmptyState("لا توجد بلاغات مسجلة حالياً — المنصة نظيفة ✨")
    } else {
        for (r in allReports) {
            val matchedProfile = allProfiles.firstOrNull { it.id == r.reportedId }
            val isResolved = r.status.equals("resolved", ignoreCase = true)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(
                        0.8.dp,
                        if (isResolved) Color(0xFF10B981).copy(alpha = 0.35f) else Color(0xFFF43F5E).copy(alpha = 0.45f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "المُبلَّغ عنه: ${r.reportedId.ifBlank { "-" }}",
                        color = Color.White,
                        fontFamily = CairoFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isResolved) "✓ تمت المعالجة" else "⏳ قيد المراجعة",
                        color = if (isResolved) Color(0xFF34D399) else Color(0xFFFCA5A5),
                        fontFamily = CairoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "السبب: ${r.reason.ifBlank { "بلاغ عام" }}",
                    color = Color(0xFFE2E8F0),
                    fontFamily = TajawalFontFamily,
                    fontSize = 12.sp
                )
                Text(
                    text = "المُبلِّغ: ${r.reporterId.ifBlank { "زائر" }}",
                    color = Color(0xFF94A3B8),
                    fontFamily = TajawalFontFamily,
                    fontSize = 10.5.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isResolved) {
                        AdminChipAction("✓ تم المعالجة", Color(0xFF10B981)) {
                            viewModel.updateReportStatus(r.id, "resolved")
                        }
                    }
                    if (matchedProfile != null) {
                        AdminChipAction("👁️ فتح العرض", Color(0xFF38BDF8)) {
                            viewModel.openProfileSpotlight(matchedProfile)
                        }
                        AdminChipAction("🗑️ حذف العرض", Color(0xFFF59E0B)) {
                            onRequestConfirm(
                                "حذف العرض المبلغ عنه",
                                "هل تريد حذف العرض #${matchedProfile.id} (${matchedProfile.name}) نهائياً؟"
                            ) {
                                viewModel.deleteProfile(matchedProfile.id)
                                viewModel.updateReportStatus(r.id, "resolved")
                            }
                        }
                    }
                    AdminChipAction("🗑️ حذف البلاغ", Color(0xFFEF4444)) {
                        viewModel.deleteReport(r.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatBadge(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = accent,
            fontFamily = CairoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            color = Color(0xFFE2E8F0),
            fontFamily = TajawalFontFamily,
            fontSize = 10.5.sp
        )
    }
}

@Composable
private fun AdminActionButton(
    text: String,
    modifier: Modifier = Modifier,
    backgroundColor: Color = KhatabaColors.MagicPurple,
    background: androidx.compose.ui.graphics.Brush? = null,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val bgMod = if (background != null) {
        Modifier.background(background)
    } else {
        Modifier.background(backgroundColor)
    }
    val tagMod = if (testTag != null) Modifier.testTag(testTag) else Modifier
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(bgMod)
            .clickable { onClick() }
            .then(tagMod)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontFamily = CairoFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminChipAction(
    text: String,
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontFamily = CairoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun AdminEmptyState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF241342))
            .padding(vertical = 22.dp, horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            color = Color(0xFFBBAED3),
            fontFamily = TajawalFontFamily,
            fontSize = 12.5.sp
        )
    }
}
