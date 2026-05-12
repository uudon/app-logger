package com.app.logger.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Room database for storing logs locally
 */
@Database(entities = [LogEntity::class], version = 1)
abstract class LogDatabase : RoomDatabase() {
    /**
     * Get the Log DAO
     */
    abstract fun logDao(): LogDao

    companion object {
        @Volatile
        private var INSTANCE: LogDatabase? = null

        /**
         * Get or create the database instance
         * @param context Application context
         * @return LogDatabase instance
         */
        fun getInstance(context: Context): LogDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    LogDatabase::class.java,
                    "app_logger_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
