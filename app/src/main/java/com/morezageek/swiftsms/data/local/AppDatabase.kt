package com.morezageek.swiftsms.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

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
    entities = [FilterRuleEntity::class, MessageSimMetaEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(AppTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun filterRuleDao(): FilterRuleDao
    abstract fun messageSimMetaDao(): MessageSimMetaDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "swiftsms.db"
                ).build().also { instance = it }
            }
        }
    }
}
