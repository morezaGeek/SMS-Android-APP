package com.morezageek.swiftsms.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.morezageek.swiftsms.MainActivity
import com.morezageek.swiftsms.R
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.preferences.NotificationActionType
import com.morezageek.swiftsms.data.preferences.UserSettings
import com.morezageek.swiftsms.util.OtpExtractor

class SmsNotificationManager(private val context: Context) {

    private val systemManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun channelIdFor(settings: UserSettings): String =
        "${CHANNEL_PREFIX}${settings.notificationChannelVersion}"

    /**
     * Ensures a NotificationChannel matching the user's latest sound and vibration settings exists.
     * On Android 8+, channel sound/vibration cannot be mutated in-place, so we create a fresh
     * versioned channel and delete older versions whenever sound or vibration settings change.
     */
    fun ensureNotificationChannel(settings: UserSettings): String {
        val currentChannelId = channelIdFor(settings)
        val manager = systemManager

        // Clean up older versioned SMS channels so Android Settings stays tidy
        manager.notificationChannels
            .filter { it.id.startsWith(CHANNEL_PREFIX) && it.id != currentChannelId }
            .forEach { oldChannel ->
                runCatching { manager.deleteNotificationChannel(oldChannel.id) }
            }

        if (manager.getNotificationChannel(currentChannelId) == null) {
            val channelName = if (settings.isPersian) "پیامک‌های دریافتی" else "Incoming SMS"
            val channelDesc = if (settings.isPersian) {
                "اعلان پیامک‌های جدید با تنظیمات دلخواه صدا، ویبره و دکمه‌ها"
            } else {
                "Incoming SMS notifications with custom sound, vibration, and actions"
            }

            val channel = NotificationChannel(
                currentChannelId,
                channelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = channelDesc
                enableLights(true)
                enableVibration(settings.notificationVibrationEnabled)
                if (settings.notificationVibrationEnabled) {
                    vibrationPattern = settings.notificationVibrationPattern.timings
                } else {
                    vibrationPattern = longArrayOf(0L)
                }

                if (settings.notificationSoundEnabled) {
                    val soundUri: Uri? = settings.notificationSoundUri
                        ?.takeIf { it.isNotBlank() }
                        ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

                    val audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    setSound(soundUri, audioAttributes)
                } else {
                    setSound(null, null)
                }
            }
            manager.createNotificationChannel(channel)
        }
        return currentChannelId
    }

