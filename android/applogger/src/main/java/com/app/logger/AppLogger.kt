package com.app.logger

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.app.logger.db.LogDatabase
import kotlinx.coroutines.launch
import java.io.PrintWriter
import java.io.StringWriter
import java.util.UUID

/**
 * Main logger class for tracking application events
 */
object AppLogger {
    private var initialized = false
    private var appId: String = ""
    private var uploadUrl: String = ""
    private var apiKey: String = ""
    private var phoneSalt: String = ""

    private var userPhoneHash: String = ""
    private var bizPhoneHash: String = ""
    private var userPhoneMasked: String = ""
    private var bizPhoneMasked: String = ""

    private var sessionId: String = ""
    private lateinit var context: Context

    // Device info cache
    private var deviceModel: String = ""
    private var osVersion: String = ""

    /**
     * Initialize AppLogger
     * @param context Application context
     * @param appId Application ID
     * @param uploadUrl Server URL for batch endpoint
     * @param apiKey API key for authentication
     * @param phoneSalt Salt for phone number hashing
     */
    @Synchronized
    fun init(
        context: Context,
        appId: String,
        uploadUrl: String,
        apiKey: String,
        phoneSalt: String
    ) {
        if (initialized) {
            return
        }

        this.context = context.applicationContext
        this.appId = appId
        this.uploadUrl = uploadUrl
        this.apiKey = apiKey
        this.phoneSalt = phoneSalt

        // Initialize database
        val database = LogDatabase.getInstance(this.context)
        LogQueue.initialize(database)

        // Generate session ID
        this.sessionId = UUID.randomUUID().toString()

        // Cache device info
        this.deviceModel = Build.MODEL
        this.osVersion = Build.VERSION.RELEASE

        // Setup lifecycle observer for background upload
        ProcessLifecycleOwner.get().lifecycleScope.launch {
            // Upload on app background
            LogUploader.scheduleUpload()
        }

        // Start periodic uploads
        LogUploader.startPeriodicUpload(this.context)

        initialized = true
    }

    /**
     * Set user phone number (will be hashed and masked)
     * @param phone User phone number
     */
    @Synchronized
    fun setUserPhone(phone: String) {
        if (!initialized) {
            android.util.Log.e("AppLogger", "AppLogger not initialized")
            return
        }
        userPhoneHash = PhoneUtils.hashPhone(phone, phoneSalt)
        userPhoneMasked = PhoneUtils.maskPhone(phone)
    }

    /**
     * Set business phone number (will be hashed and masked)
     * @param phone Business phone number
     */
    @Synchronized
    fun setBizPhone(phone: String) {
        if (!initialized) {
            android.util.Log.e("AppLogger", "AppLogger not initialized")
            return
        }
        bizPhoneHash = PhoneUtils.hashPhone(phone, phoneSalt)
        bizPhoneMasked = PhoneUtils.maskPhone(phone)
    }

