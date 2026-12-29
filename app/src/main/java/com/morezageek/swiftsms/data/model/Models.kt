package com.morezageek.swiftsms.data.model

import androidx.compose.runtime.Immutable
import com.morezageek.swiftsms.data.local.FilterCategory

enum class ConversationCategory {
    INBOX,
    SPAM,
    BLOCKED
}

@Immutable
data class SimInfo(
    val subscriptionId: Int,
    val slotNumber: Int, // 1-based (SIM 1, SIM 2)
    val displayName: String,
    val carrierName: String,
    val phoneNumber: String = "",
    val iconTint: Int = 0
) {
    fun shortLabel(isPersian: Boolean): String {
        val base = if (isPersian) "سیم $slotNumber" else "SIM $slotNumber"
        val carrier = carrierName.ifBlank { displayName }.trim()
        return if (carrier.isNotBlank() && !carrier.equals("SIM $slotNumber", ignoreCase = true)) {
            "$base ($carrier)"
        } else {
            base
        }
    }

    fun badgeLabel(isPersian: Boolean): String {
        return if (isPersian) "سیم $slotNumber" else "SIM $slotNumber"
    }
}

@Immutable
data class SmsMessageItem(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestamp: Long,
    val isIncoming: Boolean,
    val isRead: Boolean,
    val type: Int,
    val status: Int,
    val subscriptionId: Int,
    val simSlot: Int?, // 1 or 2 when known
    val simDisplayName: String?
)

@Immutable
data class ConversationItem(
    val threadId: Long,
    val address: String,
    val displayName: String,
    val lastMessage: String,
    val timestamp: Long,
    val unreadCount: Int,
    val messageCount: Int,
    val lastSimSlot: Int?,
    val lastSimDisplayName: String?,
    val lastIsIncoming: Boolean,
    val category: ConversationCategory,
    val matchedRuleId: Long? = null,
    val matchedRulePattern: String? = null
)

@Immutable
data class ContactSuggestion(
    val name: String,
    val phoneNumber: String
)

@Immutable
data class SearchMessageResult(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val displayName: String,
    val body: String,
    val timestamp: Long,
    val isIncoming: Boolean,
    val simSlot: Int?,
    val simDisplayName: String?,
    val category: ConversationCategory
)

fun FilterCategory.toConversationCategory(): ConversationCategory = when (this) {
    FilterCategory.SPAM -> ConversationCategory.SPAM
    FilterCategory.BLOCKED -> ConversationCategory.BLOCKED
}
