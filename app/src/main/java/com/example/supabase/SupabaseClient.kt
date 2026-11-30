package com.example.supabase

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object SupabaseClient {
    private const val TAG = "SupabaseClient"

    var supabaseUrl: String = "https://cfqyhzifplonoazgyrjf.supabase.co"
    var supabaseAnonKey: String = "sb_publishable_1pCYaNe-pEqxxQkQtFHUQA_r0Ns39s5"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val missingColumnRegex = Regex("Could not find the '([^']+)' column", RegexOption.IGNORE_CASE)

    /**
     * تنفيذ طلبات Supabase REST (PostgREST) بهيدر apikey فقط دون إرسال Firebase ID Token،
     * مع معالجة ذاتية لأخطاء اختلاف أسماء الأعمدة (PGRST204) أو عمود الترتيب (42703) حتى لا يفشل الحفظ أو الجلب أبداً.
     */
    private val bearerEnabledTables = setOf(
        "public_chat_messages",
        "users",
        "conversations",
        "messages",
        "blocks_reports"
    )

    suspend fun executeRest(
        method: String,
        table: String,
        query: String = "",
        jsonBody: String = "",
        headers: Map<String, String> = emptyMap()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val upperMethod = method.uppercase()
            var currentQuery = query
            var currentBody = jsonBody
            var attempts = 0
            val maxSelfHealAttempts = 15
            var dropAuthOnRetry = false
            val shouldSendBearer = table.trim().lowercase() in bearerEnabledTables ||
                headers.keys.any { it.equals("Authorization", ignoreCase = true) }

            while (true) {
                attempts++
                val url = "$supabaseUrl/rest/v1/$table${if (currentQuery.isNotBlank()) "?$currentQuery" else ""}"

                val builder = Request.Builder()
                    .url(url)
                    .header("apikey", supabaseAnonKey)
                    .header("Content-Type", "application/json")
                    .header("Prefer", "return=representation")

                if (shouldSendBearer && !dropAuthOnRetry) {
                    builder.header("Authorization", "Bearer $supabaseAnonKey")
                }

                for ((k, v) in headers) {
                    if (dropAuthOnRetry && k.equals("Authorization", ignoreCase = true)) continue
                    builder.header(k, v)
                }

                val requestBody = when (upperMethod) {
                    "POST", "PATCH", "PUT" -> currentBody.toRequestBody(jsonMediaType)
                    else -> null
                }

                if (requestBody != null) {
                    builder.method(upperMethod, requestBody)
                } else if (upperMethod == "DELETE") {
                    builder.delete()
                } else {
                    builder.get()
                }

                val request = builder.build()
                val (isSuccessful, code, bodyString) = httpClient.newCall(request).execute().use { response ->
                    Triple(response.isSuccessful, response.code, response.body?.string().orEmpty())
                }

                if (isSuccessful) {
                    return@runCatching bodyString
                }

                // معالجة تلقائية إذا رفض PostgREST مفتاح sb_publishable_ في ترويسة Authorization فقط
                if (shouldSendBearer &&
                    !dropAuthOnRetry &&
                    (code == 401 || code == 400) &&
                    (bodyString.contains("JWS", ignoreCase = true) || bodyString.contains("JWT", ignoreCase = true))
                ) {
                    Log.w(TAG, "PostgREST rejected Authorization token format on '$table', retrying with apikey header")
                    dropAuthOnRetry = true
                    continue
                }

                // 1) معالجة ذاتية لخطأ PGRST204 (عمود غير موجود في جدول Supabase) بحذف العمود غير الموجود وإعادة المحاولة فوراً
                if (attempts < maxSelfHealAttempts &&
                    code == 400 &&
                    bodyString.contains("PGRST204", ignoreCase = true) &&
                    currentBody.isNotBlank()
                ) {
                    val missingCol = missingColumnRegex.find(bodyString)?.groupValues?.getOrNull(1)
                    if (!missingCol.isNullOrBlank()) {
                        val stripped = stripColumnFromJson(currentBody, missingCol)
                        if (stripped != null && stripped != currentBody) {
                            Log.w(TAG, "Auto-stripping unknown column '$missingCol' for table '$table' and retrying")
                            currentBody = stripped
                            continue
                        }
                    }
                }

                // 2) معالجة ذاتية في طلبات GET إذا كان عمود order= غير موجود في الجدول (42703)
                if (attempts <= 2 &&
                    upperMethod == "GET" &&
                    code == 400 &&
                    currentQuery.contains("order=", ignoreCase = true) &&
                    (bodyString.contains("42703") || bodyString.contains("does not exist", ignoreCase = true))
                ) {
                    Log.w(TAG, "Order column missing on '$table', retrying without order")
                    currentQuery = stripOrderAndEnsureLimit(currentQuery, fallbackLimit = 50)
                    continue
                }

                // 3) معالجة ذاتية لخطأ 57014 (PostgreSQL statement timeout) في طلبات GET بإزالة الفرز المكلف وتقليل الحد
                if (attempts <= 3 &&
                    upperMethod == "GET" &&
                    (code == 500 || code == 504) &&
                    (bodyString.contains("57014") || bodyString.contains("statement timeout", ignoreCase = true))
                ) {
                    val nextLimit = when (attempts) {
                        1 -> 35
                        2 -> 15
                        else -> 8
                    }
                    val lighterQuery = stripOrderAndEnsureLimit(currentQuery, fallbackLimit = nextLimit)
                    if (lighterQuery != currentQuery) {
                        Log.w(TAG, "Statement timeout (57014) on '$table', retrying with lighter query: $lighterQuery")
                        currentQuery = lighterQuery
                        continue
                    }
                }

                throw Exception("Supabase REST Error $code: $bodyString")
            }
            ""
        }
    }

    private fun stripOrderAndEnsureLimit(rawQuery: String, fallbackLimit: Int): String {
        val parts = rawQuery.split("&").filter { it.isNotBlank() }.toMutableList()
        parts.removeAll { it.startsWith("order=", ignoreCase = true) }
        val existingLimitIdx = parts.indexOfFirst { it.startsWith("limit=", ignoreCase = true) }
        if (existingLimitIdx >= 0) {
            val currentVal = parts[existingLimitIdx].substringAfter("=").toIntOrNull() ?: (fallbackLimit * 2)
            parts[existingLimitIdx] = "limit=${minOf(currentVal, fallbackLimit)}"
        } else {
            parts.add("limit=$fallbackLimit")
        }
        if (parts.none { it.startsWith("select=", ignoreCase = true) }) {
            parts.add(0, "select=*")
        }
        return parts.joinToString("&")
    }

    private fun stripColumnFromJson(rawJson: String, column: String): String? {
        val trimmed = rawJson.trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    if (!obj.has(column)) return null
                    obj.remove(column)
                    obj.toString()
                }
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    var removedAny = false
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.has(column)) {
                            obj.remove(column)
                            removedAny = true
                        }
                    }
                    if (!removedAny) return null
                    arr.toString()
                }
                else -> null
            }
        }.getOrNull()
    }

    private fun isPublishableKey(): Boolean {
        return supabaseAnonKey.trim().startsWith("sb_publishable_", ignoreCase = true)
    }

    suspend fun uploadFile(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String = "image/webp"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = path.trim().removePrefix("/")
            val candidateBuckets = linkedSetOf(bucket, "chat-media", "profile-images", "marriage-ads")
            var lastErrorDetail = ""

            // للمفاتيح الجديدة sb_publishable_ نجرب أولاً بدون Authorization (لتجنب خطأ Invalid Compact JWS) ثم مع Authorization كبديل
            val authModes = if (isPublishableKey()) listOf(false, true) else listOf(true, false)

            for (targetBucket in candidateBuckets) {
                val url = "$supabaseUrl/storage/v1/object/$targetBucket/$cleanPath"
                var bucketNotFound = false

                for (includeAuthHeader in authModes) {
                    val requestBody = bytes.toRequestBody(contentType.toMediaType())
                    val builder = Request.Builder()
                        .url(url)
                        .header("apikey", supabaseAnonKey)
                        .header("Content-Type", contentType)
                        .header("x-upsert", "true")
                        .post(requestBody)

                    if (includeAuthHeader) {
                        builder.header("Authorization", "Bearer $supabaseAnonKey")
                    }

                    val (ok, code, bodyString, message) = httpClient.newCall(builder.build()).execute().use { response ->
                        Quad(response.isSuccessful, response.code, response.body?.string().orEmpty(), response.message)
                    }

                    if (ok) {
                        return@runCatching "$supabaseUrl/storage/v1/object/public/$targetBucket/$cleanPath"
                    }

                    val detail = bodyString.ifBlank { message.ifBlank { "HTTP $code" } }
                    lastErrorDetail = "[$targetBucket/$cleanPath] ($code): $detail"
                    Log.w(TAG, "Storage upload attempt (auth=$includeAuthHeader) failed $lastErrorDetail")

                    if (code == 404 || detail.contains("Bucket not found", ignoreCase = true)) {
                        bucketNotFound = true
                        break
                    }
                    // إذا لم يكن خطأ مصادقة/توكين (400/401/403)، لا داعي لتكرار نفس الحاوية
                    if (code !in listOf(400, 401, 403)) {
                        break
                    }
                }

                if (!bucketNotFound) {
                    break
                }
            }

            throw Exception("فشل رفع الملف إلى Supabase Storage $lastErrorDetail")
        }
    }

    suspend fun deleteFile(bucket: String, path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = path.trim().removePrefix("/")
            val url = "$supabaseUrl/storage/v1/object/$bucket/$cleanPath"
            val authModes = if (isPublishableKey()) listOf(false, true) else listOf(true, false)
            var lastErrorDetail = ""

            for (includeAuthHeader in authModes) {
                val builder = Request.Builder()
                    .url(url)
                    .header("apikey", supabaseAnonKey)
                    .delete()

                if (includeAuthHeader) {
                    builder.header("Authorization", "Bearer $supabaseAnonKey")
                }

                val (ok, code, bodyString, message) = httpClient.newCall(builder.build()).execute().use { response ->
                    Quad(response.isSuccessful, response.code, response.body?.string().orEmpty(), response.message)
                }

                if (ok || code == 404) {
                    return@runCatching Unit
                }

                val detail = bodyString.ifBlank { message.ifBlank { "HTTP $code" } }
                lastErrorDetail = "[$bucket/$cleanPath] ($code): $detail"
                if (code !in listOf(400, 401, 403)) {
                    break
                }
            }

            throw Exception("فشل حذف الملف من Supabase Storage $lastErrorDetail")
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
