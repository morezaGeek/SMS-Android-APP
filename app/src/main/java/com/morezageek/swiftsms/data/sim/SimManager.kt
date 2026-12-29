package com.morezageek.swiftsms.data.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.morezageek.swiftsms.data.model.SimInfo

class SimManager(private val context: Context) {

    @SuppressLint("MissingPermission")
    fun getActiveSims(): List<SimInfo> {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPhoneState) {
            return fallbackDefaultSim()
        }

        return try {
            val subscriptionManager =
                context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
                    ?: return fallbackDefaultSim()

            val activeList: List<SubscriptionInfo> =
                subscriptionManager.activeSubscriptionInfoList.orEmpty()

            if (activeList.isEmpty()) {
                fallbackDefaultSim()
            } else {
                activeList
                    .sortedBy { it.simSlotIndex }
                    .map { info ->
                        val phoneNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            runCatching { subscriptionManager.getPhoneNumber(info.subscriptionId) }
                                .getOrDefault("")
                        } else {
                            @Suppress("DEPRECATION")
                            info.number.orEmpty()
                        }
                        SimInfo(
                            subscriptionId = info.subscriptionId,
                            slotNumber = (info.simSlotIndex + 1).coerceAtLeast(1),
                            displayName = info.displayName?.toString().orEmpty(),
                            carrierName = info.carrierName?.toString().orEmpty(),
                            phoneNumber = phoneNumber,
                            iconTint = info.iconTint
                        )
                    }
            }
        } catch (_: SecurityException) {
            fallbackDefaultSim()
        } catch (_: Exception) {
            fallbackDefaultSim()
        }
    }

    private fun fallbackDefaultSim(): List<SimInfo> {
        val defaultSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        return listOf(
            SimInfo(
                subscriptionId = defaultSubId,
                slotNumber = 1,
                displayName = "SIM 1",
                carrierName = ""
            )
        )
    }

    fun getSimBySubscriptionId(subscriptionId: Int, cachedSims: List<SimInfo> = getActiveSims()): SimInfo? {
        if (subscriptionId < 0) return null
        return cachedSims.firstOrNull { it.subscriptionId == subscriptionId }
    }

    fun getSimBySlot(slotNumber: Int, cachedSims: List<SimInfo> = getActiveSims()): SimInfo? {
        return cachedSims.firstOrNull { it.slotNumber == slotNumber }
    }

    /**
     * Extracts subscription ID and 1-based SIM slot from an incoming SMS broadcast Intent,
     * supporting AOSP, Samsung, Xiaomi/MIUI, and MediaTek extras.
     */
    fun extractIncomingSim(intent: Intent): Pair<Int, SimInfo?> {
        val extras = intent.extras
        val sims = getActiveSims()

        val subIdCandidates = listOf(
            extras?.getInt(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1) ?: -1,
            extras?.getInt("subscription", -1) ?: -1,
            extras?.getInt("android.telephony.extra.SUBSCRIPTION_INDEX", -1) ?: -1,
            extras?.getInt("sub_id", -1) ?: -1,
            extras?.getInt("simId", -1) ?: -1
        )

        val resolvedSubId = subIdCandidates.firstOrNull { it >= 0 }
            ?: SubscriptionManager.getDefaultSmsSubscriptionId()

        val matchedBySub = getSimBySubscriptionId(resolvedSubId, sims)
        if (matchedBySub != null) {
            return resolvedSubId to matchedBySub
        }

        val slotCandidates = listOf(
            extras?.getInt("slot", -1) ?: -1,
            extras?.getInt("phone", -1) ?: -1,
            extras?.getInt("simSlot", -1) ?: -1,
            extras?.getInt(SubscriptionManager.EXTRA_SLOT_INDEX, -1) ?: -1
        )
        val slotZeroBased = slotCandidates.firstOrNull { it in 0..1 }
        if (slotZeroBased != null) {
            val matchedBySlot = getSimBySlot(slotZeroBased + 1, sims)
            if (matchedBySlot != null) {
                return matchedBySlot.subscriptionId to matchedBySlot
            }
            return resolvedSubId to SimInfo(
                subscriptionId = resolvedSubId,
                slotNumber = slotZeroBased + 1,
                displayName = "SIM ${slotZeroBased + 1}",
                carrierName = ""
            )
        }

        return resolvedSubId to sims.firstOrNull()
    }

    fun getSmsManagerForSub(subscriptionId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subscriptionId >= 0) {
                base.createForSubscriptionId(subscriptionId)
            } else {
                base
            }
        } else {
            @Suppress("DEPRECATION")
            if (subscriptionId >= 0) {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                SmsManager.getDefault()
            }
        }
    }
}
