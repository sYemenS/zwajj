package com.example.supabase

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.concurrent.TimeUnit

object SupabaseClient {
    private const val TAG = "SupabaseClient"

    var supabaseUrl: String = "https://cfqyhzifplonoazgyrjf.supabase.co"
    var supabaseAnonKey: String = "sb_publishable_1pCYaNe-pEqxxQkQtFHUQA_r0Ns39s5"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun executeRest(
        method: String,
        table: String,
        query: String = "",
        jsonBody: String = "",
        headers: Map<String, String> = emptyMap()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$supabaseUrl/rest/v1/$table${if (query.isNotBlank()) "?$query" else ""}"

            val builder = Request.Builder()
                .url(url)
                .header("apikey", supabaseAnonKey)
                .header("Content-Type", "application/json")
                .header("Prefer", "return=representation")

            for ((k, v) in headers) {
                builder.header(k, v)
            }

            val requestBody = when (method.uppercase()) {
                "POST" -> jsonBody.toRequestBody(jsonMediaType)
                "PATCH", "PUT" -> jsonBody.toRequestBody(jsonMediaType)
                "DELETE" -> null
                else -> null
            }

            if (requestBody != null) {
                builder.method(method.uppercase(), requestBody)
            } else if (method.uppercase() == "DELETE") {
                builder.delete()
            } else {
                builder.get()
            }

            val request = builder.build()
            httpClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw Exception("Supabase REST Error ${response.code}: $bodyString")
                }
                bodyString
            }
        }
    }

    suspend fun uploadFile(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String = "image/webp"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$supabaseUrl/storage/v1/object/$bucket/$path"

            val requestBody = bytes.toRequestBody(contentType.toMediaType())
            val request = Request.Builder()
                .url(url)
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $supabaseAnonKey")
                .header("Content-Type", contentType)
                .header("x-upsert", "true")
                .post(requestBody)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = bodyString.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                    Log.e(TAG, "Storage upload failed [$bucket/$path] (${response.code}): $detail")
                    throw Exception("فشل رفع الملف إلى Supabase Storage [$bucket/$path] (${response.code}): $detail")
                }
                "$supabaseUrl/storage/v1/object/public/$bucket/$path"
            }
        }
    }

    suspend fun deleteFile(bucket: String, path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$supabaseUrl/storage/v1/object/$bucket/$path"

            val request = Request.Builder()
                .url(url)
                .header("apikey", supabaseAnonKey)
                .header("Authorization", "Bearer $supabaseAnonKey")
                .delete()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyString = response.body?.string().orEmpty()
                    val detail = bodyString.ifBlank { response.message.ifBlank { "HTTP ${response.code}" } }
                    Log.e(TAG, "Storage delete failed [$bucket/$path] (${response.code}): $detail")
                    throw Exception("فشل حذف الملف من Supabase Storage [$bucket/$path] (${response.code}): $detail")
                }
            }
            Unit
        }
    }
}
