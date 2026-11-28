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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EmailNotVerifiedException
import com.example.model.ARAB_COUNTRIES_19
import com.example.model.MarriageProfile
import com.example.model.MemberAccount
import com.example.model.getCountryFlag
import com.example.ui.BottomNavTab
import com.example.ui.KhatabaViewModel
import com.example.ui.components.ExternalActions
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@Composable
fun AccountPortalScreen(
    viewModel: KhatabaViewModel,
    isDarkMode: Boolean,
    onOpenNotifications: () -> Unit = {},
    onOpenAddStory: () -> Unit = {}
) {
    val currentMember by viewModel.currentMember.collectAsState()
    val currentMatchmaker by viewModel.currentMatchmaker.collectAsState()
    val isAdmin by viewModel.isAdminLoggedIn.collectAsState()
    val allProfiles by viewModel.profiles.collectAsState()
    val allMatchmakers by viewModel.matchmakers.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val requestedPortalTab by viewModel.requestedPortalTab.collectAsState()
    val pendingVerificationEmail by viewModel.pendingVerificationEmail.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedPortalTab by remember {
        mutableStateOf(if (requestedPortalTab == "matchmaker") "matchmaker" else "member")
    }
    var showAdminLoginDialog by remember { mutableStateOf(false) }
    var showAdminDashboardView by remember { mutableStateOf(false) }

    LaunchedEffect(requestedPortalTab) {
        if (requestedPortalTab == "matchmaker") {
            selectedPortalTab = "matchmaker"
            showAdminDashboardView = false
        } else if (requestedPortalTab == "admin") {
            if (isAdmin) {
                showAdminDashboardView = true
            } else {
                showAdminLoginDialog = true
            }
        } else {
            selectedPortalTab = "member"
            showAdminDashboardView = false
        }
    }

    LaunchedEffect(isAdmin) {
        if (isAdmin) {
            showAdminLoginDialog = false
            showAdminDashboardView = true
        } else {
            showAdminDashboardView = false
        }
    }

    val migrationMsg by viewModel.migrationResultDialogMessage.collectAsState()
    val isMigrating by viewModel.isMigratingToSupabase.collectAsState()

    if (migrationMsg != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissMigrationDialog() },
            title = { Text("📊 نتيجة ترحيل البيانات", fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(migrationMsg.orEmpty(), fontFamily = TajawalFontFamily, fontSize = 13.5.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissMigrationDialog() }) {
                    Text("حسناً", fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    val surfaceColor = KhatabaColors.surfaceCardColor(isDarkMode)
    val subtleBorder = KhatabaColors.subtleBorderColor(isDarkMode)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
    ) {
        // زر ترحيل مؤقت في أعلى شاشة حسابي بدون اشتراط تسجيل دخول الإدارة
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KhatabaColors.RoyalGold)
                .clickable(enabled = !isMigrating) {
                    viewModel.migrateFirestoreDataToSupabase()
                }
                .testTag("temp_migrate_firestore_to_supabase_button")
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMigrating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFF1A0E2E), strokeWidth = 2.dp)
                }
                Text(
                    text = if (isMigrating) "جاري ترحيل البيانات إلى Supabase..." else "🔄 ترحيل البيانات من Firestore إلى Supabase",
                    color = Color(0xFF1A0E2E),
                    fontFamily = CairoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // شريط التبديل الأنيق بين حساب الأعضاء وبوابة الخطابات وبوابة الإدارة الشاملة
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(surfaceColor)
                .border(1.dp, subtleBorder, RoundedCornerShape(18.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PortalSwitchTab(
                label = "👤 الأعضاء",
                selected = !showAdminDashboardView && selectedPortalTab == "member",
                isDarkMode = isDarkMode,
                modifier = Modifier.weight(1f),
                onClick = {
                    showAdminDashboardView = false
                    selectedPortalTab = "member"
                    viewModel.setRequestedPortalTab("member")
                }
            )
            PortalSwitchTab(
                label = "👑 الخطابات",
                selected = !showAdminDashboardView && selectedPortalTab == "matchmaker",
                isDarkMode = isDarkMode,
                modifier = Modifier.weight(1f),
                onClick = {
                    showAdminDashboardView = false
                    selectedPortalTab = "matchmaker"
                    viewModel.setRequestedPortalTab("matchmaker")
                }
            )
            PortalSwitchTab(
                label = "🛡️ الإدارة",
                selected = showAdminDashboardView && isAdmin,
                isDarkMode = isDarkMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_portal_switch_button"),
                onClick = {
                    if (isAdmin) {
                        showAdminDashboardView = true
                        viewModel.setRequestedPortalTab("admin")
                    } else {
                        showAdminLoginDialog = true
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (showAdminDashboardView && isAdmin) {
            AdminDashboardSection(
                allProfiles = allProfiles,
                allMatchmakers = allMatchmakers,
                viewModel = viewModel,
                onOpenAddStory = onOpenAddStory
            )
        } else if (selectedPortalTab == "matchmaker") {
            if (currentMatchmaker != null) {
                MatchmakerDashboardSection(
                    matchmaker = currentMatchmaker!!,
                    allProfiles = allProfiles,
                    viewModel = viewModel
                )
            } else {
                MatchmakerLoginSection(viewModel = viewModel)
            }
        } else {
            if (currentMember != null) {
                MemberDashboardSection(
                    member = currentMember!!,
                    allProfiles = allProfiles,
                    favoriteIds = favoriteIds,
                    isDarkMode = isDarkMode,
                    viewModel = viewModel,
                    onOpenNotifications = onOpenNotifications
                )
            } else {
                MemberAuthSection(
                    viewModel = viewModel,
                    allProfiles = allProfiles,
                    favoriteIds = favoriteIds
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isAdmin) "🛡️ فتح لوحة إدارة المنصة" else "إدارة المنصة 🔒",
                fontFamily = CairoFontFamily,
                color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF6B21A8).copy(alpha = 0.7f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        if (isAdmin) {
                            showAdminDashboardView = true
                        } else {
                            showAdminLoginDialog = true
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("admin_subtle_footer_link")
            )
        }
    }

    if (showAdminLoginDialog) {
        var adminEmail by remember { mutableStateOf("") }
        var adminPassword by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAdminLoginDialog = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text(
                    text = "🔒 دخول إدارة المنصة",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "هذه البوابة مخصصة لمدير المنصة فقط وتتحقق من الصلاحيات عبر الخادم الآمن.",
                        fontFamily = TajawalFontFamily,
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                    FormTextField(
                        value = adminEmail,
                        onValueChange = { adminEmail = it },
                        label = "بريد الإدارة الرسمي *",
                        placeholder = "أدخل بريد الإدارة",
                        keyboardType = KeyboardType.Email
                    )
                    FormTextField(
                        value = adminPassword,
                        onValueChange = { adminPassword = it },
                        label = "كلمة مرور الإدارة *",
                        placeholder = "أدخل كلمة المرور",
                        isPassword = true
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KhatabaColors.MagicHeaderBrush)
                            .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .clickable {
                                viewModel.loginAdmin(adminEmail, adminPassword) {
                                    showAdminLoginDialog = false
                                    showAdminDashboardView = true
                                }
                            }
                            .testTag("admin_dialog_login_submit_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🛡️ دخول لوحة الإدارة",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAdminLoginDialog = false }) {
                    Text("إغلاق", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (pendingVerificationEmail != null) {
        AlertDialog(
            onDismissRequest = { viewModel.repository.dismissEmailVerificationModal() },
            containerColor = Color(0xFF170B2C),
            title = {
                Text(
                    text = "📧 تفعيل الحساب عبر البريد الإلكتروني",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "أرسلنا رابط التأكيد إلى بريدك الإلكتروني. يرجى فحص صندوق الوارد أو الرسائل غير المرغوب فيها والضغط على الرابط لتفعيل الحساب.",
                        fontFamily = TajawalFontFamily,
                        color = Color.White,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                    Text(
                        text = "البريد المرسل إليه: $pendingVerificationEmail",
                        fontFamily = CairoFontFamily,
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF241342))
                            .border(1.dp, KhatabaColors.MagicPurple, RoundedCornerShape(14.dp))
                            .clickable {
                                scope.launch {
                                    val res = viewModel.repository.resendEmailVerificationLink()
                                    res.onSuccess {
                                        viewModel.showToast("تم إعادة إرسال رابط التأكيد إلى بريدك الإلكتروني بنجاح 📧")
                                    }.onFailure { err ->
                                        viewModel.showToast(err.message ?: "تعذر إعادة إرسال الرابط")
                                    }
                                }
                            }
                            .testTag("resend_verification_email_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🔄 إعادة إرسال رابط التأكيد",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KhatabaColors.WhatsappGreen)
                            .clickable {
                                scope.launch {
                                    val res = viewModel.repository.checkEmailVerifiedNow()
                                    res.onSuccess { verifiedMember ->
                                        viewModel.showToast("تم تفعيل حسابك بنجاح! مرحباً بك ${verifiedMember.name} ✨")
                                        viewModel.selectBottomTab(BottomNavTab.OFFERS)
                                    }.onFailure { err ->
                                        viewModel.showToast(
                                            err.message ?: "لم يتم تفعيل البريد بعد، يرجى الضغط على الرابط أولاً"
                                        )
                                    }
                                }
                            }
                            .testTag("check_email_verified_now_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✅ لقد ضغطت على الرابط، تحقق الآن",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.repository.dismissEmailVerificationModal() }) {
                    Text("إغلاق", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun PortalSwitchTab(
    label: String,
    selected: Boolean,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val textColor = when {
        selected -> Color.White
        isDarkMode -> Color(0xFFCBD5E1)
        else -> KhatabaColors.LightTextPrimary
    }
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) KhatabaColors.MagicHeaderBrush else androidx.compose.ui.graphics.SolidColor(Color.Transparent))
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) KhatabaColors.SoftGold.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = CairoFontFamily,
            color = textColor,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MemberAuthSection(
    viewModel: KhatabaViewModel,
    allProfiles: List<MarriageProfile>,
    favoriteIds: Set<String>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeAuthView by remember { mutableStateOf("login") } // login | register | favorites
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("male") }
    var selectedCountry by remember { mutableStateOf("السعودية") }
    var selectedRegion by remember { mutableStateOf("الرياض") }
    var isSubmitting by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var inlineErrorMsg by remember { mutableStateOf<String?>(null) }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        scope.launch {
            isGoogleLoading = true
            inlineErrorMsg = null
            val res = viewModel.repository.handleGoogleSignInResult(activityResult.data)
            res.onSuccess { member ->
                viewModel.showToast("مرحباً بك ${member.name} — تم تسجيل دخولك بنجاح ✨")
                viewModel.selectBottomTab(BottomNavTab.OFFERS)
            }.onFailure { err ->
                val msg = err.message ?: "تعذر تسجيل الدخول بحساب Google، يرجى المحاولة مرة أخرى."
                inlineErrorMsg = msg
                viewModel.showToast(msg)
            }
            isGoogleLoading = false
        }
    }

    val favoriteProfiles = remember(allProfiles, favoriteIds) {
        allProfiles.filter { it.id in favoriteIds }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF1B0E33))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            // شريط التبديل بين: تسجيل الدخول / إنشاء حساب / المفضلة
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF120722))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                InternalAccountTabChip(
                    label = "🔑 دخول",
                    selected = activeAuthView == "login",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        activeAuthView = "login"
                        inlineErrorMsg = null
                    }
                )
                InternalAccountTabChip(
                    label = "✨ حساب جديد",
                    selected = activeAuthView == "register",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        activeAuthView = "register"
                        inlineErrorMsg = null
                    }
                )
                InternalAccountTabChip(
                    label = "💖 المفضلة (${favoriteProfiles.size})",
                    selected = activeAuthView == "favorites",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        activeAuthView = "favorites"
                        inlineErrorMsg = null
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (activeAuthView == "favorites") {
                FavoritesShowcaseSection(
                    favoriteProfiles = favoriteProfiles,
                    viewModel = viewModel
                )
            } else {
                val isRegisterMode = activeAuthView == "register"

                Text(
                    text = if (isRegisterMode) "إنشاء حساب عضو جديد" else "تسجيل الدخول إلى حسابك",
                    fontFamily = CairoFontFamily,
                    color = Color.White,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isRegisterMode) {
                        "أنشئ حسابك في خطوات بسيطة للتواصل مع الأعضاء والخطابات وإضافة طلبك"
                    } else {
                        "أدخل بريدك الإلكتروني وكلمة المرور للوصول إلى محادثاتك وطلباتك"
                    },
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFBBAED3),
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (inlineErrorMsg != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚠️ $inlineErrorMsg",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (isRegisterMode) {
                    Text(
                        text = "1. بيانات الحساب الأساسية",
                        fontFamily = CairoFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FormTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            inlineErrorMsg = null
                        },
                        label = "الاسم أو اللقب *",
                        placeholder = "أدخل اسمك أو لقبك"
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                FormTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        inlineErrorMsg = null
                    },
                    label = "البريد الإلكتروني *",
                    placeholder = "example@email.com",
                    keyboardType = KeyboardType.Email
                )
                Spacer(modifier = Modifier.height(8.dp))
                FormTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        inlineErrorMsg = null
                    },
                    label = "كلمة المرور *",
                    placeholder = "أدخل كلمة المرور (6 أحرف على الأقل)",
                    isPassword = true
                )

                if (isRegisterMode) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FormTextField(
                        value = phone,
                        onValueChange = { phone = it.filter { c -> c.isDigit() } },
                        label = "رقم الجوال / الواتساب (اختياري)",
                        placeholder = "مثال: 556164209",
                        keyboardType = KeyboardType.Phone
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "2. الجنس والدولة",
                        fontFamily = CairoFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (gender == "female") KhatabaColors.MagicPink else Color(0xFF241342))
                                .border(
                                    1.dp,
                                    if (gender == "female") Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { gender = "female" }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("👰‍♀️ أنثى (عروسة)", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (gender == "male") KhatabaColors.MaleBorder else Color(0xFF241342))
                                .border(
                                    1.dp,
                                    if (gender == "male") Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { gender = "male" }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🤵‍♂️ ذكر (عريس)", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (c in ARAB_COUNTRIES_19) {
                            val isSel = selectedCountry == c.name
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isSel) KhatabaColors.MagicPurple else Color(0xFF241342))
                                    .border(
                                        1.dp,
                                        if (isSel) KhatabaColors.SoftGold.copy(alpha = 0.7f) else Color.Transparent,
                                        RoundedCornerShape(50)
                                    )
                                    .clickable {
                                        selectedCountry = c.name
                                        selectedRegion = c.cities.firstOrNull() ?: "الرياض"
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                            ) {
                                Text(c.labelWithFlag, fontFamily = TajawalFontFamily, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(enabled = !isSubmitting && !isGoogleLoading) {
                            scope.launch {
                                inlineErrorMsg = null
                                isSubmitting = true
                                if (isRegisterMode) {
                                    when {
                                        name.trim().isBlank() -> {
                                            inlineErrorMsg = "يرجى كتابة الاسم أو اللقب أولاً."
                                            viewModel.showToast(inlineErrorMsg!!)
                                        }
                                        !email.contains("@") || !email.contains(".") -> {
                                            inlineErrorMsg = "يرجى إدخال بريد إلكتروني صحيح."
                                            viewModel.showToast(inlineErrorMsg!!)
                                        }
                                        password.trim().length < 6 -> {
                                            inlineErrorMsg = "يرجى اختيار كلمة مرور لا تقل عن 6 أحرف."
                                            viewModel.showToast(inlineErrorMsg!!)
                                        }
                                        else -> {
                                            val res = viewModel.repository.registerMember(
                                                name = name,
                                                email = email,
                                                password = password,
                                                phone = phone,
                                                gender = gender,
                                                country = selectedCountry,
                                                region = selectedRegion
                                            )
                                            res.onSuccess { sentEmail ->
                                                viewModel.showToast("تم إرسال رابط التفعيل إلى $sentEmail — يرجى تأكيد بريدك للدخول 📧")
                                            }.onFailure { err ->
                                                inlineErrorMsg = err.message ?: "تعذر إنشاء الحساب، يرجى التحقق من البيانات والمحاولة مجدداً."
                                                viewModel.showToast(inlineErrorMsg!!)
                                            }
                                        }
                                    }
                                } else {
                                    when {
                                        email.trim().isBlank() || password.isBlank() -> {
                                            inlineErrorMsg = "يرجى إدخال البريد الإلكتروني وكلمة المرور."
                                            viewModel.showToast(inlineErrorMsg!!)
                                        }
                                        else -> {
                                            val res = viewModel.repository.loginMember(email, password)
                                            res.onSuccess {
                                                viewModel.showToast("مرحباً بعودتك ${it.name} ✨")
                                                viewModel.selectBottomTab(BottomNavTab.OFFERS)
                                            }.onFailure { err ->
                                                if (err !is EmailNotVerifiedException) {
                                                    inlineErrorMsg = err.message ?: "بيانات الدخول غير صحيحة أو الحساب غير موجود."
                                                    viewModel.showToast(inlineErrorMsg!!)
                                                }
                                            }
                                        }
                                    }
                                }
                                isSubmitting = false
                            }
                        }
                        .testTag("member_submit_auth_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSubmitting) {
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
                                text = "جاري التحقق...",
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = if (isRegisterMode) "إنشاء الحساب وإرسال رابط التفعيل"
                            else "تسجيل الدخول بالبريد الإلكتروني",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.14f))
                    )
                    Text(
                        text = "أو المتابعة السريعة",
                        fontFamily = CairoFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.14f))
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .clickable(enabled = !isGoogleLoading && !isSubmitting) {
                            isGoogleLoading = true
                            val intent = viewModel.repository.buildGoogleSignInIntent(context)
                            googleSignInLauncher.launch(intent)
                        }
                        .padding(horizontal = 14.dp)
                        .testTag("google_quick_signin_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4285F4)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "G",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isGoogleLoading) "جاري الدخول..."
                            else "تسجيل دخول سريع بحساب Google",
                            fontFamily = CairoFontFamily,
                            color = Color(0xFF1E1035),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberDashboardSection(
    member: MemberAccount,
    allProfiles: List<MarriageProfile>,
    favoriteIds: Set<String>,
    isDarkMode: Boolean,
    viewModel: KhatabaViewModel,
    onOpenNotifications: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val conversations by viewModel.conversations.collectAsState()
    val blockedConvIds = remember(conversations) {
        conversations.filter { it.isBlocked }.map { it.id }.toSet()
    }

    var internalTab by remember { mutableStateOf("my_requests") } // my_requests | favorites | privacy | settings

    var editName by remember(member) { mutableStateOf(member.name) }
    var editPhone by remember(member) { mutableStateOf(member.phone) }
    var editAvatar by remember(member) { mutableStateOf(member.avatarUrl) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isUploadingAvatar = true
            scope.launch {
                val b64 = viewModel.compressPickedPhoto(uri)
                if (!b64.isNullOrBlank()) {
                    editAvatar = b64
                    viewModel.repository.updateMemberProfile(member.copy(avatarUrl = b64))
                    viewModel.showToast("تم تحديث صورتك الشخصية وحفظها بنجاح ✓")
                } else {
                    viewModel.showToast("تعذر تحديث الصورة، يرجى اختيار صورة أخرى")
                }
                isUploadingAvatar = false
            }
        }
    }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var pendingDeleteProfileId by remember { mutableStateOf<String?>(null) }

    val myProfiles = remember(allProfiles, member) {
        allProfiles.filter {
            (member.id.isNotBlank() && it.ownerId == member.id) ||
                (member.email.isNotBlank() && it.ownerEmail.equals(member.email, ignoreCase = true))
        }
    }

    val favoriteProfiles = remember(allProfiles, favoriteIds) {
        allProfiles.filter { it.id in favoriteIds }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1B0E33))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        // 1. بطاقة معلومات العضو العلوية
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.5.dp, KhatabaColors.SoftGold, CircleShape)
                        .clickable(enabled = !isUploadingAvatar) {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isUploadingAvatar) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else if (editAvatar.isNotBlank()) {
                        ProfilePhotoView(
                            avatarUrl = editAvatar,
                            contentDescription = member.name,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("📸", fontSize = 22.sp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = member.name,
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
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
                        text = member.email,
                        fontFamily = TajawalFontFamily,
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.5.sp
                    )
                    Text(
                        text = "اضغط على الصورة لتغييرها",
                        fontFamily = TajawalFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 10.5.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .clickable { showLogoutConfirm = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("خروج", fontFamily = CairoFontFamily, color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. شريط الأقسام الداخلية لحساب العضو (طلباتي / المفضلة / الخصوصية / الإعدادات)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF120722))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InternalAccountTabChip(
                label = "📋 طلباتي (${myProfiles.size})",
                selected = internalTab == "my_requests",
                modifier = Modifier.weight(1f),
                onClick = { internalTab = "my_requests" }
            )
            InternalAccountTabChip(
                label = "💖 المفضلة (${favoriteProfiles.size})",
                selected = internalTab == "favorites",
                modifier = Modifier.weight(1f),
                onClick = { internalTab = "favorites" }
            )
            InternalAccountTabChip(
                label = "🔒 الخصوصية",
                selected = internalTab == "privacy",
                modifier = Modifier.weight(0.95f),
                onClick = { internalTab = "privacy" }
            )
            InternalAccountTabChip(
                label = "⚙️ الإعدادات",
                selected = internalTab == "settings",
                modifier = Modifier.weight(0.95f),
                onClick = { internalTab = "settings" }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (internalTab) {
            // (أ) قسم طلباتي المنشورة
            "my_requests" -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(KhatabaColors.MagicHeaderBrush)
                        .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable { viewModel.openAddRequestModal(null) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ نشر طلب زواج جديد", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (myProfiles.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF21113B))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("💍", fontSize = 30.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "لم تقم بنشر أي طلب زواج حتى الآن",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "يمكنك نشر ملفك أو طلبك ليظهر للأعضاء والخطابات المعتمدات مع التحكم الكامل بخصوصية صورتك ورقمك.",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFBBAED3),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    for (p in myProfiles) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF241342))
                                .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                                .clickable { viewModel.openProfileSpotlight(p) }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("#${p.id} • ${p.name}", fontFamily = CairoFontFamily, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${p.country} - ${p.region} • ${p.maritalStatus}", fontFamily = TajawalFontFamily, color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "✏️ تعديل",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { viewModel.openAddRequestModal(p) }
                                )
                                Text(
                                    text = "🗑️ حذف",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFFFCA5A5),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { pendingDeleteProfileId = p.id }
                                )
                            }
                        }
                    }
                }
            }

            // (ب) صفحة المفضلة والمحفوظات المتناسقة مع بطاقات الصفحة الرئيسية
            "favorites" -> {
                FavoritesShowcaseSection(
                    favoriteProfiles = favoriteProfiles,
                    viewModel = viewModel
                )
            }

            // (ج) صفحة إعدادات الخصوصية الفعلية
            "privacy" -> {
                PrivacySettingsSection(
                    myProfiles = myProfiles,
                    blockedConversationIds = blockedConvIds,
                    allConversations = conversations,
                    viewModel = viewModel
                )
            }

            // (د) صفحة الإعدادات الشاملة المقسمة إلى مجموعات واضحة
            "settings" -> {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 1. مجموعة إعدادات الحساب وتعديل الملف الشخصي
                    SettingsGroupContainer(
                        icon = "👤",
                        title = "إعدادات الحساب وتعديل الملف الشخصي"
                    ) {
                        FormTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = "الاسم أو اللقب"
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FormTextField(
                            value = editPhone,
                            onValueChange = { editPhone = it.filter { c -> c.isDigit() } },
                            label = "رقم الجوال / الواتساب",
                            keyboardType = KeyboardType.Phone
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .clickable {
                                        scope.launch {
                                            viewModel.repository.updateMemberProfile(
                                                member.copy(name = editName, phone = editPhone, avatarUrl = editAvatar)
                                            )
                                            viewModel.showToast("تم حفظ تعديلات حسابك بنجاح ✓")
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("💾 حفظ التعديلات", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF28134A))
                                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("📸 تغيير الصورة", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // 2. مجموعة الخصوصية
                    SettingsGroupContainer(
                        icon = "🔒",
                        title = "الخصوصية والتحكم بالظهور"
                    ) {
                        SettingsActionRow(
                            icon = "🖼️",
                            title = "خصوصية الصور واستقبال الرسائل",
                            subtitle = "التحكم في إظهار أو إخفاء صور طلباتك وقنوات التواصل والحظر",
                            actionLabel = "إدارة ←",
                            onClick = { internalTab = "privacy" }
                        )
                    }

                    // 3. مجموعة الإشعارات والمظهر
                    SettingsGroupContainer(
                        icon = "🔔",
                        title = "الإشعارات والمظهر"
                    ) {
                        SettingsActionRow(
                            icon = "🔔",
                            title = "مركز الإشعارات والتنبيهات",
                            subtitle = "استعراض الرسائل الجديدة وتنبيهات الخطابات والقصص",
                            actionLabel = "فتح",
                            onClick = onOpenNotifications
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        )
                        SettingsActionRow(
                            icon = if (isDarkMode) "🌙" else "☀️",
                            title = "مظهر التطبيق",
                            subtitle = if (isDarkMode) "الوضع الداكن الملكي مفعّل حالياً" else "الوضع الفاتح الهادئ مفعّل حالياً",
                            actionLabel = if (isDarkMode) "الوضع الفاتح" else "الوضع الداكن",
                            onClick = { viewModel.toggleDarkMode() }
                        )
                    }

                    // 4. مجموعة الأمان
                    SettingsGroupContainer(
                        icon = "🛡️",
                        title = "الأمان وحماية الحساب"
                    ) {
                        SettingsActionRow(
                            icon = "✅",
                            title = "حالة توثيق البريد الإلكتروني",
                            subtitle = "${member.email} • حساب موثق ومفعّل",
                            actionLabel = "موثق ✓",
                            onClick = {}
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        )
                        SettingsActionRow(
                            icon = "🔑",
                            title = "تغيير كلمة المرور",
                            subtitle = "إرسال رابط آمن لتحديث كلمة المرور إلى بريدك الإلكتروني",
                            actionLabel = "إرسال الرابط",
                            onClick = {
                                if (member.email.isNotBlank()) {
                                    FirebaseAuth.getInstance().sendPasswordResetEmail(member.email)
                                        .addOnSuccessListener {
                                            viewModel.showToast("تم إرسال رابط تغيير كلمة المرور إلى ${member.email} 📧")
                                        }
                                        .addOnFailureListener {
                                            viewModel.showToast("تعذر إرسال رابط تغيير كلمة المرور حالياً")
                                        }
                                }
                            }
                        )
                    }

                    // 5. مجموعة المساعدة والدعم
                    SettingsGroupContainer(
                        icon = "💬",
                        title = "المساعدة والدعم الفني"
                    ) {
                        SettingsActionRow(
                            icon = "📲",
                            title = "التواصل مع الدعم الفني عبر واتساب",
                            subtitle = "للاستفسارات أو المساعدة في توثيق الطلبات وحل المشكلات",
                            actionLabel = "مراسلة ↗",
                            onClick = {
                                ExternalActions.openWhatsAppUrl(
                                    context,
                                    ExternalActions.SUPPORT_WHATSAPP_NUMBER,
                                    "السلام عليكم، أحتاج إلى مساعدة في تطبيق خطابة مسيار بخصوص حسابي (${member.email})."
                                )
                            }
                        )
                    }

                    // 6. مجموعة تسجيل الخروج وحذف الحساب
                    SettingsGroupContainer(
                        icon = "🚪",
                        title = "الجلسة وإدارة الحساب"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF28134A))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                    .clickable { showLogoutConfirm = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🚪 تسجيل الخروج", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .clickable { showDeleteConfirm = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🗑️ حذف الحساب", fontFamily = CairoFontFamily, color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // نافذة تأكيد تسجيل الخروج
    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text("🚪 تأكيد تسجيل الخروج", fontFamily = CairoFontFamily, color = KhatabaColors.SoftGold, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل أنت متأكد من رغبتك في تسجيل الخروج من حسابك؟ يمكنك تسجيل الدخول مرة أخرى في أي وقت.",
                    fontFamily = TajawalFontFamily,
                    color = Color.White,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(KhatabaColors.MagicPurple)
                        .clickable {
                            showLogoutConfirm = false
                            viewModel.repository.logoutAll()
                            viewModel.showToast("تم تسجيل الخروج بنجاح")
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("نعم، تسجيل الخروج", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1))
                }
            }
        )
    }

    // نافذة تأكيد حذف طلب زواج
    if (pendingDeleteProfileId != null) {
        val targetId = pendingDeleteProfileId!!
        AlertDialog(
            onDismissRequest = { pendingDeleteProfileId = null },
            containerColor = Color(0xFF170B2C),
            title = {
                Text("🗑️ تأكيد حذف الطلب #$targetId", fontFamily = CairoFontFamily, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل أنت متأكد من حذف هذا الطلب نهائياً؟",
                    fontFamily = TajawalFontFamily,
                    color = Color.White,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444))
                        .clickable {
                            pendingDeleteProfileId = null
                            viewModel.deleteProfile(targetId)
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("نعم، احذف الطلب", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProfileId = null }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1))
                }
            }
        )
    }

    // نافذة تأكيد حذف الحساب نهائياً
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color(0xFF170B2C),
            title = {
                Text("⚠️ تأكيد حذف الحساب", fontFamily = CairoFontFamily, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "هل أنت متأكد من حذف حسابك نهائياً؟ لن تتمكن من استرجاع محادثاتك أو بياناتك بعد الحذف.",
                    fontFamily = TajawalFontFamily,
                    color = Color.White,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444))
                        .clickable {
                            showDeleteConfirm = false
                            viewModel.repository.deleteCurrentMemberAccount()
                            viewModel.showToast("تم حذف حساب العضو بنجاح")
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("نعم، احذف الحساب", fontFamily = CairoFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1))
                }
            }
        )
    }
}

