package com.app.logger.crash

import android.content.Context
import android.os.Process
import com.app.logger.AppLogger
import java.lang.Thread.UncaughtExceptionHandler
import kotlin.system.exitProcess

/**
 * Custom uncaught exception handler for crash logging
 * Captures crashes and uploads logs synchronously before app exits
 */
class CrashHandler private constructor(
    private val context: Context
) : UncaughtExceptionHandler {

    private var defaultHandler: UncaughtExceptionHandler? = null

    /**
     * Initialize the crash handler
     * @param context Application context
     * @return CrashHandler instance
     */
    companion object {
        @Volatile
        private var instance: CrashHandler? = null

        fun init(context: Context): CrashHandler {
            return instance ?: synchronized(this) {
                instance ?: CrashHandler(context.applicationContext).also { instance = it }
            }
        }

        fun getInstance(): CrashHandler? {
            return instance
        }
    }

    /**
     * Register this crash handler as the default uncaught exception handler
     */
    fun register(): CrashHandler {
        // Get the default handler
        defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

        // Set this as the default handler
        Thread.setDefaultUncaughtExceptionHandler(this)

        android.util.Log.d("CrashHandler", "Crash handler registered")
        return this
    }

    /**
     * Unregister this crash handler and restore the default handler
     */
    fun unregister() {
        if (defaultHandler != null) {
            Thread.setDefaultUncaughtExceptionHandler(defaultHandler)
            android.util.Log.d("CrashHandler", "Crash handler unregistered")
        }
    }

    /**
     * Called when an uncaught exception occurs
     * @param thread The thread that crashed
     * @param throwable The exception that caused the crash
     */
    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        android.util.Log.e("CrashHandler", "Uncaught exception in thread: ${thread.name}", throwable)

        // Track the crash (this will attempt to upload logs)
        try {
            AppLogger.trackCrash(throwable)
        } catch (e: Exception) {
            android.util.Log.e("CrashHandler", "Failed to track crash", e)
        }

        // Give some time for the upload to complete
        try {
            Thread.sleep(1000)
        } catch (e: InterruptedException) {
            android.util.Log.e("CrashHandler", "Sleep interrupted", e)
        }

        // Call the default handler to show the crash dialog and kill the app
        defaultHandler?.uncaughtException(thread, throwable) ?: run {
            // If no default handler, manually kill the process
            Process.killProcess(Process.myPid())
            exitProcess(1)
        }
    }
}
