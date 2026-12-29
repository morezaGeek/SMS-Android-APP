package com.morezageek.swiftsms.sms

import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.telephony.TelephonyManager
import com.morezageek.swiftsms.SwiftSmsApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Required RESPOND_VIA_MESSAGE service so Android recognizes SwiftSMS as a Default SMS App
 * and allows quick SMS replies when declining incoming calls.
 */
class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val extras = intent.extras
            val message = extras?.getString(Intent.EXTRA_TEXT).orEmpty()
            val recipients = extractRecipients(intent.data)
            val app = applicationContext as? SwiftSmsApplication

            if (app != null && message.isNotBlank() && recipients.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val defaultSim = app.simManager.getActiveSims().firstOrNull()
                        val requestDelivery = app.preferencesRepository.getSettings().deliveryReportsEnabled
                        for (recipient in recipients) {
                            app.smsSender.sendSms(
                                address = recipient,
                                body = message,
                                sim = defaultSim,
                                requestDeliveryReport = requestDelivery
                            )
                        }
                    } finally {
                        stopSelf(startId)
                    }
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    private fun extractRecipients(uri: Uri?): List<String> {
        val raw = uri?.schemeSpecificPart?.substringBefore("?")?.trim().orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(";", ",")
            .map { Uri.decode(it).trim() }
            .filter { it.isNotBlank() }
    }
}
