package com.example.demo

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.app.logger.AppLogger
import com.app.logger.TraceContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvLogOutput: TextView
    private val logOutput = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupListeners()

        // Track page view automatically
        AppLogger.trackPage("MainActivity", "main_activity_open")
        addLog("✓ Tracked page view: MainActivity")
    }

    private fun initViews() {
        tvLogOutput = findViewById(R.id.tvLogOutput)
    }

    private fun setupListeners() {
        // Set User Phone
        findViewById<Button>(R.id.btnSetUserPhone).setOnClickListener {
            val phone = findViewById<com.google.android.material.textfield.TextInputEditText>(
                R.id.etUserPhone
            ).text.toString()
            AppLogger.setUserPhone(phone)
            addLog("✓ Set user phone: $phone")
            addLog("  Hash: ${phone.take(3)}...${phone.takeLast(3)}")
            addLog("  Masked: ${phone.substring(0, 3)}****${phone.substring(7)}")
        }

        // Track Page Visit
        findViewById<Button>(R.id.btnTrackPage).setOnClickListener {
            val pageName = "DemoPage_${System.currentTimeMillis() % 1000}"
            AppLogger.trackPage(pageName)
            addLog("✓ Tracked page view: $pageName")
        }

        // Track Button Click
        findViewById<Button>(R.id.btnTrackClick).setOnClickListener {
            AppLogger.trackClick("MainActivity", "demo_button", "demo_click")
            addLog("✓ Tracked button click: demo_button")
        }

        // Start Manual Trace
        findViewById<Button>(R.id.btnStartTrace).setOnClickListener {
            val traceId = TraceContext.startTrace("demo_flow")
            addLog("✓ Started trace: $traceId")
            addLog("  All events will use this traceId until ended")
        }

        // End Manual Trace
        findViewById<Button>(R.id.btnEndTrace).setOnClickListener {
            TraceContext.endTrace()
            addLog("✓ Ended manual trace")
            addLog("  Future events will use auto-generated traceId")
        }

        // Make API Call
        findViewById<Button>(R.id.btnMakeApiCall).setOnClickListener {
            makeApiCall()
        }

        // Track Business Action
        findViewById<Button>(R.id.btnTrackBusiness).setOnClickListener {
            AppLogger.trackBusiness(
                action = "demo_action",
                params = mapOf(
                    "user_id" to "12345",
                    "action_type" to "demo",
                    "timestamp" to System.currentTimeMillis(),
                    "metadata" to mapOf("source" to "demo_app")
                )
            )
            addLog("✓ Tracked business action: demo_action")
        }

        // Throw Exception (Safe - will be caught)
        findViewById<Button>(R.id.btnThrowException).setOnClickListener {
            try {
                throw Exception("Demo exception from MainActivity")
            } catch (e: Exception) {
                AppLogger.trackException(e)
                addLog("✓ Caught and tracked exception: ${e.message}")
            }
        }

        // Trigger Crash (Unsafe - will crash the app)
        findViewById<Button>(R.id.btnTriggerCrash).setOnClickListener {
            addLog("⚠ About to trigger crash...")
            addLog("  Crash will be logged before app exits")
            Toast.makeText(this, "App will crash in 1 second...", Toast.LENGTH_SHORT).show()

            tvLogOutput.postDelayed({
                throw RuntimeException("Demo crash from MainActivity")
            }, 1000)
        }
    }

    private fun makeApiCall() {
        addLog("→ Making API call to JSONPlaceholder...")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val startTime = System.currentTimeMillis()

                val client = OkHttpClient.Builder()
                    .addInterceptor(com.app.logger.interceptors.OkHttpLogInterceptor())
                    .build()

                val request = Request.Builder()
                    .url("https://jsonplaceholder.typicode.com/posts/1")
                    .build()

                val response = client.newCall(request).execute()

                val costTimeMs = System.currentTimeMillis() - startTime
                val responseBody = response.body?.string() ?: ""

                withContext(Dispatchers.Main) {
                    addLog("✓ API call completed:")
                    addLog("  URL: ${response.request.url}")
                    addLog("  Status: ${response.code}")
                    addLog("  Time: ${costTimeMs}ms")
                    addLog("  Response length: ${responseBody.length} chars")
                    addLog("  (API call was auto-logged via interceptor)")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    addLog("✗ API call failed: ${e.message}")
                    AppLogger.trackException(e)
                }
            }
        }
    }

    private fun addLog(message: String) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logOutput.append("[$timestamp] $message\n")
        tvLogOutput.text = logOutput

        // Scroll to bottom
        tvLogOutput.post {
            tvLogOutput.scrollY = tvLogOutput.height
        }
    }
}
