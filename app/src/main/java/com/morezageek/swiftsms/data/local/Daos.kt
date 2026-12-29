package com.morezageek.swiftsms.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FilterRuleDao {
    @Query("SELECT * FROM filter_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<FilterRuleEntity>>

    @Query("SELECT * FROM filter_rules ORDER BY createdAt DESC")
    suspend fun getAll(): List<FilterRuleEntity>

    @Query("SELECT * FROM filter_rules WHERE category = :category ORDER BY createdAt DESC")
    fun observeByCategory(category: FilterCategory): Flow<List<FilterRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: FilterRuleEntity): Long

    @Delete
    suspend fun delete(rule: FilterRuleEntity)

    @Query("DELETE FROM filter_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MessageSimMetaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(meta: MessageSimMetaEntity): Long

    @Query("SELECT * FROM message_sim_meta WHERE smsId = :smsId LIMIT 1")
    suspend fun findBySmsId(smsId: Long): MessageSimMetaEntity?

    @Query(
        "SELECT * FROM message_sim_meta " +
            "WHERE normalizedAddress = :normalizedAddress " +
            "AND ABS(timestamp - :timestamp) <= 15000 " +
            "ORDER BY ABS(timestamp - :timestamp) ASC LIMIT 1"
    )
    suspend fun findNearest(normalizedAddress: String, timestamp: Long): MessageSimMetaEntity?

    @Query("SELECT * FROM message_sim_meta ORDER BY timestamp DESC LIMIT 2000")
    suspend fun getRecent(): List<MessageSimMetaEntity>
}

@Dao
interface CachedConversationDao {
    @Query("SELECT * FROM cached_conversations ORDER BY timestamp DESC")
    suspend fun getAll(): List<CachedConversationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedConversationEntity>)

    @Query("DELETE FROM cached_conversations")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<CachedConversationEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}