    fun showIncomingSmsNotification(
        smsId: Long,
        threadId: Long,
        address: String,
        displayName: String,
        body: String,
        simInfo: SimInfo?,
        subscriptionId: Int,
        isSpam: Boolean,
        settings: UserSettings
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = ensureNotificationChannel(settings)
        val notificationId = notificationIdFor(threadId, address)
        val isPersian = settings.isPersian

        // Tapping notification opens MainActivity directly into this conversation
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.morezageek.swiftsms.OPEN_CONVERSATION_$notificationId"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            putExtra(MainActivity.EXTRA_ADDRESS, address)
            putExtra(MainActivity.EXTRA_OPEN_CONVERSATION, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val simTag = simInfo?.shortLabel(isPersian)
        val title = buildString {
            append(displayName.ifBlank { address })
            if (isSpam) {
                append(if (isPersian) " • اسپم" else " • Spam")
            }
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (!simTag.isNullOrBlank()) {
            builder.setSubText(simTag)
        }

        // Attach customizable user-configured action buttons (up to 3)
        val detectedOtp = OtpExtractor.extractOtp(body)
        settings.notificationActions.take(3).forEachIndexed { index, actionType ->
            when (actionType) {
                NotificationActionType.REPLY -> {
                    val replyLabel = if (isPersian) "پاسخ سریع" else "Reply"
                    val remoteInput = RemoteInput.Builder(KEY_INLINE_REPLY)
                        .setLabel(if (isPersian) "پیام خود را بنویسید..." else "Type your reply...")
                        .build()

                    val replyIntent = buildActionIntent(
                        action = NotificationActionReceiver.ACTION_REPLY,
                        smsId = smsId,
                        threadId = threadId,
                        address = address,
                        notificationId = notificationId,
                        subscriptionId = subscriptionId
                    )
                    val replyPendingIntent = PendingIntent.getBroadcast(
                        context,
                        notificationId * 10 + index + 1,
                        replyIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    val action = NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_send,
                        replyLabel,
                        replyPendingIntent
                    )
                        .addRemoteInput(remoteInput)
                        .setAllowGeneratedReplies(true)
                        .build()
                    builder.addAction(action)
                }

                NotificationActionType.MARK_AS_READ -> {
                    val label = if (isPersian) "خوانده شد" else "Mark as read"
                    val intent = buildActionIntent(
                        action = NotificationActionReceiver.ACTION_MARK_AS_READ,
                        smsId = smsId,
                        threadId = threadId,
                        address = address,
                        notificationId = notificationId,
                        subscriptionId = subscriptionId
                    )
                    val pending = PendingIntent.getBroadcast(
                        context,
                        notificationId * 10 + index + 1,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(android.R.drawable.ic_menu_view, label, pending)
                }

                NotificationActionType.COPY_OTP -> {
                    val copyValue = detectedOtp ?: body
                    val label = if (detectedOtp != null) {
                        if (isPersian) "کپی کد $detectedOtp" else "Copy $detectedOtp"
                    } else {
                        if (isPersian) "کپی متن" else "Copy text"
                    }
                    val intent = buildActionIntent(
                        action = NotificationActionReceiver.ACTION_COPY_TEXT,
                        smsId = smsId,
                        threadId = threadId,
                        address = address,
                        notificationId = notificationId,
                        subscriptionId = subscriptionId
                    ).apply {
                        putExtra(NotificationActionReceiver.EXTRA_COPY_TEXT, copyValue)
                    }
                    val pending = PendingIntent.getBroadcast(
                        context,
                        notificationId * 10 + index + 1,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(android.R.drawable.ic_menu_edit, label, pending)
                }

                NotificationActionType.MARK_SPAM -> {
                    val label = if (isPersian) "اسپم" else "Spam"
                    val intent = buildActionIntent(
                        action = NotificationActionReceiver.ACTION_MARK_SPAM,
                        smsId = smsId,
                        threadId = threadId,
                        address = address,
                        notificationId = notificationId,
                        subscriptionId = subscriptionId
                    )
                    val pending = PendingIntent.getBroadcast(
                        context,
                        notificationId * 10 + index + 1,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(android.R.drawable.ic_dialog_alert, label, pending)
                }

                NotificationActionType.DELETE -> {
                    val label = if (isPersian) "حذف" else "Delete"
                    val intent = buildActionIntent(
                        action = NotificationActionReceiver.ACTION_DELETE,
                        smsId = smsId,
                        threadId = threadId,
                        address = address,
                        notificationId = notificationId,
                        subscriptionId = subscriptionId
                    )
                    val pending = PendingIntent.getBroadcast(
                        context,
                        notificationId * 10 + index + 1,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(android.R.drawable.ic_menu_delete, label, pending)
                }
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS permission not granted
        }
    }

    fun sendTestNotification(settings: UserSettings, firstSim: SimInfo?) {
        val isPersian = settings.isPersian
        showIncomingSmsNotification(
            smsId = -999L,
            threadId = -1L,
            address = "+989120000000",
            displayName = if (isPersian) "پیام آزمایشی SwiftSMS" else "SwiftSMS Test",
            body = if (isPersian) {
                "این یک اعلان آزمایشی است. کد تایید: 482910 — دکمه‌ها، صدا و ویبره را بررسی کنید."
            } else {
                "This is a test notification. Code: 482910 — verify your buttons, sound, and vibration."
            },
            simInfo = firstSim ?: SimInfo(-1, 1, "SIM 1", "SIM 1"),
            subscriptionId = firstSim?.subscriptionId ?: -1,
            isSpam = false,
            settings = settings
        )
    }

    fun previewVibration(pattern: com.morezageek.swiftsms.data.preferences.VibrationPattern) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            // Convert legacy NotificationChannel timings [0, on, off, on...] into explicit
            // (duration, amplitude) arrays with NO leading 0ms step (prevents MIUI/HyperOS HAL drop).
            val raw = pattern.timings
            val startIndex = if (raw.size >= 2 && raw[0] == 0L) 1 else 0
            val count = raw.size - startIndex
            if (count <= 0) return

            val effect = if (count == 1) {
                android.os.VibrationEffect.createOneShot(raw[startIndex].coerceAtLeast(30L), 255)
            } else {
                val durations = LongArray(count) { i -> raw[startIndex + i].coerceAtLeast(20L) }
                val amplitudes = IntArray(count) { i -> if (i % 2 == 0) 255 else 0 }
                android.os.VibrationEffect.createWaveform(durations, amplitudes, -1)
            }

            // Do NOT call vibrator.cancel() right before vibrate() — on Xiaomi MIUI/HyperOS HAL
            // an immediate cancel() can race and drop the incoming vibrate() call; vibrate() already replaces active vibration.
            // Use USAGE_ALARM for explicit Settings preview so Silent/DND/haptics-off does not silence the test pulse.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = android.os.VibrationAttributes.Builder()
                    .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, audioAttrs)
            }
        }
    }

    fun cancelNotification(notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    fun cancelForThread(threadId: Long, address: String) {
        cancelNotification(notificationIdFor(threadId, address))
    }

    private fun buildActionIntent(
        action: String,
        smsId: Long,
        threadId: Long,
        address: String,
        notificationId: Int,
        subscriptionId: Int
    ): Intent = Intent(context, NotificationActionReceiver::class.java).apply {
        this.action = action
        putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId)
        putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
        putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
        putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        putExtra(NotificationActionReceiver.EXTRA_SUBSCRIPTION_ID, subscriptionId)
    }

    private fun notificationIdFor(threadId: Long, address: String): Int {
        val key = if (threadId > 0L) threadId.hashCode() else address.hashCode()
        return (key and 0x0FFF_FFFF).coerceAtLeast(100)
    }

    companion object {
        private const val CHANNEL_PREFIX = "swiftsms_incoming_v"
        const val KEY_INLINE_REPLY = "key_swiftsms_inline_reply"
    }
}
