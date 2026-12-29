package com.morezageek.swiftsms.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.morezageek.swiftsms.SwiftSmsApplication
import com.morezageek.swiftsms.data.model.ConversationCategory
import com.morezageek.swiftsms.util.PhoneNumberMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Telephony.Sms.Intents.SMS_DELIVER_ACTION &&
            action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        ) {
            return
        }

        val app = context.applicationContext as? SwiftSmsApplication ?: return
        val isDefault = app.smsRepository.isDefaultSmsApp()

        // Avoid duplicate processing: when default SMS app, Android delivers both SMS_DELIVER and SMS_RECEIVED.
        if (action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION && isDefault) {
            return
        }
        // Only handle SMS_DELIVER when we are actually the default app.
        if (action == Telephony.Sms.Intents.SMS_DELIVER_ACTION && !isDefault) {
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val (subId, simInfo) = app.simManager.extractIncomingSim(intent)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val receivedAt = System.currentTimeMillis()
                // Reassemble multi-part incoming SMS messages grouped by sender
                val grouped = LinkedHashMap<String, StringBuilder>()
                val sentTimestamps = HashMap<String, Long>()
                for (pdu in messages) {
                    val sender = pdu.displayOriginatingAddress ?: pdu.originatingAddress ?: continue
                    val bodyPart = pdu.displayMessageBody ?: pdu.messageBody ?: ""
                    grouped.getOrPut(sender) { StringBuilder() }.append(bodyPart)
                    sentTimestamps.putIfAbsent(sender, pdu.timestampMillis.takeIf { it > 0L } ?: receivedAt)
                }

                val rules = app.database.filterRuleDao().getAll()
                val settings = app.preferencesRepository.getSettings()

                for ((sender, bodyBuilder) in grouped) {
                    val fullBody = bodyBuilder.toString()
                    val dateSent = sentTimestamps[sender] ?: receivedAt
                    val category = PhoneNumberMatcher.classifyAddress(sender, rules)

                    val (smsId, threadId) = app.smsRepository.insertIncomingSms(
                        address = sender,
                        body = fullBody,
                        timestamp = receivedAt,
                        subscriptionId = subId,
                        simSlot = simInfo?.slotNumber,
                        simDisplayName = simInfo?.carrierName?.ifBlank { simInfo.displayName },
                        markAsRead = (category == ConversationCategory.BLOCKED),
                        dateSent = dateSent
                    )

                    val shouldNotify = when (category) {
                        ConversationCategory.BLOCKED -> false
                        ConversationCategory.SPAM -> settings.notificationsEnabled && settings.notifySpamMessages
                        ConversationCategory.INBOX -> settings.notificationsEnabled
                    }

                    if (shouldNotify) {
                        val displayName = app.smsRepository.resolveContactName(sender)
                        app.notificationManager.showIncomingSmsNotification(
                            smsId = smsId,
                            threadId = threadId,
                            address = sender,
                            displayName = displayName,
                            body = fullBody,
                            simInfo = simInfo,
                            subscriptionId = subId,
                            isSpam = category == ConversationCategory.SPAM,
                            settings = settings
                        )
                    }
                }

                // If another app is default SMS handler, give it ~600ms to commit the SMS row then refresh UI
                if (!isDefault) {
                    kotlinx.coroutines.delay(600L)
                    app.smsRepository.notifyLocalSmsChanged()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