/**
 * قسم المفضلة والمحفوظات: يعرض البطاقات المحفوظة بتصميم متناسق مع بطاقات الصفحة الرئيسية،
 * مع حالة فارغة واضحة تشجع المستخدم على استكشاف الملفات الشخصية.
 */
@Composable
private fun FavoritesShowcaseSection(
    favoriteProfiles: List<MarriageProfile>,
    viewModel: KhatabaViewModel
) {
    if (favoriteProfiles.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF21113B))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(KhatabaColors.MagicPink.copy(alpha = 0.14f))
                    .border(1.dp, KhatabaColors.MagicPink.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("💖", fontSize = 26.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "قائمة المفضلة والمحفوظات فارغة",
                fontFamily = CairoFontFamily,
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "يمكنك حفظ الملفات الشخصية وطلبات الزواج التي تهمك بالضغط على أيقونة القلب (🤍) للرجوع إليها بسهولة في أي وقت.",
                fontFamily = TajawalFontFamily,
                color = Color(0xFFBBAED3),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KhatabaColors.MagicHeaderBrush)
                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .clickable { viewModel.selectBottomTab(BottomNavTab.OFFERS) }
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "استكشاف الملفات الشخصية",
                    fontFamily = CairoFontFamily,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "💖 الملفات الشخصية المحفوظة (${favoriteProfiles.size})",
                fontFamily = CairoFontFamily,
                color = KhatabaColors.SoftGold,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold
            )
            for (p in favoriteProfiles) {
                val safeAvatar = p.getSafeAvatarUrl()
                val showPhoto = p.isPublicRealPhoto && safeAvatar.isNotBlank()
                val flag = getCountryFlag(p.country)
                val borderCol = if (p.isMatchmakerSupervised) KhatabaColors.VipGoldBorder.copy(alpha = 0.65f)
                else if (p.effectiveFemale) KhatabaColors.FemaleBorder.copy(alpha = 0.55f)
                else KhatabaColors.MaleBorder.copy(alpha = 0.55f)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF21113B))
                        .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                        .clickable { viewModel.openProfileSpotlight(p) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // صورة مصغرة متناسقة مع بطاقات الرئيسية
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(KhatabaColors.CardTripleGradient)
                            .border(1.dp, borderCol, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showPhoto) {
                            ProfilePhotoView(
                                avatarUrl = safeAvatar,
                                contentDescription = p.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = if (p.photoPrivacy == "hidden") "🔒" else if (p.effectiveFemale) "👰‍♀️" else "🤵‍♂️",
                                fontSize = 24.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = p.name,
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (p.isVerified) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("✓", color = KhatabaColors.VerifiedBlue, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Text(
                            text = "${p.age} سنة • $flag ${p.country} - ${p.region}",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.5.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${p.maritalStatus} • ${if (p.isMatchmakerSupervised) "👑 طلب خطابة" else p.marriageType}",
                            fontFamily = TajawalFontFamily,
                            color = KhatabaColors.SoftGold,
                            fontSize = 10.5.sp
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KhatabaColors.MagicHeaderBrush)
                                    .clickable { viewModel.openProfileSpotlight(p) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("فتح الملف", fontFamily = CairoFontFamily, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { viewModel.toggleFavorite(p.id) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text("💖", fontSize = 11.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { viewModel.openInternalChatWithProfile(p) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("💬 مراسلة", fontFamily = CairoFontFamily, color = Color(0xFFCBD5E1), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * قسم إعدادات الخصوصية الفعلية المرتبطة مباشرة بقاعدة البيانات:
 * - التحكم في ظهور الصور الشخصية لطلبات العضو (عامة / محمية للجادين)
 * - التحكم في استقبال الرسائل لطلبات العضو (محادثة داخلية فقط / محادثة + واتساب)
 * - إدارة قائمة الحظر للمحادثات
 */
@Composable
private fun PrivacySettingsSection(
    myProfiles: List<MarriageProfile>,
    blockedConversationIds: Set<String>,
    allConversations: List<com.example.model.ChatConversation>,
    viewModel: KhatabaViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsGroupContainer(
            icon = "🖼️",
            title = "خصوصية الصور واستقبال الرسائل في طلباتي"
        ) {
            if (myProfiles.isEmpty()) {
                Text(
                    text = "لا توجد لديك طلبات منشورة حالياً. عند نشر طلب زواج يمكنك التحكم من هنا في ظهور صورتك الشخصية وطريقة استقبال الرسائل في أي وقت.",
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFBBAED3),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            } else {
                for (p in myProfiles) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A0D30))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "الطلب #${p.id} • ${p.name}",
                            fontFamily = CairoFontFamily,
                            color = KhatabaColors.SoftGold,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )

                        // 1. خيار ظهور الصورة الشخصية
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ظهور الصورة الشخصية",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (p.photoPrivacy == "hidden") "محمية ومخفية عن العامة 🔒" else "ظاهرة في البطاقة والملف 🌐",
                                    fontFamily = TajawalFontFamily,
                                    color = Color(0xFFBBAED3),
                                    fontSize = 11.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (p.photoPrivacy == "hidden") KhatabaColors.RoyalGold.copy(alpha = 0.22f)
                                        else KhatabaColors.MagicPurple
                                    )
                                    .border(
                                        1.dp,
                                        if (p.photoPrivacy == "hidden") KhatabaColors.SoftGold else Color.White.copy(alpha = 0.2f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { viewModel.toggleProfilePhotoPrivacy(p) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (p.photoPrivacy == "hidden") "تحويل لعامة 🌐" else "حماية الصورة 🔒",
                                    fontFamily = CairoFontFamily,
                                    color = if (p.photoPrivacy == "hidden") KhatabaColors.SoftGold else Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))

                        // 2. خيار طريقة استقبال الرسائل
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "قنوات استقبال الرسائل",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (p.chatOnly) "المحادثة الداخلية فقط (رقم الواتساب مخفي)" else "المحادثة الداخلية + واتساب",
                                    fontFamily = TajawalFontFamily,
                                    color = Color(0xFFBBAED3),
                                    fontSize = 11.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF28134A))
                                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                    .clickable { viewModel.toggleProfileChatOnly(p) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (p.chatOnly) "تفعيل واتساب 📱" else "محادثة فقط 💬",
                                    fontFamily = CairoFontFamily,
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // إدارة المحادثات المحظورة
        SettingsGroupContainer(
            icon = "🚫",
            title = "إدارة المحادثات المحظورة (${blockedConversationIds.size})"
        ) {
            if (blockedConversationIds.isEmpty()) {
                Text(
                    text = "لا توجد أي محادثات أو حسابات محظورة في قائمتك حالياً.",
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFBBAED3),
                    fontSize = 12.sp
                )
            } else {
                for (blockedId in blockedConversationIds) {
                    val conv = allConversations.firstOrNull { it.id == blockedId }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A0D30))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = conv?.listingTitle?.ifBlank { "محادثة #$blockedId" } ?: "محادثة محظورة",
                                fontFamily = CairoFontFamily,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "محظور من إرسال أو استقبال الرسائل",
                                fontFamily = TajawalFontFamily,
                                color = Color(0xFFFCA5A5),
                                fontSize = 10.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF10B981).copy(alpha = 0.2f))
                                .border(1.dp, Color(0xFF10B981), RoundedCornerShape(10.dp))
                                .clickable { viewModel.toggleBlockConversation(blockedId) }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "إلغاء الحظر",
                                fontFamily = CairoFontFamily,
                                color = Color(0xFF6EE7B7),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupContainer(
    icon: String,
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF21113B))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = icon, fontSize = 14.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                fontFamily = CairoFontFamily,
                color = KhatabaColors.SoftGold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SettingsActionRow(
    icon: String,
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.07f)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = icon, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    fontFamily = CairoFontFamily,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    fontFamily = TajawalFontFamily,
                    color = Color(0xFFBBAED3),
                    fontSize = 11.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF2B164E))
                .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = actionLabel,
                fontFamily = CairoFontFamily,
                color = KhatabaColors.SoftGold,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun InternalAccountTabChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) KhatabaColors.MagicPurple else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = CairoFontFamily,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
