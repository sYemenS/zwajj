package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.KhatabaColors
import com.example.ui.theme.TajawalFontFamily

/**
 * نافذة «دخول سريع» للمستخدم الجديد عند فتح الدردشة المباشرة أو محاولة الإرسال بدون حساب.
 */
@Composable
fun QuickLoginDialog(
    isDarkMode: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmitNickname: (String) -> Unit
) {
    var nickname by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val cardBg = if (isDarkMode) KhatabaColors.DarkSurfaceCard else Color.White
    val cardBorder = if (isDarkMode) {
        KhatabaColors.MagicPurple.copy(alpha = 0.45f)
    } else {
        KhatabaColors.MagicPurple.copy(alpha = 0.18f)
    }
    val lavenderCircleBg = if (isDarkMode) {
        KhatabaColors.MagicPurple.copy(alpha = 0.22f)
    } else {
        Color(0xFFF3E8FF)
    }
    val closeBtnBg = if (isDarkMode) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color(0xFFF3F4F6)
    }
    val titleColor = if (isDarkMode) KhatabaColors.DarkTextPrimary else Color(0xFF1E1035)
    val subtitleColor = if (isDarkMode) KhatabaColors.DarkTextSecondary else Color(0xFF6B7280)
    val fieldBg = if (isDarkMode) KhatabaColors.DarkElevatedSurface else Color(0xFFFAF5FF)

    fun triggerSubmit() {
        val clean = nickname.trim()
        if (clean.length < 2) {
            validationError = "يرجى كتابة اسم مستعار من حرفين على الأقل"
            return
        }
        validationError = null
        onSubmitNickname(clean)
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .border(1.2.dp, cardBorder, RoundedCornerShape(28.dp))
                    .testTag("quick_login_dialog"),
                shape = RoundedCornerShape(28.dp),
                color = cardBg,
                tonalElevation = 8.dp,
                shadowElevation = 18.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // الصف العلوي: أيقونة البرق البنفسجية داخل دائرة لافندر فاتحة على اليمين + زر إغلاق × على اليسار
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(lavenderCircleBg)
                                .border(
                                    1.dp,
                                    KhatabaColors.MagicPurple.copy(alpha = 0.25f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "دخول سريع",
                                tint = KhatabaColors.MagicPurple,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        IconButton(
                            onClick = { if (!isSubmitting) onDismiss() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("quick_login_close_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(closeBtnBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "إغلاق",
                                    tint = subtitleColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // العنوان بالخط العريض
                    Text(
                        text = "دخول سريع",
                        fontFamily = CairoFontFamily,
                        color = titleColor,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // النص الفرعي
                    Text(
                        text = "اختر اسماً مستعاراً وابدأ الدردشة فوراً",
                        fontFamily = TajawalFontFamily,
                        color = subtitleColor,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // حقل إدخال مستدير الحواف بإطار بنفسجي مع أيقونة شخص
                    OutlinedTextField(
                        value = nickname,
                        onValueChange = {
                            if (it.length <= 32) {
                                nickname = it
                                if (validationError != null && it.trim().length >= 2) {
                                    validationError = null
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_login_nickname_input"),
                        enabled = !isSubmitting,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        textStyle = TextStyle(
                            fontFamily = CairoFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor
                        ),
                        placeholder = {
                            Text(
                                text = "أكتب اسمك هنا",
                                fontFamily = TajawalFontFamily,
                                color = subtitleColor.copy(alpha = 0.72f),
                                fontSize = 14.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "الاسم المستعار",
                                tint = KhatabaColors.MagicPurple,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        isError = validationError != null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { triggerSubmit() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = KhatabaColors.MagicPurple,
                            unfocusedBorderColor = KhatabaColors.MagicPurple.copy(alpha = 0.60f),
                            errorBorderColor = Color(0xFFEF4444),
                            focusedContainerColor = fieldBg,
                            unfocusedContainerColor = fieldBg,
                            cursorColor = KhatabaColors.MagicPurple
                        )
                    )

                    if (validationError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = validationError.orEmpty(),
                            fontFamily = TajawalFontFamily,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // زر بنفسجي عريض بحواف دائرية مع أيقونة دخول
                    Button(
                        onClick = { triggerSubmit() },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KhatabaColors.MagicPurple,
                            contentColor = Color.White,
                            disabledContainerColor = KhatabaColors.MagicPurple.copy(alpha = 0.55f),
                            disabledContentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("quick_login_submit_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "جاري الدخول...",
                                fontFamily = CairoFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                contentDescription = "دخول",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "اضغط هنا للدخول",
                                fontFamily = CairoFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}
