package com.app.logger.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * Room DAO for log database operations
 */
@Dao
interface LogDao {
    /**
     * Get pending logs that haven't been uploaded yet
     * @param limit Maximum number of logs to retrieve
     * @return List of pending log entities
     */
    @Query("SELECT * FROM logs WHERE uploaded = 0 ORDER BY createdAt LIMIT :limit")
    suspend fun getPendingLogs(limit: Int = 10): List<LogEntity>

    /**
     * Insert a new log into the database
     * @param log Log entity to insert
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: LogEntity)

    /**
     * Mark logs as uploaded
     * @param ids List of event IDs to mark as uploaded
     */
    @Query("UPDATE logs SET uploaded = 1 WHERE eventId IN (:ids)")
    suspend fun markUploaded(ids: List<String>)

    /**
     * Delete all uploaded logs
     */
    @Query("DELETE FROM logs WHERE uploaded = 1")
    suspend fun deleteUploaded()

    /**
     * Get count of pending logs
     * @return Number of logs pending upload
     */
    @Query("SELECT COUNT(*) FROM logs WHERE uploaded = 0")
    suspend fun getPendingCount(): Int

    /**
     * Delete all logs (useful for testing or cleanup)
     */
    @Query("DELETE FROM logs")
    suspend fun deleteAll()
}
