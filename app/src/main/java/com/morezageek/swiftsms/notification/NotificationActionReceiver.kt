package com.morezageek.swiftsms.notification

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.RemoteInput
import com.morezageek.swiftsms.SwiftSmsApplication
import com.morezageek.swiftsms.data.local.FilterCategory
import com.morezageek.swiftsms.data.local.FilterMatchType
import com.morezageek.swiftsms.data.local.FilterRuleEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? SwiftSmsApplication ?: return
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        val threadId = intent.getLongExtra(EXTRA_THREAD_ID, -1L)
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val subscriptionId = intent.getIntExtra(EXTRA_SUBSCRIPTION_ID, -1)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val currentSettings = app.preferencesRepository.getSettings()
                val isPersian = currentSettings.isPersian
                when (intent.action) {
                    ACTION_REPLY -> {
                        val remoteInput = RemoteInput.getResultsFromIntent(intent)
                        val replyText = remoteInput
                            ?.getCharSequence(SmsNotificationManager.KEY_INLINE_REPLY)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (replyText.isNotBlank() && address.isNotBlank()) {
                            val sim = app.simManager.getSimBySubscriptionId(subscriptionId)
                                ?: app.simManager.getActiveSims().firstOrNull()
                            app.smsSender.sendSms(
                                address = address,
                                body = replyText,
                                sim = sim,
                                requestDeliveryReport = currentSettings.deliveryReportsEnabled
                            )
                            if (threadId > 0L) app.smsRepository.markThreadAsRead(threadId)
                            showToast(context, if (isPersian) "پاسخ ارسال شد" else "Reply sent")
                        }
                        if (notificationId >= 0) app.notificationManager.cancelNotification(notificationId)
                    }

                    ACTION_MARK_AS_READ -> {
                        if (threadId > 0L || address.isNotBlank()) {
                            app.smsRepository.markThreadAsRead(threadId, address)
                        }
                        if (notificationId >= 0) app.notificationManager.cancelNotification(notificationId)
                    }

                    ACTION_COPY_TEXT -> {
                        val textToCopy = intent.getStringExtra(EXTRA_COPY_TEXT).orEmpty()
                        if (textToCopy.isNotBlank()) {
                            Handler(Looper.getMainLooper()).post {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("SwiftSMS", textToCopy))
                                Toast.makeText(
                                    context,
                                    if (isPersian) "کپی شد: $textToCopy" else "Copied: $textToCopy",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        if (threadId > 0L) app.smsRepository.markThreadAsRead(threadId)
                        if (notificationId >= 0) app.notificationManager.cancelNotification(notificationId)
                    }

                    ACTION_MARK_SPAM -> {
                        if (address.isNotBlank()) {
                            app.database.filterRuleDao().insert(
                                FilterRuleEntity(
                                    pattern = address,
                                    matchType = FilterMatchType.EXACT,
                                    category = FilterCategory.SPAM,
                                    note = if (isPersian) "افزوده‌شده از اعلان" else "Added from notification"
                                )
                            )
                            showToast(context, if (isPersian) "به لیست اسپم اضافه شد" else "Marked as Spam")
                        }
                        if (notificationId >= 0) app.notificationManager.cancelNotification(notificationId)
                    }

                    ACTION_DELETE -> {
                        if (smsId > 0L) {
                            app.smsRepository.deleteMessage(smsId)
                            showToast(context, if (isPersian) "پیام حذف شد" else "Message deleted")
                        }
                        if (notificationId >= 0) app.notificationManager.cancelNotification(notificationId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_REPLY = "com.morezageek.swiftsms.notif.REPLY"
        const val ACTION_MARK_AS_READ = "com.morezageek.swiftsms.notif.MARK_AS_READ"
        const val ACTION_COPY_TEXT = "com.morezageek.swiftsms.notif.COPY_TEXT"
        const val ACTION_MARK_SPAM = "com.morezageek.swiftsms.notif.MARK_SPAM"
        const val ACTION_DELETE = "com.morezageek.swiftsms.notif.DELETE"

        const val EXTRA_SMS_ID = "extra_sms_id"
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_SUBSCRIPTION_ID = "extra_subscription_id"
        const val EXTRA_COPY_TEXT = "extra_copy_text"
    }
}
