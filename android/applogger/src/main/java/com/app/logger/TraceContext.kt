package com.app.logger

import java.util.UUID
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages trace ID generation and lifecycle for tracking user flows
 */
object TraceContext {
    // ThreadLocal to store current trace ID
    private val currentTraceId = ThreadLocal<String>()

    /**
     * Generates a new trace ID
     * Format: scene_YYYYMMDD_HHMMSS_random
     * Example: login_20260512_102030_a8f3b4e7
     * @param scene Scene name (e.g., "login", "payment", "auto")
     * @return Generated trace ID
     */
    @Synchronized
    fun generateTraceId(scene: String): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val random = UUID.randomUUID().toString().take(8)
        return "${scene}_${timestamp}_${random}"
    }

    /**
     * Starts a new trace with the given scene name
     * @param scene Scene name for this trace
     * @return The generated trace ID
     */
    fun startTrace(scene: String): String {
        val traceId = generateTraceId(scene)
        currentTraceId.set(traceId)
        return traceId
    }

    /**
     * Ends the current trace
     */
    fun endTrace() {
        currentTraceId.remove()
    }

    /**
     * Gets the current trace ID
     * @return Current trace ID, or generates auto trace ID if none exists
     */
    fun getCurrentTraceId(): String {
        var traceId = currentTraceId.get()
        if (traceId == null) {
            traceId = generateTraceId("auto")
            currentTraceId.set(traceId)
        }
        return traceId
    }

    /**
     * Manually sets a trace ID (useful for cross-component tracking)
     * @param traceId The trace ID to set
     */
    fun setTraceId(traceId: String) {
        currentTraceId.set(traceId)
    }

    /**
     * Clears the current trace ID without ending the trace
     */
    fun clearTrace() {
        currentTraceId.remove()
    }
}
