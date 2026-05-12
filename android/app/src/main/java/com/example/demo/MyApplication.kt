package com.example.demo

import android.app.Application
import com.app.logger.AppLogger
import com.app.logger.crash.CrashHandler

class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Initialize AppLogger
        // Update the uploadUrl with your actual server IP/hostname
        AppLogger.init(
            context = this,
            appId = "hnh_app",
            uploadUrl = "http://YOUR_SERVER_IP:8080/api/v1/events/batch",
            apiKey = "test-key",
            phoneSalt = "test-salt"
        )

        // Register crash handler
        CrashHandler.init(this).register()
    }
}
