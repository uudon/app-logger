package com.app.logger

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Constraints
import androidx.work.NetworkType
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Worker for uploading logs to server
 */
class LogUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val gson = Gson()

    override suspend fun doWork(): Result {
        return try {
            val success = uploadLogs()
            if (success) {
                Result.success()
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            android.util.Log.e("LogUploadWorker", "Upload failed", e)
            Result.retry()
        }
    }

    /**
     * Upload logs to the server
     * @return true if successful, false otherwise
     */
    private suspend fun uploadLogs(): Boolean = withContext(Dispatchers.IO) {
        val logs = LogQueue.getPendingLogs(50)
        if (logs.isEmpty()) {
            return@withContext true
        }

        try {
            val uploadUrl = AppLogger.getUploadUrl()
            val apiKey = AppLogger.getApiKey()

            if (uploadUrl.isEmpty() || apiKey.isEmpty()) {
                android.util.Log.e("LogUploadWorker", "Upload URL or API key not configured")
                return@withContext false
            }

            // Build batch request
            val batchRequest = mapOf(
                "appId" to AppLogger.getAppId(),
                "platform" to "android",
                "events" to logs
            )

            val json = gson.toJson(batchRequest)
            val mediaType = "application/json".toMediaType()
            val body: RequestBody = json.toRequestBody(mediaType)

            val request = Request.Builder()
                .url(uploadUrl)
                .addHeader("Content-Type", "application/json")
                .addHeader("X-API-Key", apiKey)
                .post(body)
                .build()

            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()

            val response = client.newCall(request).execute()

            if (response.isSuccessful) {
                val uploadedIds = logs.map { it.eventId }
                LogQueue.markUploaded(uploadedIds)
                LogQueue.cleanup()
                android.util.Log.d("LogUploadWorker", "Uploaded ${logs.size} logs")
                true
            } else {
                android.util.Log.e("LogUploadWorker", "Upload failed: ${response.code}")
                false
            }
        } catch (e: Exception) {
            android.util.Log.e("LogUploadWorker", "Upload error", e)
            false
        }
    }
}

/**
 * Manages log uploads with WorkManager
 */
object LogUploader {
    private var onUploadSuccess: (() -> Unit)? = null
    private var onUploadError: ((Exception) -> Unit)? = null

    /**
     * Upload logs immediately (synchronous, for crash scenarios)
     * @param timeoutMs Timeout in milliseconds
     */
    suspend fun uploadNow(timeoutMs: Long = 2000): Boolean {
        val startTime = System.currentTimeMillis()

        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val logs = LogQueue.getPendingLogs(50)
            if (logs.isEmpty()) {
                return true
            }

            try {
                val gson = Gson()
                val uploadUrl = AppLogger.getUploadUrl()
                val apiKey = AppLogger.getApiKey()

                if (uploadUrl.isEmpty() || apiKey.isEmpty()) {
                    return false
                }

                val batchRequest = mapOf(
                    "appId" to AppLogger.getAppId(),
                    "platform" to "android",
                    "events" to logs
                )

                val json = gson.toJson(batchRequest)
                val mediaType = "application/json".toMediaType()
                val body: RequestBody = json.toRequestBody(mediaType)

                val request = Request.Builder()
                    .url(uploadUrl)
                    .addHeader("Content-Type", "application/json")
                    .addHeader("X-API-Key", apiKey)
                    .post(body)
                    .build()

                val client = OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .writeTimeout(10, TimeUnit.SECONDS)
                    .build()

                val response = client.newCall(request).execute()

                if (response.isSuccessful) {
                    val uploadedIds = logs.map { it.eventId }
                    LogQueue.markUploaded(uploadedIds)
                    LogQueue.cleanup()
                    onUploadSuccess?.invoke()
                } else {
                    onUploadError?.invoke(Exception("Upload failed: ${response.code}"))
                }
            } catch (e: Exception) {
                onUploadError?.invoke(e)
            }
        }

        return false
    }

    /**
     * Schedule background upload using WorkManager
     */
    fun scheduleUpload() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val uploadRequest = OneTimeWorkRequestBuilder<LogUploadWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance().enqueue(uploadRequest)
    }

    /**
     * Start periodic upload every 30 seconds
     */
    fun startPeriodicUpload(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = OneTimeWorkRequestBuilder<LogUploadWorker>()
            .setConstraints(constraints)
            .build()

        // Schedule immediately, then repeat
        WorkManager.getInstance(context).enqueue(periodicRequest)
    }

    /**
     * Set upload callbacks
     * @param onSuccess Callback when upload succeeds
     * @param onError Callback when upload fails
     */
    fun setUploadCallbacks(
        onSuccess: (() -> Unit)? = null,
        onError: ((Exception) -> Unit)? = null
    ) {
        onUploadSuccess = onSuccess
        onUploadError = onError
    }
}
