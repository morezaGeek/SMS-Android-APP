package com.morezageek.swiftsms.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class AppTypeConverters {
    @TypeConverter
    fun fromFilterCategory(value: FilterCategory): String = value.name

    @TypeConverter
    fun toFilterCategory(value: String): FilterCategory =
        runCatching { FilterCategory.valueOf(value) }.getOrDefault(FilterCategory.SPAM)

    @TypeConverter
    fun fromMatchType(value: FilterMatchType): String = value.name

    @TypeConverter
    fun toMatchType(value: String): FilterMatchType =
        runCatching { FilterMatchType.valueOf(value) }.getOrDefault(FilterMatchType.PREFIX)
}

@Database(
    entities = [
        FilterRuleEntity::class,
        MessageSimMetaEntity::class,
        CachedConversationEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(AppTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun filterRuleDao(): FilterRuleDao
    abstract fun messageSimMetaDao(): MessageSimMetaDao
    abstract fun cachedConversationDao(): CachedConversationDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_conversations` (
                        `threadId` INTEGER NOT NULL,
                        `address` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `lastMessage` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `unreadCount` INTEGER NOT NULL,
                        `messageCount` INTEGER NOT NULL,
                        `lastSimSlot` INTEGER,
                        `lastSimDisplayName` TEXT,
                        `lastIsIncoming` INTEGER NOT NULL,
                        PRIMARY KEY(`threadId`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "swiftsms.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
