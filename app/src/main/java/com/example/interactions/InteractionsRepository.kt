package com.example.interactions

import com.example.model.currentIsoTimestamp
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * وحدة الأزرار والتفاعلات الموثوقة لتطبيق «خطابة مسيار».
 * تضمن منع تكرار الإرسال، معالجة انقطاع الإنترنت دون فقدان المدخلات، وربط المفضلة والمتابعة مباشرة مع Supabase.
 */
sealed interface SubmitState {
    data object Idle : SubmitState
    data object Loading : SubmitState
    data class Success(val message: String = "تم التنفيذ بنجاح") : SubmitState
    data class Error(val message: String, val isOffline: Boolean = false) : SubmitState
}

/**
 * حارس موحد لأزرار الإرسال (الرسائل، الصور، الطلبات، الإعلانات) يمنع التنفيذ المكرر عند الضغط السريع.
 */
class SafeSubmitGuard {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<SubmitState>(SubmitState.Idle)
    val state: StateFlow<SubmitState> = _state.asStateFlow()

    suspend fun <T> execute(
        successMessage: String = "تم الإرسال بنجاح",
        block: suspend () -> T
    ): Result<T> {
        if (!mutex.tryLock()) {
            return Result.failure(IllegalStateException("العملية قيد التنفيذ بالفعل"))
        }
        return try {
            _state.value = SubmitState.Loading
            val output = block()
            _state.value = SubmitState.Success(successMessage)
            Result.success(output)
        } catch (e: IOException) {
            _state.value = SubmitState.Error(
                message = "انقطع الاتصال بالإنترنت. تم حفظ نصك؛ أعد المحاولة عند عودة الشبكة.",
                isOffline = true
            )
            Result.failure(e)
        } catch (e: Exception) {
            _state.value = SubmitState.Error(
                message = e.localizedMessage ?: "تعذر إتمام العملية. يرجى المحاولة مجدداً.",
                isOffline = false
            )
            Result.failure(e)
        } finally {
            mutex.unlock()
        }
    }

    fun reset() {
        if (!mutex.isLocked) {
            _state.value = SubmitState.Idle
        }
    }
}

/**
 * مستودع المفضلة والمتابعة المباشر على Supabase PostgreSQL (جدولي favorites و followed_matchmakers).
 */
class InteractionsRepository {
    companion object {
        private const val TABLE_FAVORITES = "favorites"
        private const val TABLE_FOLLOWS = "followed_matchmakers"
    }

    suspend fun toggleFavorite(
        userId: String,
        targetId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(userId, "UTF-8")
            val encTarget = URLEncoder.encode(targetId, "UTF-8")
            val existingBody = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_FAVORITES,
                query = "user_id=eq.$encUser&profile_id=eq.$encTarget&select=profile_id&limit=1"
            ).getOrThrow().trim()
            val exists = existingBody.isNotEmpty() && JSONArray(existingBody).length() > 0
            if (exists) {
                SupabaseClient.executeRest(
                    method = "DELETE",
                    table = TABLE_FAVORITES,
                    query = "user_id=eq.$encUser&profile_id=eq.$encTarget"
                ).getOrThrow()
                false
            } else {
                val payload = JSONObject()
                    .put("user_id", userId)
                    .put("profile_id", targetId)
                    .put("created_at", currentIsoTimestamp())
                    .toString()
                SupabaseClient.executeRest(
                    method = "POST",
                    table = TABLE_FAVORITES,
                    query = "on_conflict=user_id,profile_id",
                    jsonBody = payload,
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                ).getOrThrow()
                true
            }
        }
    }

    suspend fun toggleFollow(
        followerId: String,
        targetId: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(followerId, "UTF-8")
            val encTarget = URLEncoder.encode(targetId, "UTF-8")
            val existingBody = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_FOLLOWS,
                query = "user_id=eq.$encUser&matchmaker_id=eq.$encTarget&select=matchmaker_id&limit=1"
            ).getOrThrow().trim()
            val exists = existingBody.isNotEmpty() && JSONArray(existingBody).length() > 0
            if (exists) {
                SupabaseClient.executeRest(
                    method = "DELETE",
                    table = TABLE_FOLLOWS,
                    query = "user_id=eq.$encUser&matchmaker_id=eq.$encTarget"
                ).getOrThrow()
                false
            } else {
                val payload = JSONObject()
                    .put("user_id", followerId)
                    .put("matchmaker_id", targetId)
                    .put("created_at", currentIsoTimestamp())
                    .toString()
                SupabaseClient.executeRest(
                    method = "POST",
                    table = TABLE_FOLLOWS,
                    query = "on_conflict=user_id,matchmaker_id",
                    jsonBody = payload,
                    headers = mapOf("Prefer" to "resolution=merge-duplicates,return=representation")
                ).getOrThrow()
                true
            }
        }
    }

    suspend fun fetchUserFavorites(userId: String): Result<Set<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(userId, "UTF-8")
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_FAVORITES,
                query = "user_id=eq.$encUser&select=profile_id"
            ).getOrThrow().trim()
            if (body.isEmpty()) return@runCatching emptySet()
            val arr = JSONArray(body)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val pid = arr.optJSONObject(i)?.optString("profile_id")?.trim().orEmpty()
                if (pid.isNotBlank()) set.add(pid)
            }
            set
        }
    }

    suspend fun fetchUserFollowing(followerId: String): Result<Set<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val encUser = URLEncoder.encode(followerId, "UTF-8")
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_FOLLOWS,
                query = "user_id=eq.$encUser&select=matchmaker_id"
            ).getOrThrow().trim()
            if (body.isEmpty()) return@runCatching emptySet()
            val arr = JSONArray(body)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val mid = arr.optJSONObject(i)?.optString("matchmaker_id")?.trim().orEmpty()
                if (mid.isNotBlank()) set.add(mid)
            }
            set
        }
    }
}
