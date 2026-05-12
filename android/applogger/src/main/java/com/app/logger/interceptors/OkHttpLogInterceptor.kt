package com.app.logger.interceptors

import com.app.logger.AppLogger
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.IOException

/**
 * OkHttp interceptor for automatic API logging
 * Captures request/response details without affecting the actual request
 */
class OkHttpLogInterceptor : Interceptor {

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request: Request = chain.request()

        // Skip logging for our own upload endpoint to avoid infinite loops
        if (isUploadEndpoint(request.url.toString())) {
            return chain.proceed(request)
        }

        val startTime = System.currentTimeMillis()
        var requestBody = ""

        // Try to capture request body
        try {
            val buffer = Buffer()
            request.body?.writeTo(buffer)
            requestBody = buffer.readUtf8()
        } catch (e: Exception) {
            // Request body might not be readable, or not present
            requestBody = ""
        }

        // Track API request
        try {
            AppLogger.trackApiRequest(
                apiUrl = request.url.toString(),
                apiMethod = request.method,
                requestBody = requestBody.take(1000), // Limit to 1000 chars
                traceId = null // Use current trace from context
            )
        } catch (e: Exception) {
            // Never fail the actual request due to logging errors
        }

        // Execute the actual request
        val response: Response
        try {
            response = chain.proceed(request)
        } catch (e: Exception) {
            // Track network error
            try {
                AppLogger.trackException(e)
            } catch (ex: Exception) {
                // Ignore
            }
            throw e
        }

        val endTime = System.currentTimeMillis()
        val costTimeMs = endTime - startTime

        // Try to capture response body (limited)
        var responseBody = ""
        try {
            if (response.body != null) {
                val source = response.body!!.source()
                source.request(Long.MAX_VALUE)
                responseBody = source.buffer.clone().readUtf8().take(1000) // Limit to 1000 chars
            }
        } catch (e: Exception) {
            // Response body might not be readable
            responseBody = ""
        }

        // Track API response
        try {
            AppLogger.trackApiResponse(
                apiUrl = request.url.toString(),
                httpCode = response.code,
                businessCode = "", // Could be extracted from response headers/body if needed
                costTimeMs = costTimeMs,
                responseBody = responseBody,
                traceId = null // Use current trace from context
            )
        } catch (e: Exception) {
            // Never fail the actual response due to logging errors
        }

        return response
    }

    /**
     * Check if this is our own upload endpoint
     * @param url URL to check
     * @return true if this is the upload endpoint
     */
    private fun isUploadEndpoint(url: String): Boolean {
        return url.contains("/api/v1/events/batch")
    }
}