    /**
     * Track a page view event
     * @param pageName Page name
     * @param eventName Event name (optional, defaults to pageName)
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackPage(pageName: String, eventName: String = pageName, traceId: String? = null) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "page_view",
                eventName = eventName,
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                pageName = pageName,
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (e: Exception) {
            android.util.Log.e("AppLogger", "Failed to track page", e)
        }
    }

    /**
     * Track a button click event
     * @param pageName Page name
     * @param elementName Element/button name
     * @param eventName Event name (optional)
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackClick(
        pageName: String,
        elementName: String,
        eventName: String = elementName,
        traceId: String? = null
    ) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "click",
                eventName = eventName,
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                pageName = pageName,
                elementName = elementName,
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (e: Exception) {
            android.util.Log.e("AppLogger", "Failed to track click", e)
        }
    }

    /**
     * Track an API request
     * @param apiUrl API URL
     * @param apiMethod HTTP method
     * @param requestBody Request body (optional)
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackApiRequest(
        apiUrl: String,
        apiMethod: String,
        requestBody: String = "",
        traceId: String? = null
    ) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "api_request",
                eventName = "$apiMethod $apiUrl",
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                apiUrl = apiUrl,
                apiMethod = apiMethod,
                requestBody = requestBody,
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (e: Exception) {
            android.util.Log.e("AppLogger", "Failed to track API request", e)
        }
    }

    /**
     * Track an API response
     * @param apiUrl API URL
     * @param httpCode HTTP status code
     * @param businessCode Business response code
     * @param costTimeMs Request duration in milliseconds
     * @param responseBody Response body (optional)
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackApiResponse(
        apiUrl: String,
        httpCode: Int,
        businessCode: String = "",
        costTimeMs: Long,
        responseBody: String = "",
        traceId: String? = null
    ) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "api_response",
                eventName = "$httpCode $apiUrl",
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                apiUrl = apiUrl,
                httpCode = httpCode.toLong(),
                businessCode = businessCode,
                costTimeMs = costTimeMs,
                responseBody = responseBody,
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (e: Exception) {
            android.util.Log.e("AppLogger", "Failed to track API response", e)
        }
    }

    /**
     * Track a business action
     * @param action Action name
     * @param params Additional parameters
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackBusiness(action: String, params: Map<String, Any>, traceId: String? = null) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "business",
                eventName = action,
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                requestBody = com.google.gson.Gson().toJson(params),
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (e: Exception) {
            android.util.Log.e("AppLogger", "Failed to track business action", e)
        }
    }

    /**
     * Track an exception
     * @param e Throwable exception
     * @param traceId Trace ID (optional, auto-generated if not provided)
     */
    fun trackException(e: Throwable, traceId: String? = null) {
        try {
            if (!initialized) return

            val event = LogEvent(
                appId = appId,
                eventType = "exception",
                eventName = e.javaClass.simpleName,
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = traceId ?: TraceContext.getCurrentTraceId(),
                errorMessage = e.message ?: "",
                stackTrace = getStackTrace(e),
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)
        } catch (ex: Exception) {
            android.util.Log.e("AppLogger", "Failed to track exception", ex)
        }
    }

    /**
     * Track a crash (uploads synchronously)
     * @param e Throwable exception
     */
    fun trackCrash(e: Throwable) {
        try {
            if (!initialized) return

            android.util.Log.e("AppLogger", "Tracking crash", e)

            val event = LogEvent(
                appId = appId,
                eventType = "crash",
                eventName = "CRASH: ${e.javaClass.simpleName}",
                userPhoneHash = userPhoneHash,
                bizPhoneHash = bizPhoneHash,
                userPhoneMasked = userPhoneMasked,
                bizPhoneMasked = bizPhoneMasked,
                sessionId = sessionId,
                traceId = TraceContext.getCurrentTraceId(),
                errorMessage = e.message ?: "",
                stackTrace = getStackTrace(e),
                deviceModel = deviceModel,
                osVersion = osVersion,
                networkType = getNetworkType()
            )

            LogQueue.enqueue(event)

            // Synchronous upload for crash (2 second timeout)
            kotlinx.coroutines.runBlocking {
                LogUploader.uploadNow(2000)
            }
        } catch (ex: Exception) {
            android.util.Log.e("AppLogger", "Failed to track crash", ex)
        }
    }

    /**
     * Get current network type
     * @return Network type string
     */
    private fun getNetworkType(): String {
        try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = connectivityManager.activeNetwork ?: return "unknown"
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return "unknown"

            return when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "unknown"
            }
        } catch (e: Exception) {
            return "unknown"
        }
    }

    /**
     * Get stack trace from throwable
     * @param e Throwable
     * @return Stack trace string
     */
    private fun getStackTrace(e: Throwable): String {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        e.printStackTrace(pw)
        return sw.toString()
    }

    /**
     * Get upload URL (for LogUploader)
     */
    internal fun getUploadUrl(): String = uploadUrl

    /**
     * Get API key (for LogUploader)
     */
    internal fun getApiKey(): String = apiKey

    /**
     * Get app ID (for LogUploader)
     */
    internal fun getAppId(): String = appId
}
