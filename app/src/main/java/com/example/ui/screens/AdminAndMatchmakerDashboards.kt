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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ARAB_COUNTRIES_19
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.ui.KhatabaViewModel
import com.example.ui.components.ExternalActions
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.launch

@Composable
fun MatchmakerLoginSection(viewModel: KhatabaViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val adminWhatsappAutoText = "السلام عليكم، أرغب في الانضمام كخطابة معتمدة في منصة خطابة مسيار والاتفاق مع الإدارة لإصدار اسم مستخدم وكلمة مرور خاصة بي."

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1B0E33))
            .border(1.dp, KhatabaColors.RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Text(
            text = "👑 بوابة الخطابات والوسيطات المعتمدات",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "الدخول مخصص للخطابات المعتمدات فقط عبر بيانات الاعتماد الصادرة من الإدارة",
            color = Color(0xFFBBAED3),
            fontFamily = TajawalFontFamily,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        FormTextField(
            value = username,
            onValueChange = { username = it },
            label = "اسم المستخدم للخطابة *",
            placeholder = "أدخلي اسم المستخدم المستلم من الإدارة"
        )
        Spacer(modifier = Modifier.height(8.dp))
        FormTextField(
            value = password,
            onValueChange = { password = it },
            label = "كلمة المرور السرية *",
            placeholder = "أدخلي كلمة المرور السرية",
            isPassword = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KhatabaColors.RoyalGold)
                .clickable {
                    scope.launch {
                        val res = viewModel.repository.loginMatchmaker(username, password)
                        res.onSuccess {
                            viewModel.showToast("مرحباً بكِ ${it.displayName} في لوحة الخطابات المعتمدة 👑")
                        }.onFailure { err ->
                            viewModel.showToast(err.message ?: "تعذر تسجيل دخول الخطابة")
                        }
                    }
                }
                .testTag("matchmaker_login_submit_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "دخول لوحة الخطابة المعتمدة",
                color = Color(0xFF1A0E2E),
                fontFamily = CairoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // صندوق طلب اعتماد حساب خطابة جديدة عبر واتساب الإدارة فقط (بدون تسجيل ذاتي)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF064E3B).copy(alpha = 0.28f))
                .border(1.dp, KhatabaColors.WhatsappBright.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "✨ يتم إنشاء حسابات الخطابات واعتمادها من قبل الإدارة فقط",
                color = Color(0xFFA7F3D0),
                fontFamily = CairoFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "للحصول على اسم مستخدم وكلمة مرور خاصة بكِ كخطابة معتمدة، تواصلي مباشرة مع واتساب الإدارة:",
                color = Color(0xFFE2E8F0),
                fontFamily = TajawalFontFamily,
                fontSize = 11.5.sp
            )
            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KhatabaColors.WhatsappGreen)
                    .clickable {
                        ExternalActions.openWhatsAppUrl(
                            context,
                            "966556164209",
                            adminWhatsappAutoText
                        )
                    }
                    .testTag("request_matchmaker_account_whatsapp_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "📲 طلب اعتماد حساب خطابة جديدة عبر واتساب الإدارة",
                    color = Color.White,
                    fontFamily = CairoFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF065F46).copy(alpha = 0.7f))
                        .border(1.dp, KhatabaColors.WhatsappBright.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable {
                            ExternalActions.openWhatsAppUrl(
                                context,
                                "966556164209",
                                adminWhatsappAutoText
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "واتساب الإدارة 1",
                        color = Color.White,
                        fontFamily = TajawalFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF065F46).copy(alpha = 0.7f))
                        .border(1.dp, KhatabaColors.WhatsappBright.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable {
                            ExternalActions.openWhatsAppUrl(
                                context,
                                "966564326482",
                                adminWhatsappAutoText
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "واتساب الإدارة 2",
                        color = Color.White,
                        fontFamily = TajawalFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MatchmakerDashboardSection(
    matchmaker: MatchmakerAccount,
    allProfiles: List<MarriageProfile>,
    viewModel: KhatabaViewModel
) {
    val scope = rememberCoroutineScope()
    var mmPhone by remember(matchmaker) { mutableStateOf(matchmaker.phone) }
    var quickGender by remember { mutableStateOf("female") }
    var quickName by remember { mutableStateOf("") }
    var quickAge by remember { mutableStateOf("28") }
    var quickCountry by remember { mutableStateOf("السعودية") }
    var quickRegion by remember { mutableStateOf("الرياض") }
    var quickBio by remember { mutableStateOf("") }
    var quickPhotoBase64 by remember { mutableStateOf("") }
    var quickPhotoPrivacy by remember { mutableStateOf("public") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = viewModel.compressPickedPhoto(uri)
                if (!compressed.isNullOrBlank()) {
                    quickPhotoBase64 = compressed
                }
            }
        }
    }

    val countryObj = ARAB_COUNTRIES_19.firstOrNull { it.name == quickCountry } ?: ARAB_COUNTRIES_19.first()
    var supervisedSearchQuery by remember { mutableStateOf("") }
    val mySupervisedProfiles = remember(allProfiles, matchmaker) {
        allProfiles.filter {
            it.matchmakerUsername.equals(matchmaker.cleanId, ignoreCase = true)
        }
    }
    val filteredSupervisedProfiles = remember(mySupervisedProfiles, supervisedSearchQuery) {
        val q = supervisedSearchQuery.trim()
        if (q.isBlank()) mySupervisedProfiles
        else mySupervisedProfiles.filter {
            it.id.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true) ||
                it.country.contains(q, ignoreCase = true) ||
                it.region.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1B0E33))
            .border(1.dp, KhatabaColors.RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "👑 ${matchmaker.displayName} (@${matchmaker.cleanId})",
                    color = KhatabaColors.SoftGold,
                    fontFamily = CairoFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "لوحة النشر الموثق الفوري وإدارة طلباتك",
                    color = Color(0xFFBBAED3),
                    fontFamily = TajawalFontFamily,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable { viewModel.repository.logoutAll() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("خروج", color = Color(0xFFFCA5A5), fontFamily = CairoFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // تعديل رقم واتساب الخطابة المباشر
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormTextField(
                value = mmPhone,
                onValueChange = { mmPhone = it.filter { c -> c.isDigit() } },
                label = "رقم واتساب الخطابة المباشر",
                keyboardType = KeyboardType.Phone,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(KhatabaColors.RoyalGold)
                    .clickable {
                        if (mmPhone.trim().length < 7) {
                            viewModel.showToast("يرجى إدخال رقم واتساب صحيح قبل الحفظ")
                        } else {
                            scope.launch {
                                viewModel.repository.saveOrUpdateMatchmaker(matchmaker.copy(phone = mmPhone.trim()))
                                viewModel.showToast("تم تحديث رقم واتساب الخطابة بنجاح ✓")
                            }
                        }
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("حفظ الرقم", color = Color(0xFF1A0E2E), fontFamily = CairoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "⚡ النشر الفوري الموثق للخطابة",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (quickGender == "female") KhatabaColors.RoseSoft else Color(0xFF241342))
                    .border(
                        1.dp,
                        if (quickGender == "female") KhatabaColors.SoftGold.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { quickGender = "female" }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("👰‍♀️ أنثى (طلب عروسة)", color = Color.White, fontFamily = CairoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (quickGender == "male") KhatabaColors.MaleBorder else Color(0xFF241342))
                    .border(
                        1.dp,
                        if (quickGender == "male") KhatabaColors.SoftGold.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { quickGender = "male" }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("🤵‍♂️ ذكر (طلب عريس)", color = Color.White, fontFamily = CairoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FormTextField(
                value = quickName,
                onValueChange = { quickName = it },
                label = "الاسم أو عنوان الطلب",
                modifier = Modifier.weight(1.6f)
            )
            FormTextField(
                value = quickAge,
                onValueChange = { quickAge = it.filter { c -> c.isDigit() }.take(2) },
                label = "العمر",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(0.8f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (c in ARAB_COUNTRIES_19) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (quickCountry == c.name) KhatabaColors.MagicPurple else Color(0xFF241342))
                        .border(
                            0.8.dp,
                            if (quickCountry == c.name) KhatabaColors.SoftGold.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(50)
                        )
                        .clickable {
                            quickCountry = c.name
                            quickRegion = c.cities.firstOrNull() ?: "الرياض"
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(c.labelWithFlag, color = Color.White, fontFamily = TajawalFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (city in countryObj.cities) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (quickRegion == city) KhatabaColors.RoseSoft else Color(0xFF241342))
                        .border(
                            0.8.dp,
                            if (quickRegion == city) KhatabaColors.SoftGold.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(50)
                        )
                        .clickable { quickRegion = city }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("📍 $city", color = Color.White, fontFamily = TajawalFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF241342))
                    .border(1.dp, KhatabaColors.RoseSoft.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (quickPhotoBase64.isBlank()) "📸 إرفاق صورة (اختياري)" else "✅ تم إرفاق الصورة",
                    color = Color.White,
                    fontFamily = CairoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (quickPhotoBase64.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (quickPhotoPrivacy == "public") KhatabaColors.MagicPurple else Color(0xFF241342))
                            .clickable { quickPhotoPrivacy = "public" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("عامة", color = Color.White, fontFamily = TajawalFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (quickPhotoPrivacy == "hidden") KhatabaColors.RoyalGold else Color(0xFF241342))
                            .clickable { quickPhotoPrivacy = "hidden" }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "محمية 🔒",
                            color = if (quickPhotoPrivacy == "hidden") Color(0xFF1A0E2E) else Color.White,
                            fontFamily = TajawalFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FormTextField(
            value = quickBio,
            onValueChange = { if (it.length <= 1000) quickBio = it },
            label = "المواصفات الكاملة للطلب (حتى 1000 حرف) *",
            singleLine = false,
            minHeightDp = 96
        )

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KhatabaColors.MagicHeaderBrush)
                .clickable {
                    viewModel.publishOrUpdateProfile(
                        existingId = null,
                        name = quickName.ifBlank { "${if (quickGender == "female") "عروسة" else "عريس"} — بإشراف ${matchmaker.displayName}" },
                        age = quickAge.toIntOrNull() ?: 28,
                        height = 164,
                        weight = 62,
                        gender = quickGender,
                        marriageType = "زواج مسيار شرعي",
                        maritalStatus = if (quickGender == "female") "مطلق / مطلقة" else "أعزب / عزباء",
                        country = quickCountry,
                        region = quickRegion,
                        bio = quickBio.ifBlank { "طلب موثق بإشراف ${matchmaker.displayName} في $quickCountry - $quickRegion" },
                        photoBase64 = quickPhotoBase64,
                        photoPrivacy = quickPhotoPrivacy,
                        whatsappCode = com.example.model.getCountryDialCode(quickCountry),
                        whatsappNumber = mmPhone,
                        chatOnly = false,
                        asMatchmaker = matchmaker.copy(phone = mmPhone)
                    )
                    quickName = ""
                    quickBio = ""
                    quickPhotoBase64 = ""
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "👑 نشر الطلب الموثق فوراً",
                color = Color.White,
                fontFamily = CairoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "📋 الطلبات المنشورة بإشرافي (${mySupervisedProfiles.size})",
            color = KhatabaColors.SoftGold,
            fontFamily = CairoFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (mySupervisedProfiles.size > 5) {
            FormTextField(
                value = supervisedSearchQuery,
                onValueChange = { supervisedSearchQuery = it },
                label = "🔍 بحث برقم الطلب أو الاسم أو المدينة..."
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        for (p in filteredSupervisedProfiles) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF241342))
                    .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${p.id} • ${p.name}",
                        color = Color.White,
                        fontFamily = CairoFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${p.country} - ${p.region}",
                        color = Color(0xFFBBAED3),
                        fontFamily = TajawalFontFamily,
                        fontSize = 11.5.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "✏️ تعديل",
                        color = Color(0xFF38BDF8),
                        fontFamily = CairoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { viewModel.openAddRequestModal(p) }
                    )
                    Text(
                        text = "🗑️ حذف",
                        color = Color(0xFFFCA5A5),
                        fontFamily = CairoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { viewModel.deleteProfile(p.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun AdminLoginSection(viewModel: KhatabaViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1B0E33))
            .border(1.dp, KhatabaColors.MagicPurple.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Text(
            text = "🛡️ لوحة دخول الإدارة العامة",
            color = Color.White,
            fontFamily = CairoFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "إدارة شاملة للطلبات، التوثيق الجماعي، الصور، حسابات الخطابات، والنسخ الاحتياطي",
            color = Color(0xFFBBAED3),
            fontFamily = TajawalFontFamily,
            fontSize = 12.sp
        )

        Spacer(modifier = Modifier.height(14.dp))

        FormTextField(
            value = email,
            onValueChange = { email = it },
            label = "بريد الإدارة الرسمي *",
            keyboardType = KeyboardType.Email
        )
        Spacer(modifier = Modifier.height(8.dp))
        FormTextField(
            value = password,
            onValueChange = { password = it },
            label = "كلمة مرور الإدارة *",
            isPassword = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(KhatabaColors.MagicHeaderBrush)
                .clickable {
                    viewModel.loginAdmin(email, password)
                }
                .testTag("admin_login_submit_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "دخول لوحة الإدارة",
                color = Color.White,
                fontFamily = CairoFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun AdminDashboardSection(
    allProfiles: List<MarriageProfile>,
    allMatchmakers: List<MatchmakerAccount>,
    viewModel: KhatabaViewModel,
    onOpenAddStory: () -> Unit = {}
) {
    AdminControlCenter(
        allProfiles = allProfiles,
        allMatchmakers = allMatchmakers,
        viewModel = viewModel,
        onOpenAddStory = onOpenAddStory
    )
}

