package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import org.json.JSONArray

/**
 * مدير إشعارات نظام أندرويد الخارجية لتطبيق «خطابة مسيار».
 * ينشئ قناتين مستقلتين تماماً:
 *  1) قناة «الرسائل الخاصة» (private_messages_channel) بأهمية عالية (IMPORTANCE_HIGH) للظهور المنبثق مع الصوت والاهتزاز.
 *  2) قناة «الدردشة العامة» (public_chat_channel) بأهمية متوسطة (IMPORTANCE_DEFAULT) لسهولة التمييز أو الكتم المستقل من إعدادات النظام.
 */
object KhatabaNotificationManager {

    const val CHANNEL_PRIVATE_MESSAGES = "private_messages_channel"
    const val CHANNEL_PUBLIC_CHAT = "public_chat_channel"

    const val EXTRA_NOTIFICATION_TYPE = "extra_khataba_notification_type"
    const val EXTRA_CONVERSATION_ID = "extra_khataba_conversation_id"

    const val TYPE_PRIVATE_MESSAGE = "private_message"
    const val TYPE_PUBLIC_CHAT = "public_chat"

    private const val PRIVATE_NOTIFICATION_ID_BASE = 100_000
    private const val PUBLIC_CHAT_NOTIFICATION_ID = 200_001
    private const val PUBLIC_CHAT_REQUEST_CODE = 200_001

    private const val PREFS_NAME = "khataba_system_notifications_v1"
    private const val KEY_NOTIFIED_PRIVATE_IDS = "notified_private_message_ids"
    private const val KEY_NOTIFIED_PUBLIC_IDS = "notified_public_message_ids"
    private const val MAX_STORED_IDS = 400

    private const val BRAND_PURPLE = 0xFF7C3AED.toInt()
    private const val BRAND_PINK = 0xFF9333EA.toInt()
    private const val PRIVATE_GROUP_KEY = "com.example.khataba.PRIVATE_MESSAGES"

    @Volatile
    private var cachedLargeIcon: Bitmap? = null

    private val lock = Any()
    private var privateIdsCache: LinkedHashSet<String>? = null
    private var publicIdsCache: LinkedHashSet<String>? = null

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appCtx = context.applicationContext
        val notificationManager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // 1. قناة الرسائل الخاصة — أهمية عالية (Heads-up + صوت + اهتزاز)
        val privateChannel = NotificationChannel(
            CHANNEL_PRIVATE_MESSAGES,
            "الرسائل الخاصة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات الرسائل الخاصة المباشرة مع الأعضاء والخطابات"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
            enableLights(true)
            lightColor = BRAND_PURPLE
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setShowBadge(true)
            setSound(soundUri, audioAttributes)
        }

        // 2. قناة الدردشة العامة — قناة مستقلة بأهمية متوسطة لتمييزها أو كتمها بشكل منفصل
        val publicChannel = NotificationChannel(
            CHANNEL_PUBLIC_CHAT,
            "الدردشة العامة",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات الرسائل الجديدة في غرفة الدردشة المباشرة العامة"
            enableVibration(false)
            enableLights(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setShowBadge(true)
        }

        notificationManager.createNotificationChannel(privateChannel)
        notificationManager.createNotificationChannel(publicChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showPrivateMessageNotification(
        context: Context,
        conversationId: String,
        senderName: String,
        rawMessageText: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val appCtx = context.applicationContext
        if (!hasNotificationPermission(appCtx)) return
        createNotificationChannels(appCtx)

        val cleanSender = senderName.trim().ifBlank { "عضو" }
        val title = "رسالة خاصة من $cleanSender"
        val preview = sanitizeMessagePreview(rawMessageText, isPublicChat = false)
        val effectiveTime = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()

        val notificationId = privateNotificationIdFor(conversationId)
        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TYPE, TYPE_PRIVATE_MESSAGE)
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_PRIVATE_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification_khataba)
            .setColor(BRAND_PURPLE)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(preview)
            )
            .setSubText("رسالة خاصة")
            .setWhen(effectiveTime)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setGroup(PRIVATE_GROUP_KEY)

        resolveLargeIcon(appCtx)?.let { builder.setLargeIcon(it) }

