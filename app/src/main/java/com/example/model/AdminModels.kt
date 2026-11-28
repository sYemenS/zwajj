package com.example.model

import androidx.annotation.Keep
import org.json.JSONObject

@Keep
data class AdminReportItem(
    val id: String = "",
    val reporterId: String = "",
    val reportedId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "pending",
    val createdAt: String = ""
)

@Keep
data class AdminPlatformSettings(
    val announcementBanner: String = "",
    val supportWhatsApp: String = "966556164209",
    val allowNewPosts: Boolean = true,
    val requireManualApproval: Boolean = false,
    val maintenanceMessage: String = ""
) {
    fun toJsonString(): String = JSONObject()
        .put("announcementBanner", announcementBanner)
        .put("supportWhatsApp", supportWhatsApp)
        .put("allowNewPosts", allowNewPosts)
        .put("requireManualApproval", requireManualApproval)
        .put("maintenanceMessage", maintenanceMessage)
        .toString()

    companion object {
        fun fromJsonString(raw: String): AdminPlatformSettings {
            return runCatching {
                val obj = JSONObject(raw)
                AdminPlatformSettings(
                    announcementBanner = obj.optString("announcementBanner", ""),
                    supportWhatsApp = obj.optString("supportWhatsApp", "966556164209").ifBlank { "966556164209" },
                    allowNewPosts = obj.optBoolean("allowNewPosts", true),
                    requireManualApproval = obj.optBoolean("requireManualApproval", false),
                    maintenanceMessage = obj.optString("maintenanceMessage", "")
                )
            }.getOrDefault(AdminPlatformSettings())
        }
    }
}
