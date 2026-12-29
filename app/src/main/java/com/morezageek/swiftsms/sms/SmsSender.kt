package com.morezageek.swiftsms.sms

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
     * Returns Result containing the saved message row ID (or -1L if not default SMS app).
     */
    suspend fun sendSms(
        address: String,
        body: String,
        sim: SimInfo?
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
            type = Telephony.Sms.MESSAGE_TYPE_OUTBOX
        )

        return@withContext try {
            val smsManager = simManager.getSmsManagerForSub(subId)
            val parts = smsManager.divideMessage(cleanBody)

            val requestBase = ((smsId.takeIf { it > 0 } ?: now) and 0x7FFF).toInt()
            val sentIntent = PendingIntent.getBroadcast(
                context,
                requestBase * 2,
                Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_SENT
                    putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val deliveredIntent = PendingIntent.getBroadcast(
                context,
                requestBase * 2 + 1,
                Intent(context, SmsStatusReceiver::class.java).apply {
                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED
                    putExtra(SmsStatusReceiver.EXTRA_SMS_ID, smsId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (parts.size <= 1) {
                smsManager.sendTextMessage(
                    cleanAddress,
                    null,
                    cleanBody,
                    sentIntent,
                    deliveredIntent
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                val deliveredIntents = ArrayList<PendingIntent>(parts.size)
                repeat(parts.size) { idx ->
                    // Track final part status on the stored SMS row
                    sentIntents.add(if (idx == parts.lastIndex) sentIntent else sentIntent)
                    deliveredIntents.add(deliveredIntent)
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
