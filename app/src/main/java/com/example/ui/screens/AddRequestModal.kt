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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.interactions.SubmitState
import com.example.model.ARAB_COUNTRIES_19
import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.model.getCountryDialCode
import com.example.ui.KhatabaViewModel
import com.example.ui.components.ProfilePhotoView
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily
import kotlinx.coroutines.launch

@Composable
fun AddRequestModal(
    viewModel: KhatabaViewModel,
    editingProfile: MarriageProfile?,
    activeMatchmaker: MatchmakerAccount?,
    onDismiss: () -> Unit,
    onSwitchToAddStory: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val publishState by viewModel.profilePublishState.collectAsState()
    val isPublishing = publishState is SubmitState.Loading

    val isAdmin by viewModel.isAdminLoggedIn.collectAsState()

    var gender by remember(editingProfile) {
        mutableStateOf(if (editingProfile != null) (if (editingProfile.effectiveFemale) "female" else "male") else "female")
    }
    var name by remember(editingProfile) { mutableStateOf(editingProfile?.name ?: "") }
    var ageStr by remember(editingProfile) { mutableStateOf((editingProfile?.age ?: 28).toString()) }
    var heightStr by remember(editingProfile) { mutableStateOf((editingProfile?.height ?: 164).toString()) }
    var weightStr by remember(editingProfile) { mutableStateOf((editingProfile?.weight ?: 62).toString()) }
    var marriageType by remember(editingProfile) { mutableStateOf(editingProfile?.marriageType ?: "زواج مسيار شرعي") }
    var maritalStatus by remember(editingProfile) {
        val raw = editingProfile?.maritalStatus.orEmpty()
        val isFem = editingProfile?.effectiveFemale ?: true
        val normalized = when {
            raw.contains("أرمل") -> if (isFem) "أرملة" else "أرمل"
            raw.contains("مطلق") -> if (isFem) "مطلقة" else "مطلق"
            raw.contains("متزوج") && raw.contains("مسيار") -> "متزوج (يبحث عن مسيار)"
            raw.contains("متزوج") -> "متزوج"
            raw.contains("عزب") || raw.contains("أعزب") -> if (isFem) "عزباء" else "أعزب"
            else -> if (isFem) "عزباء" else "أعزب"
        }
        mutableStateOf(normalized)
    }
    var selectedCountry by remember(editingProfile) { mutableStateOf(editingProfile?.country ?: "السعودية") }
    var selectedRegion by remember(editingProfile) { mutableStateOf(editingProfile?.region ?: "الرياض") }
    var bio by remember(editingProfile) { mutableStateOf(editingProfile?.bio ?: "") }
    var photoBase64 by remember(editingProfile) { mutableStateOf(editingProfile?.photoUrl ?: "") }
    var photoPrivacy by remember(editingProfile) { mutableStateOf(editingProfile?.photoPrivacy ?: "public") }

    val initialDialAndNum = remember(editingProfile) {
        val fallbackCode = editingProfile?.whatsappCode?.takeIf { it.isNotBlank() }
            ?: getCountryDialCode(editingProfile?.country ?: "السعودية")
        val rawNum = editingProfile?.whatsappNumber?.trim().orEmpty()
        val digitsOnly = rawNum.filter { it.isDigit() }
        val matchedCountry = ARAB_COUNTRIES_19.firstOrNull { c ->
            val cd = c.dialCode.filter { it.isDigit() }
            cd.isNotBlank() && digitsOnly.startsWith(cd) && digitsOnly.length > cd.length + 5
        }
        if (matchedCountry != null) {
            val cd = matchedCountry.dialCode.filter { it.isDigit() }
            matchedCountry.dialCode to digitsOnly.removePrefix(cd)
        } else {
            val cleanCodeDigits = fallbackCode.filter { it.isDigit() }
            val stripped = if (cleanCodeDigits.isNotBlank() && digitsOnly.startsWith(cleanCodeDigits) && digitsOnly.length > cleanCodeDigits.length + 5) {
                digitsOnly.removePrefix(cleanCodeDigits)
            } else {
                digitsOnly
            }
            fallbackCode to stripped
        }
    }
    var whatsappCode by remember(editingProfile) { mutableStateOf(initialDialAndNum.first) }
    var whatsappNumber by remember(editingProfile) { mutableStateOf(initialDialAndNum.second) }
    var chatOnly by remember(editingProfile) { mutableStateOf(editingProfile?.chatOnly ?: false) }
    var isCompressingPhoto by remember { mutableStateOf(false) }
    var photoErrorText by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingPhoto = true
            photoErrorText = null
            scope.launch {
                val uploadResult = viewModel.uploadPickedPhotoResult(uri)
                uploadResult.onSuccess { uploadedUrl ->
                    photoBase64 = uploadedUrl
                    photoErrorText = null
                }.onFailure { err ->
                    photoErrorText = err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: err.message?.takeIf { it.isNotBlank() }
                        ?: "تعذر رفع الصورة إلى Supabase Storage، يرجى المحاولة مرة أخرى."
                }
                isCompressingPhoto = false
            }
        }
    }

    val maritalOptions = if (gender == "female") {
        listOf("عزباء", "مطلقة", "أرملة")
    } else {
        listOf("أعزب", "مطلق", "أرمل", "متزوج", "متزوج (يبحث عن مسيار)")
    }

    val marriageTypes = listOf("زواج مسيار شرعي", "زواج معلن", "مسيار أو معلن", "زواج مسيار")
    val countryObj = ARAB_COUNTRIES_19.firstOrNull { it.name == selectedCountry } ?: ARAB_COUNTRIES_19.first()

    val submitAction: () -> Unit = {
        viewModel.publishOrUpdateProfile(
            existingId = editingProfile?.id,
            name = name,
            age = ageStr.toIntOrNull() ?: 28,
            height = heightStr.toIntOrNull() ?: 165,
            weight = weightStr.toIntOrNull() ?: 65,
            gender = gender,
            marriageType = marriageType,
            maritalStatus = maritalStatus,
            country = selectedCountry,
            region = selectedRegion,
            bio = bio.ifBlank { "طلب زواج شرعي جاد في $selectedCountry - $selectedRegion" },
            photoBase64 = photoBase64,
            photoPrivacy = photoPrivacy,
            whatsappCode = whatsappCode,
            whatsappNumber = whatsappNumber,
            chatOnly = chatOnly || whatsappNumber.isBlank(),
            asMatchmaker = activeMatchmaker
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF150A28))
                .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(26.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            // رأس النافذة
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (editingProfile != null) "تعديل الطلب #${editingProfile.id}" else "إضافة محتوى جديد",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isAdmin && editingProfile != null -> "🛡️ وضع الإدارة الشامل — تعديل وحفظ مباشر في Supabase"
                            activeMatchmaker != null -> "نشر موثق بإشراف: ${activeMatchmaker.displayName} 👑"
                            else -> "يُحفظ الطلب ويظهر للجميع فور النشر مباشرة"
                        },
                        fontFamily = TajawalFontFamily,
                        color = KhatabaColors.SoftGold,
                        fontSize = 11.5.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (editingProfile == null && onSwitchToAddStory != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF21113B))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(KhatabaColors.MagicPurple)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "💍 طلب زواج / ملف",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Transparent)
                            .clickable { onSwitchToAddStory() }
                            .padding(vertical = 8.dp)
                            .testTag("switch_to_add_story_option"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "✨ نشر قصة أو حالة",
                            fontFamily = CairoFontFamily,
                            color = KhatabaColors.SoftGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // المجموعة الأولى: البيانات الشخصية الأساسية
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1B0E33))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "👤 1. البيانات الشخصية الأساسية *",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val isFem = gender == "female"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isFem) KhatabaColors.MagicPink else Color(0xFF241342))
                            .border(1.dp, if (isFem) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .clickable {
                                gender = "female"
                                if (maritalStatus !in listOf("عزباء", "مطلقة", "أرملة")) {
                                    maritalStatus = "عزباء"
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("👰‍♀️ أنثى (عروسة)", fontFamily = CairoFontFamily, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("تبحث عن زوج", fontFamily = TajawalFontFamily, color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (!isFem) KhatabaColors.MaleBorder else Color(0xFF241342))
                            .border(1.dp, if (!isFem) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                            .clickable {
                                gender = "male"
                                if (maritalStatus !in listOf("أعزب", "مطلق", "أرمل", "متزوج", "متزوج (يبحث عن مسيار)")) {
                                    maritalStatus = "أعزب"
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🤵‍♂️ ذكر (عريس)", fontFamily = CairoFontFamily, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("يبحث عن زوجة", fontFamily = TajawalFontFamily, color = Color.White.copy(alpha = 0.85f), fontSize = 10.5.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                FormTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "الاسم أو اللقب (مثال: ريم، أبو فيصل...)"
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FormTextField(
                        value = ageStr,
                        onValueChange = { ageStr = it.filter { c -> c.isDigit() }.take(2) },
                        label = "العمر (18-90)",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f)
                    )
                    FormTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it.filter { c -> c.isDigit() }.take(3) },
                        label = "الطول سم",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f)
                    )
                    FormTextField(
                        value = weightStr,
                        onValueChange = { weightStr = it.filter { c -> c.isDigit() }.take(3) },
                        label = "الوزن كجم",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // المجموعة الثانية: تفاصيل الزواج والموقع
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1B0E33))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "💍 2. تفاصيل الزواج والموقع *",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("نوع الزواج المطلوب:", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (type in marriageTypes) {
                        SelectablePill(
                            text = type,
                            selected = marriageType == type,
                            onClick = { marriageType = type }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("الحالة الاجتماعية:", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (status in maritalOptions) {
                        SelectablePill(
                            text = status,
                            selected = maritalStatus == status,
                            onClick = { maritalStatus = status }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("الدولة:", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (c in ARAB_COUNTRIES_19) {
                        SelectablePill(
                            text = c.labelWithFlag,
                            selected = selectedCountry == c.name,
                            onClick = {
                                selectedCountry = c.name
                                selectedRegion = c.cities.firstOrNull() ?: "الرياض"
                                whatsappCode = c.dialCode
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("المنطقة / المدينة في $selectedCountry:", fontFamily = CairoFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (city in countryObj.cities) {
                        SelectablePill(
                            text = "📍 $city",
                            selected = selectedRegion == city,
                            onClick = { selectedRegion = city }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // المجموعة الثالثة: الصورة الشخصية والخصوصية
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1B0E33))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "📸 3. الصورة الشخصية والخصوصية (اختيارية)",
                            fontFamily = CairoFontFamily,
                            color = KhatabaColors.SoftGold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "يمكنك عرضها للجميع أو حمايتها بحيث لا تظهر إلا للجادين",
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(KhatabaColors.MagicPurple)
                            .clickable(enabled = !isCompressingPhoto) {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (isCompressingPhoto) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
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

                if (photoErrorText != null) {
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
                            text = photoErrorText!!,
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
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }
                }

                if (photoBase64.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfilePhotoView(
                            avatarUrl = photoBase64,
                            contentDescription = "معاينة الصورة",
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.4.dp, KhatabaColors.SoftGold, RoundedCornerShape(16.dp))
                                .clickable(enabled = !isCompressingPhoto) {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ظهور الصورة:", fontFamily = CairoFontFamily, color = KhatabaColors.SoftGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SelectablePill(
                                    text = "🌐 عامة",
                                    selected = photoPrivacy == "public",
                                    onClick = { photoPrivacy = "public" }
                                )
                                SelectablePill(
                                    text = "🔒 محمية",
                                    selected = photoPrivacy == "hidden",
                                    onClick = { photoPrivacy = "hidden" }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "📷 استبدال الصورة",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable(enabled = !isCompressingPhoto) {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                                Text(
                                    text = "🗑️ حذف",
                                    fontFamily = CairoFontFamily,
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { photoBase64 = "" }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // المجموعة الرابعة: التواصل والنبذة المطلوبة
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1B0E33))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "💬 4. خيارات التواصل والنبذة المطلوبة *",
                    fontFamily = CairoFontFamily,
                    color = KhatabaColors.SoftGold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = chatOnly,
                        onCheckedChange = { chatOnly = it },
                        colors = CheckboxDefaults.colors(checkedColor = KhatabaColors.MagicPurple)
                    )
                    Text(
                        text = "أفضّل المراسلة الداخلية فقط داخل التطبيق (بدون إظهار رقم واتساب)",
                        fontFamily = TajawalFontFamily,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { chatOnly = !chatOnly }
                    )
                }

                if (!chatOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormTextField(
                            value = whatsappCode,
                            onValueChange = { whatsappCode = it },
                            label = "مفتاح الدولة",
                            modifier = Modifier.width(105.dp)
                        )
                        FormTextField(
                            value = whatsappNumber,
                            onValueChange = { whatsappNumber = it.filter { c -> c.isDigit() } },
                            label = "رقم الواتساب (بدون الصفر الأول)",
                            keyboardType = KeyboardType.Phone,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                FormTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 1000) bio = it },
                    label = "النبذة والمواصفات المطلوبة (${bio.length}/1000 حرف) *",
                    placeholder = "اكتب نبذة واضحة عنك وعن مواصفات شريك الحياة المطلوب...",
                    singleLine = false,
                    minHeightDp = 110
                )
            }

            if (publishState is SubmitState.Error) {
                val errState = publishState as SubmitState.Error
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.16f))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errState.message,
                        fontFamily = TajawalFontFamily,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFEF4444))
                            .clickable { submitAction() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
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

            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(KhatabaColors.MagicHeaderBrush)
                    .border(1.dp, KhatabaColors.SoftGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .clickable(enabled = !isPublishing && !isCompressingPhoto) {
                        submitAction()
                    }
                    .testTag("submit_marriage_request_button"),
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
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "جاري حفظ ونشر الطلب...",
                            fontFamily = CairoFontFamily,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        text = if (editingProfile != null) "💾 حفظ التعديلات" else "✨ نشر الطلب الآن",
                        fontFamily = CairoFontFamily,
                        color = Color.White,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) KhatabaColors.MagicPurple else Color(0xFF23123F))
            .border(
                1.dp,
                if (selected) KhatabaColors.SoftGold.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            fontFamily = TajawalFontFamily,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minHeightDp: Int = 56,
    placeholder: String = "",
    isPassword: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TextStyle(
            fontFamily = TajawalFontFamily,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        ),
        label = { Text(label, fontFamily = CairoFontFamily, fontSize = 11.5.sp) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, fontFamily = TajawalFontFamily, fontSize = 11.5.sp, color = Color(0xFF94A3B8)) }
        } else null,
        singleLine = singleLine,
        visualTransformation = if (isPassword) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (isPassword) KeyboardType.Password else keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = KhatabaColors.MagicPink,
            unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
            focusedLabelColor = KhatabaColors.SoftGold,
            unfocusedLabelColor = Color(0xFFCBD5E1),
            cursorColor = KhatabaColors.MagicPink
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = if (singleLine) {
            modifier.height(58.dp)
        } else {
            modifier.heightIn(min = minHeightDp.dp, max = 220.dp)
        }
    )
}
