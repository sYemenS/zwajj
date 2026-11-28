package com.example.matchmakers

import com.example.model.MarriageProfile
import com.example.model.MatchmakerAccount
import com.example.search.SearchEngine
import com.example.supabase.SupabaseClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Locale

/**
 * مستودع دليل الخطابات والوسيطات لتطبيق «خطابة مسيار».
 * يقرأ مباشرة من جدول matchmakers في Supabase PostgreSQL ويستبعد غير المفعلات/المؤرشفات.
 */
class MatchmakersRepository {
    companion object {
        const val TABLE_MATCHMAKERS = "matchmakers"
    }

    suspend fun fetchActiveMatchmakers(): Result<List<MatchmakerAccount>> = withContext(Dispatchers.IO) {
        runCatching {
            val body = SupabaseClient.executeRest(
                method = "GET",
                table = TABLE_MATCHMAKERS,
                query = "select=*&order=created_at.desc"
            ).getOrThrow().trim()
            if (body.isEmpty()) return@runCatching emptyList()

            val arr = JSONArray(body)
            val result = mutableListOf<MatchmakerAccount>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val isVerified = obj.optBoolean("is_verified", true)
                val isArchived = obj.optBoolean("is_archived", !isVerified)
                if (isArchived) continue

                val username = obj.optString("id", obj.optString("user_id", ""))
                    .trim()
                    .lowercase(Locale.ROOT)
                    .removePrefix("@")
                if (username.isBlank()) continue

                result.add(
                    MatchmakerAccount(
                        username = username,
                        displayName = obj.optString("name", username).trim().ifBlank { "الخطابة $username" },
                        phone = obj.optString("phone", obj.optString("whatsapp", "")).trim(),
                        isArchived = false,
                        createdAt = obj.optString("created_at", "").trim(),
                        updatedAt = obj.optString("updated_at", "").trim()
                    )
                )
            }
            result.distinctBy { it.cleanId }
        }
    }

    fun getProfilesForMatchmaker(
        matchmaker: MatchmakerAccount,
        allProfiles: List<MarriageProfile>
    ): List<MarriageProfile> {
        return allProfiles.filter { p ->
            p.matchmakerUsername.equals(matchmaker.cleanId, ignoreCase = true) ||
                p.matchmakerName.equals(matchmaker.displayName, ignoreCase = true)
        }
    }

    fun filterMatchmakers(
        matchmakers: List<MatchmakerAccount>,
        allProfiles: List<MarriageProfile>,
        query: String = "",
        country: String = ""
    ): List<MatchmakerAccount> {
        val normQuery = SearchEngine.normalizeArabic(query)
        val normCountry = SearchEngine.normalizeArabic(country)

        return matchmakers
            .filter { !it.isArchived }
            .distinctBy { it.cleanId }
            .filter { mm ->
                val mmProfiles = getProfilesForMatchmaker(mm, allProfiles)
                val matchesQuery = if (normQuery.isEmpty()) {
                    true
                } else {
                    val haystack = SearchEngine.normalizeArabic(
                        "${mm.displayName} ${mm.cleanId} " +
                            mmProfiles.joinToString(" ") { "${it.country} ${it.region} ${it.city}" }
                    )
                    haystack.contains(normQuery)
                }

                val matchesCountry = if (normCountry.isEmpty()) {
                    true
                } else {
                    mmProfiles.any { SearchEngine.normalizeArabic(it.country) == normCountry }
                }

                matchesQuery && matchesCountry
            }
    }
}
