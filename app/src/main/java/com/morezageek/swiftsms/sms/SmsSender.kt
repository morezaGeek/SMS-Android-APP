package com.morezageek.swiftsms.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import com.morezageek.swiftsms.data.model.SimInfo
import com.morezageek.swiftsms.data.repository.SmsRepository
import com.morezageek.swiftsms.data.sim.SimManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsSender(
    private val context: Context,
    private val simManager: SimManager,
    private val smsRepository: SmsRepository
) {
    /**
     * Sends an SMS (single or multipart for Persian/Unicode/long messages) using the selected SIM.
     * Requests carrier delivery reports by default when [requestDeliveryReport] is true.
     * Returns Result containing the saved message row ID (or -1L if not default SMS app).
     */
    suspend fun sendSms(
        address: String,
        body: String,
        sim: SimInfo?,
        requestDeliveryReport: Boolean = true
    ): Result<Long> = withContext(Dispatchers.IO) {
        val cleanAddress = address.trim()
        val cleanBody = body.trim()
        if (cleanAddress.isBlank() || cleanBody.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty recipient or message"))
        }

        val resolvedSim = sim ?: simManager.getActiveSims().firstOrNull()
        val subId = resolvedSim?.subscriptionId ?: -1
        val now = System.currentTimeMillis()

        val smsId = smsRepository.insertOutgoingSms(
            address = cleanAddress,
            body = cleanBody,
            timestamp = now,
            subscriptionId = subId,
            simSlot = resolvedSim?.slotNumber,
            simDisplayName = resolvedSim?.carrierName?.ifBlank { resolvedSim.displayName },
            type = Telephony.Sms.MESSAGE_TYPE_OUTBOX,
            initialStatus = if (requestDeliveryReport) Telephony.Sms.STATUS_PENDING else Telephony.Sms.STATUS_NONE
        )

        return@withContext try {
            val smsManager = simManager.getSmsManagerForSub(subId)
            val parts = smsManager.divideMessage(cleanBody)

            // Android 12+ requires FLAG_MUTABLE on explicit SMS status PendingIntents so Telephony can attach
            // delivery report PDU ("pdu", "format") and send errorCode extras.
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

            val requestBase = (((smsId.takeIf { it > 0 } ?: now) and 0x3FFF).toInt()) * 64

            fun createSentIntent(partIdx: Int): PendingIntent = PendingIntent.getBroadcast(
                context,
                requestBase + partIdx * 2,
                Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_SENT
                    putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                },
                pendingFlags
            )

            fun createDeliveredIntent(partIdx: Int): PendingIntent = PendingIntent.getBroadcast(
                context,
                requestBase + partIdx * 2 + 1,
                Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                    putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                },
                pendingFlags
            )

            if (parts.size <= 1) {
                smsManager.sendTextMessage(
                    cleanAddress,
                    null,
                    cleanBody,
                    createSentIntent(0),
                    if (requestDeliveryReport) createDeliveredIntent(0) else null
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                val deliveredIntents = if (requestDeliveryReport) {
                    ArrayList<PendingIntent>(parts.size)
                } else {
                    null
                }
                repeat(parts.size) { idx ->
                    sentIntents.add(createSentIntent(idx))
                    deliveredIntents?.add(createDeliveredIntent(idx))
                }
                smsManager.sendMultipartTextMessage(
                    cleanAddress,
                    null,
                    parts,
                    sentIntents,
                    deliveredIntents
                )
            }
            Result.success(smsId)
        } catch (e: Exception) {
            smsRepository.updateMessageTypeAndStatus(
                smsId = smsId,
                type = Telephony.Sms.MESSAGE_TYPE_FAILED,
                status = Telephony.Sms.STATUS_FAILED
            )
            Result.failure(e)
        }
    }
}
