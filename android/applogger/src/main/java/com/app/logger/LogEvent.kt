package com.app.logger

import java.util.UUID

/**
 * Represents a single application event log
 */
data class LogEvent(
    val eventId: String = UUID.randomUUID().toString(),
    val appId: String,
    val platform: String = "android",
    val appVersion: String = "",
    val eventType: String,
    val eventName: String,
    val userPhoneHash: String = "",
    val bizPhoneHash: String = "",
    val userPhoneMasked: String = "",
    val bizPhoneMasked: String = "",
    val sessionId: String,
    val traceId: String,
    val pageName: String = "",
    val elementName: String = "",
    val apiUrl: String = "",
    val apiMethod: String = "",
    val httpCode: Int = 0,
    val businessCode: String = "",
    val costTimeMs: Long = 0,
    val requestBody: String = "",
    val responseBody: String = "",
    val errorMessage: String = "",
    val stackTrace: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val networkType: String = "",
    val createdAt: String = getCurrentTimestamp()
) {
    companion object {
        /**
         * Get current timestamp in ISO 8601 format
         */
        fun getCurrentTimestamp(): String {
            return java.time.Instant.now().toString()
        }
    }
}
