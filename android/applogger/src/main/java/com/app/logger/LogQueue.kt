package com.app.logger

import com.app.logger.db.LogDao
import com.app.logger.db.LogDatabase
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages the log queue for local persistence and upload
 */
object LogQueue {
    private var logDao: LogDao? = null
    private val gson = Gson()
    private val scope = CoroutineScope(Dispatchers.IO)

    /**
     * Initialize the log queue
     * @param database LogDatabase instance
     */
    fun initialize(database: LogDatabase) {
        logDao = database.logDao()
    }

    /**
     * Enqueue a log event for storage and later upload
     * @param event LogEvent to enqueue
     */
    fun enqueue(event: LogEvent) {
        try {
            val dao = logDao ?: run {
                android.util.Log.e("LogQueue", "LogQueue not initialized")
                return
            }

            scope.launch {
                try {
                    val jsonPayload = gson.toJson(event)
                    val timestamp = parseTimestamp(event.createdAt)

                    val entity = com.app.logger.db.LogEntity(
                        eventId = event.eventId,
                        jsonPayload = jsonPayload,
                        createdAt = timestamp,
                        uploaded = false
                    )

                    dao.insert(entity)
                    android.util.Log.d("LogQueue", "Enqueued log: ${event.eventId}")

                    // Trigger upload if queue reaches threshold
                    val pendingCount = dao.getPendingCount()
                    if (pendingCount >= 10) {
                        LogUploader.scheduleUpload()
                    }
                } catch (e: Exception) {
                    android.util.Log.e("LogQueue", "Failed to enqueue log", e)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("LogQueue", "Failed to enqueue log", e)
        }
    }

    /**
     * Get pending logs from the database
     * @param limit Maximum number of logs to retrieve
     * @return List of LogEvent objects
     */
    suspend fun getPendingLogs(limit: Int = 10): List<LogEvent> {
        val dao = logDao ?: return emptyList()

        return try {
            val entities = dao.getPendingLogs(limit)
            entities.mapNotNull { entity ->
                try {
                    gson.fromJson(entity.jsonPayload, LogEvent::class.java)
                } catch (e: Exception) {
                    android.util.Log.e("LogQueue", "Failed to parse log: ${entity.eventId}", e)
                    null
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("LogQueue", "Failed to get pending logs", e)
            emptyList()
        }
    }

    /**
     * Mark logs as uploaded
     * @param ids List of event IDs to mark as uploaded
     */
    suspend fun markUploaded(ids: List<String>) {
        val dao = logDao ?: return

        try {
            dao.markUploaded(ids)
            android.util.Log.d("LogQueue", "Marked ${ids.size} logs as uploaded")
        } catch (e: Exception) {
            android.util.Log.e("LogQueue", "Failed to mark logs as uploaded", e)
        }
    }

    /**
     * Delete all uploaded logs from the database
     */
    suspend fun cleanup() {
        val dao = logDao ?: return

        try {
            dao.deleteUploaded()
            android.util.Log.d("LogQueue", "Cleaned up uploaded logs")
        } catch (e: Exception) {
            android.util.Log.e("LogQueue", "Failed to cleanup logs", e)
        }
    }

    /**
     * Get the count of pending logs
     * @return Number of logs pending upload
     */
    suspend fun getPendingCount(): Int {
        val dao = logDao ?: return 0

        return try {
            dao.getPendingCount()
        } catch (e: Exception) {
            android.util.Log.e("LogQueue", "Failed to get pending count", e)
            0
        }
    }

    /**
     * Parse timestamp string to milliseconds since epoch
     * @param timestamp ISO 8601 timestamp string
     * @return Milliseconds since epoch
     */
    private fun parseTimestamp(timestamp: String): Long {
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                .parse(timestamp)?.time ?: System.currentTimeMillis()
        } catch (e: Exception) {
            System.currentTimeMillis()
        }
    }
}
