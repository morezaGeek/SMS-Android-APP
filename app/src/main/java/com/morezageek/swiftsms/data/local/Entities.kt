package com.morezageek.swiftsms.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class FilterCategory {
    SPAM,
    BLOCKED
}

enum class FilterMatchType {
    PREFIX,   // سرشماره / پیش‌شماره (e.g. 982000, 5000, 1000)
    EXACT,    // شماره یا فرستنده دقیق
    CONTAINS  // شامل عبارت در شماره/نام فرستنده
}

@Entity(tableName = "filter_rules")
data class FilterRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val pattern: String,
    val matchType: FilterMatchType = FilterMatchType.PREFIX,
    val category: FilterCategory,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "message_sim_meta")
data class MessageSimMetaEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val smsId: Long = -1L,
    val normalizedAddress: String,
    val timestamp: Long,
    val subscriptionId: Int,
    val simSlot: Int, // 1 or 2
    val simDisplayName: String
)
