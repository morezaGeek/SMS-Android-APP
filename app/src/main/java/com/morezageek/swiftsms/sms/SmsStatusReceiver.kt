package com.morezageek.swiftsms.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.morezageek.swiftsms.SwiftSmsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        if (smsId <= 0L) return

        val app = context.applicationContext as? SwiftSmsApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (resultCode == Activity.RESULT_OK) {
                            app.smsRepository.updateMessageTypeAndStatus(
                                smsId = smsId,
                                type = Telephony.Sms.MESSAGE_TYPE_SENT,
                                status = Telephony.Sms.STATUS_NONE
                            )
                        } else {
                            app.smsRepository.updateMessageTypeAndStatus(
                                smsId = smsId,
                                type = Telephony.Sms.MESSAGE_TYPE_FAILED,
                                status = Telephony.Sms.STATUS_FAILED
                            )
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (resultCode == Activity.RESULT_OK) {
                            app.smsRepository.updateMessageTypeAndStatus(
                                smsId = smsId,
                                status = Telephony.Sms.STATUS_COMPLETE
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.morezageek.swiftsms.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.morezageek.swiftsms.ACTION_SMS_DELIVERED"
        const val EXTRA_SMS_ID = "extra_sms_id"
    }
}
