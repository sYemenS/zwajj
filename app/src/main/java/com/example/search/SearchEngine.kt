package com.example.search

/**
 * محرك البحث المتقدم والتصفية من جهة العميل لتطبيق «خطابة مسيار» (القسم 7).
 * ينفذ تطبيع النص العربي والفرز محلياً لتفادي أخطاء الفهارس المركبة في Firestore.
 */

data class SearchableProfile(
    val id: String,
    val name: String,
    val age: Int,
    val height: Int? = null,
    val weight: Int? = null,
    val gender: String, // "female" | "male"
    val country: String = "",
    val region: String = "",
    val city: String = "",
    val maritalStatus: String = "",
    val marriageType: String = "",
    val bio: String = "",
    val photoPrivacy: String = "hidden", // "public" | "hidden"
    val photoVisible: Boolean = false,
    val isVerified: Boolean = false,
    val status: String = "approved",
    val publisherType: String = "member", // "matchmaker" | "member"
    val ownerId: String = "",
    val matchmakerName: String = "",
    val createdAtMs: Long = 0L
)

data class ProfileFilter(
    val query: String = "",
    val gender: String? = null,
    val minAge: Int = 18,
    val maxAge: Int? = null,
    val country: String? = null,
    val region: String? = null,
    val city: String? = null,
    val maritalStatus: String? = null,
    val marriageType: String? = null,
    val publisherType: String? = null,
    val onlyVerified: Boolean = false,
    val onlyPublicPhoto: Boolean = false,
    val minHeight: Int? = null,
    val maxHeight: Int? = null,
    val minWeight: Int? = null,
    val maxWeight: Int? = null
)

object SearchEngine {

    private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * تطبيع النص العربي لتوحيد الهمزات والتاء المربوطة والألف المقصورة وإزالة التشكيل.
     */
    fun normalizeArabic(input: String): String {
        return input
            .trim()
            .lowercase()
            .replace(DIACRITICS_REGEX, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(WHITESPACE_REGEX, " ")
    }

    /**
     * تصفية وفرز ملفات مجموعة profiles من جهة العميل مع استبعاد الحسابات المحظورة والالتزام بشرط 18+.
     */
    fun filterAndSortProfiles(
        profiles: List<SearchableProfile>,
        filter: ProfileFilter,
        blockedUserIds: Set<String> = emptySet()
    ): List<SearchableProfile> {
        val normalizedQuery = normalizeArabic(filter.query)
        val effectiveMinAge = filter.minAge.coerceAtLeast(18)

        return profiles
            .asSequence()
            .filter { p ->
                (p.status == "approved" || p.status == "published") &&
                    p.age >= 18 &&
                    p.ownerId !in blockedUserIds
            }
            .filter { p -> filter.gender.isNullOrBlank() || p.gender.equals(filter.gender, ignoreCase = true) }
            .filter { p -> p.age >= effectiveMinAge && (filter.maxAge == null || p.age <= filter.maxAge) }
            .filter { p -> matchesNormalized(p.country, filter.country) }
            .filter { p -> matchesNormalized(p.region, filter.region) }
            .filter { p -> matchesNormalized(p.city, filter.city) }
            .filter { p -> matchesNormalized(p.maritalStatus, filter.maritalStatus) }
            .filter { p -> matchesNormalized(p.marriageType, filter.marriageType) }
            .filter { p -> filter.publisherType.isNullOrBlank() || p.publisherType == filter.publisherType }
            .filter { p -> !filter.onlyVerified || p.isVerified }
            .filter { p -> !filter.onlyPublicPhoto || (p.photoVisible && p.photoPrivacy == "public") }
            .filter { p -> filter.minHeight == null || (p.height != null && p.height >= filter.minHeight) }
            .filter { p -> filter.maxHeight == null || (p.height != null && p.height <= filter.maxHeight) }
            .filter { p -> filter.minWeight == null || (p.weight != null && p.weight >= filter.minWeight) }
            .filter { p -> filter.maxWeight == null || (p.weight != null && p.weight <= filter.maxWeight) }
            .filter { p ->
                if (normalizedQuery.isEmpty()) return@filter true
                val haystack = normalizeArabic(
                    "${p.name} ${p.bio} ${p.city} ${p.region} ${p.country} ${p.matchmakerName}"
                )
                haystack.contains(normalizedQuery)
            }
            .sortedByDescending { it.createdAtMs }
            .toList()
    }

    private fun matchesNormalized(value: String, expected: String?): Boolean {
        if (expected.isNullOrBlank()) return true
        return normalizeArabic(value) == normalizeArabic(expected)
    }
}