        try {
            NotificationManagerCompat.from(appCtx).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showPublicChatNotification(
        context: Context,
        senderName: String,
        rawMessageText: String,
        hasImage: Boolean = false,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val appCtx = context.applicationContext
        if (!hasNotificationPermission(appCtx)) return
        createNotificationChannels(appCtx)

        val cleanSender = senderName.trim().ifBlank { "عضو" }
        val title = "الدردشة العامة • $cleanSender"
        val preview = if (rawMessageText.isBlank() && hasImage) {
            "📸 صورة في الدردشة العامة"
        } else {
            sanitizeMessagePreview(rawMessageText, isPublicChat = true)
        }
        val effectiveTime = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()

        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TYPE, TYPE_PUBLIC_CHAT)
        }
        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            PUBLIC_CHAT_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_PUBLIC_CHAT)
            .setSmallIcon(R.drawable.ic_notification_khataba)
            .setColor(BRAND_PINK)
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(preview)
            )
            .setSubText("الدردشة المباشرة")
            .setWhen(effectiveTime)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        resolveLargeIcon(appCtx)?.let { builder.setLargeIcon(it) }

        try {
            NotificationManagerCompat.from(appCtx).notify(PUBLIC_CHAT_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelPrivateConversationNotification(context: Context, conversationId: String) {
        if (conversationId.isBlank()) return
        runCatching {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(privateNotificationIdFor(conversationId))
        }
    }

    fun cancelPublicChatNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(PUBLIC_CHAT_NOTIFICATION_ID)
        }
    }

    fun isPrivateMessageNotified(context: Context, messageKey: String): Boolean {
        if (messageKey.isBlank()) return true
        synchronized(lock) {
            return getOrLoadPrivateIds(context).contains(messageKey)
        }
    }

    fun markPrivateMessagesNotified(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(lock) {
            val set = getOrLoadPrivateIds(context)
            var changed = false
            for (k in keys) {
                if (k.isNotBlank() && set.add(k)) {
                    changed = true
                }
            }
            if (changed) {
                trimAndPersistSet(context, KEY_NOTIFIED_PRIVATE_IDS, set)
            }
        }
    }

    fun isPublicMessageNotified(context: Context, messageKey: String): Boolean {
        if (messageKey.isBlank()) return true
        synchronized(lock) {
            return getOrLoadPublicIds(context).contains(messageKey)
        }
    }

    fun markPublicMessagesNotified(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(lock) {
            val set = getOrLoadPublicIds(context)
            var changed = false
            for (k in keys) {
                if (k.isNotBlank() && set.add(k)) {
                    changed = true
                }
            }
            if (changed) {
                trimAndPersistSet(context, KEY_NOTIFIED_PUBLIC_IDS, set)
            }
        }
    }

    private fun privateNotificationIdFor(conversationId: String): Int {
        val hash = conversationId.hashCode() and 0x7FFFFFFF
        return PRIVATE_NOTIFICATION_ID_BASE + (hash % 90_000)
    }

    private fun sanitizeMessagePreview(rawText: String, isPublicChat: Boolean): String {
        val trimmed = rawText.trim()
        val isImageUrl = trimmed.startsWith("data:image/", ignoreCase = true) ||
            ((trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) &&
                (trimmed.contains("firebasestorage.googleapis.com", ignoreCase = true) ||
                    trimmed.contains(".firebasestorage.app", ignoreCase = true) ||
                    trimmed.contains(".supabase.co/storage/", ignoreCase = true) ||
                    trimmed.substringBefore("?").endsWith(".webp", ignoreCase = true) ||
                    trimmed.substringBefore("?").endsWith(".jpg", ignoreCase = true) ||
                    trimmed.substringBefore("?").endsWith(".jpeg", ignoreCase = true) ||
                    trimmed.substringBefore("?").endsWith(".png", ignoreCase = true)))

        return when {
            isImageUrl -> "📸 صورة مرفقة"
            trimmed.isBlank() -> if (isPublicChat) "رسالة جديدة في الدردشة العامة" else "رسالة خاصة جديدة"
            else -> trimmed
        }
    }

    private fun resolveLargeIcon(context: Context): Bitmap? {
        cachedLargeIcon?.let { if (!it.isRecycled) return it }
        return runCatching {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(context.resources, R.drawable.ic_khataba_neon_v2, options)
                ?: return null
            val scaled = if (decoded.width > 128 || decoded.height > 128) {
                Bitmap.createScaledBitmap(decoded, 128, 128, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            cachedLargeIcon = scaled
            scaled
        }.getOrNull()
    }

    private fun getOrLoadPrivateIds(context: Context): LinkedHashSet<String> {
        privateIdsCache?.let { return it }
        return loadIdSet(context, KEY_NOTIFIED_PRIVATE_IDS).also { privateIdsCache = it }
    }

    private fun getOrLoadPublicIds(context: Context): LinkedHashSet<String> {
        publicIdsCache?.let { return it }
        return loadIdSet(context, KEY_NOTIFIED_PUBLIC_IDS).also { publicIdsCache = it }
    }

    private fun loadIdSet(context: Context, key: String): LinkedHashSet<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key, null) ?: return linkedSetOf()
        val result = linkedSetOf<String>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotBlank()) result.add(item)
            }
        }
        return result
    }

    private fun trimAndPersistSet(context: Context, key: String, set: LinkedHashSet<String>) {
        while (set.size > MAX_STORED_IDS) {
            val iterator = set.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            } else {
                break
            }
        }
        val arr = JSONArray()
        for (item in set) {
            arr.put(item)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(key, arr.toString()).apply()
    }
}
