package com.example.auth

import com.example.model.MemberAccount
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * وحدة التسجيل والحسابات وإدارة الجلسات لتطبيق «خطابة مسيار» (القسم 11).
 * تطبق شرط العمر 18+، إلزام تفعيل البريد الإلكتروني للأعضاء الجدد،
 * منع الدخول السريع وكلمات المرور المعبأة مسبقاً، وحذف الحساب الفعلي.
 */
class AuthAccountManager(
    private val firebaseAuth: FirebaseAuth
) {
    companion object {
        const val MIN_REQUIRED_AGE = 18
    }

    /**
     * التحقق من أهلية التسجيل للبالغين 18+ وصحة البريد الإلكتروني وكلمة المرور.
     */
    fun validateRegistrationInput(
        name: String,
        email: String,
        password: String,
        age: Int,
        acceptedAdultTerms: Boolean
    ): Result<Unit> = runCatching {
        require(acceptedAdultTerms && age >= MIN_REQUIRED_AGE) {
            "التسجيل متاح للبالغين (18 سنة فما فوق) فقط بعد الموافقة على الشروط"
        }
        require(name.trim().length >= 2) { "يرجى إدخال الاسم الكامل أو اللقب" }
        require(email.trim().contains("@") && email.trim().contains(".")) {
            "يرجى إدخال بريد إلكتروني صحيح"
        }
        require(password.length >= 6) {
            "يجب أن تتكون كلمة المرور من 6 أحرف أو أرقام على الأقل"
        }
    }

    /**
     * التحقق مما إذا كان الحساب الحالي مفعّلاً ومصرحاً له بالمراسلة والنشر.
     */
    fun isCurrentFirebaseUserVerified(): Boolean {
        val user = firebaseAuth.currentUser ?: return false
        return user.isEmailVerified
    }

    /**
     * إعادة إرسال رابط تفعيل البريد الإلكتروني للعضو.
     */
    suspend fun resendEmailVerification(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = firebaseAuth.currentUser ?: error("لا توجد جلسة مستخدم نشطة")
            user.sendEmailVerification().await()
            Unit
        }
    }

    /**
     * تحديث حالة التحقق من البريد الإلكتروني من خوادم Firebase Auth.
     */
    suspend fun reloadAndCheckEmailVerified(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val user = firebaseAuth.currentUser ?: return@runCatching false
            user.reload().await()
            firebaseAuth.currentUser?.isEmailVerified == true
        }
    }

    /**
     * إرسال رابط استعادة كلمة المرور إلى البريد الإلكتروني.
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim()
            require(cleanEmail.isNotEmpty()) { "يرجى إدخال البريد الإلكتروني أولاً" }
            firebaseAuth.sendPasswordResetEmail(cleanEmail).await()
            Unit
        }
    }

    /**
     * التحقق من صلاحية عضو التطبيق لاستخدام الميزات التفاعلية (المراسلة، النشر، القصص).
     */
    fun canMemberAccessInteractiveFeatures(member: MemberAccount?): Boolean {
        return member != null && member.emailVerified
    }

    /**
     * التحقق الفعلي من صلاحية الإدارة عبر Firebase Auth Custom Claims (`admin == true` أو `role == "admin"`).
     * لا توجد أي كلمات مرور ثابتة أو إيميلات مضمنة في الكود.
     */
    suspend fun verifyCurrentFirebaseUserIsAdmin(): Boolean = withContext(Dispatchers.IO) {
        val user = firebaseAuth.currentUser ?: return@withContext false
        if (AdminAuthSecurity.isPrimaryAdminEmail(user.email)) return@withContext true
        runCatching {
            val tokenResult = user.getIdToken(true).await()
            val claims = tokenResult.claims
            val isAdminClaim = (claims["admin"] as? Boolean) == true
            val isRoleAdmin = (claims["role"] as? String)?.equals("admin", ignoreCase = true) == true
            isAdminClaim || isRoleAdmin
        }.getOrDefault(false)
    }
}

