package com.app.logger.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity for storing logs in local database
 */
@Entity(tableName = "logs")
data class LogEntity(
    @PrimaryKey
    val eventId: String,
    val jsonPayload: String,
    val createdAt: Long,
    val uploaded: Boolean = false
)
