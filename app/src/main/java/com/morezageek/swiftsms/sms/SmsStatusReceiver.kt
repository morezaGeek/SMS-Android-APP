package com.morezageek.swiftsms.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import com.morezageek.swiftsms.SwiftSmsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1L)
        if (smsId <= 0L) return

        val app = context.applicationContext as? SwiftSmsApplication ?: return
        // CRITICAL: Capture resultCode BEFORE goAsync()! BroadcastReceiver.goAsync() clears
        // mPendingResult, which causes subsequent calls to `resultCode` to always return 0 (RESULT_CANCELED),
        // falsely marking every sent SMS as Failed until the delivery report arrives.
        val capturedResultCode = resultCode
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (capturedResultCode == Activity.RESULT_OK) {
                            // Update type to SENT without overwriting status so STATUS_PENDING
                            // (or already-received STATUS_COMPLETE) is preserved.
                            app.smsRepository.updateMessageTypeAndStatus(
                                smsId = smsId,
                                type = Telephony.Sms.MESSAGE_TYPE_SENT,
                                status = null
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
                        val pdu = intent.getByteArrayExtra("pdu")
                        val format = intent.getStringExtra("format")
                        val rawStatus = pdu?.let { bytes ->
                            runCatching {
                                val message = if (!format.isNullOrBlank()) {
                                    SmsMessage.createFromPdu(bytes, format)
                                } else {
                                    @Suppress("DEPRECATION")
                                    SmsMessage.createFromPdu(bytes)
                                }
                                message?.status
                            }.getOrNull()
                        }

                        val mappedStatus = mapDeliveryStatus(
                            rawStatus = rawStatus,
                            format = format,
                            resultCode = capturedResultCode
                        )
                        app.smsRepository.updateMessageTypeAndStatus(
                            smsId = smsId,
                            type = if (mappedStatus == Telephony.Sms.STATUS_COMPLETE) {
                                Telephony.Sms.MESSAGE_TYPE_SENT
                            } else {
                                null
                            },
                            status = mappedStatus
                        )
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

        /**
         * Maps GSM (3GPP TS 23.040 TP-Status) / CDMA (3GPP2) delivery report status codes
         * to Android's Telephony.Sms.STATUS_* constants.
         */
        internal fun mapDeliveryStatus(rawStatus: Int?, format: String?, resultCode: Int): Int {
            if (rawStatus == null) {
                return if (resultCode == Activity.RESULT_OK) {
                    Telephony.Sms.STATUS_COMPLETE
                } else {
                    Telephony.Sms.STATUS_FAILED
                }
            }
            if (format.equals("3gpp2", ignoreCase = true)) {
                val errorClass = (rawStatus shr 24) and 0x03
                return when (errorClass) {
                    0 -> Telephony.Sms.STATUS_COMPLETE
                    2 -> Telephony.Sms.STATUS_PENDING
                    else -> Telephony.Sms.STATUS_FAILED
                }
            }
            // GSM TP-Status: 0x00..0x1F = completed, 0x20..0x3F = temporary error (pending), >=0x40 = failed
            return when {
                rawStatus in 0..31 -> Telephony.Sms.STATUS_COMPLETE
                rawStatus in 32..63 -> Telephony.Sms.STATUS_PENDING
                else -> Telephony.Sms.STATUS_FAILED
            }
        }
    }
}
