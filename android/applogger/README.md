# App Logger Android Library

Android library for tracking application events and uploading them to the App Logger server.

## Integration

### 1. Add the library module to your project

```gradle
// In your settings.gradle
include ':applogger'
```

```gradle
// In your app's build.gradle
dependencies {
    implementation project(':applogger')

    // Required dependencies
    implementation 'com.squareup.okhttp3:okhttp:4.12.0'
    implementation 'com.google.code.gson:gson:2.10.1'
    implementation 'androidx.room:room-runtime:2.6.1'
    implementation 'androidx.room:room-ktx:2.6.1'
    implementation 'androidx.work:work-runtime-ktx:2.9.0'
    implementation 'androidx.lifecycle:lifecycle-process:2.7.0'
}
```

### 2. Initialize in Application class

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        AppLogger.init(
            context = this,
            appId = "your_app_id",
            uploadUrl = "http://your-server.com:8080/api/v1/events/batch",
            apiKey = "your_api_key",
            phoneSalt = "your_salt_for_hashing"
        )

        // Register crash handler
        CrashHandler.init(this).register()
    }
}
```

### 3. Add to AndroidManifest.xml

```xml
<application
    android:name=".MyApplication"
    ...>
    ...
</application>
```

## Usage

### Set User Information

```kotlin
// Set user phone (will be hashed and masked)
AppLogger.setUserPhone("13800138000")

// Set business phone
AppLogger.setBizPhone("13900139000")
```

### Track Page Views

```kotlin
AppLogger.trackPage("HomeActivity")
// or with custom event name
AppLogger.trackPage("HomeActivity", "home_page_view")
```

### Track Button Clicks

```kotlin
AppLogger.trackClick(
    pageName = "HomeActivity",
    elementName = "login_button",
    eventName = "login_click"
)
```

### Track API Calls (Manual)

```kotlin
// Track request
AppLogger.trackApiRequest(
    apiUrl = "https://api.example.com/user",
    apiMethod = "POST",
    requestBody = jsonBody
)

// Make API call...

// Track response
AppLogger.trackApiResponse(
    apiUrl = "https://api.example.com/user",
    httpCode = 200,
    businessCode = "SUCCESS",
    costTimeMs = System.currentTimeMillis() - startTime,
    responseBody = responseJson
)
```

### Track API Calls (Automatic with OkHttp)

```kotlin
val client = OkHttpClient.Builder()
    .addInterceptor(OkHttpLogInterceptor())
    .build()

// All API calls through this client will be automatically logged
val request = Request.Builder()
    .url("https://api.example.com/user")
    .build()

val response = client.newCall(request).execute()
```

### Track Business Actions

```kotlin
AppLogger.trackBusiness(
    action = "purchase_item",
    params = mapOf(
        "item_id" to "12345",
        "price" to 99.99,
        "currency" to "USD"
    )
)
```

### Track Exceptions

```kotlin
try {
    // Some code that might throw
} catch (e: Exception) {
    AppLogger.trackException(e)
}
```

### Track Crashes

Crashes are automatically tracked if you registered the CrashHandler. No manual intervention needed.

### TraceID Management

#### Manual Trace

```kotlin
// Start a trace for a user flow
val traceId = TraceContext.startTrace("login_flow")

// All logging calls will use this traceId automatically
AppLogger.trackPage("LoginActivity")
AppLogger.trackClick("LoginActivity", "login_button")

// End the trace
TraceContext.endTrace()
```

#### Auto Trace

If you don't manually start a trace, an auto-generated traceId will be used:

```kotlin
// Auto traceId format: auto_20260512_102030_abc12345
AppLogger.trackPage("HomeActivity") // Uses auto traceId
```

#### Get Current TraceID

```kotlin
val currentTraceId = TraceContext.getCurrentTraceId()
```

#### Set Custom TraceID

```kotlin
TraceContext.setTraceId("my_custom_trace_id")
```

## Phone Number Hashing

Phone numbers are automatically hashed and masked on the client side before being sent:

- **Hash**: SHA256(phone + salt) - for querying and correlation
- **Mask**: 138****5678 format - for display purposes

The salt is configured during initialization and must match the server salt.

## Upload Behavior

Logs are uploaded automatically:

1. **When queue reaches 10 logs** - Batch upload triggered
2. **Every 30 seconds** - Periodic upload
3. **On app background** - Upload scheduled via WorkManager
4. **On crash** - Synchronous upload with 2-second timeout

All uploads respect network state and require connectivity.

## ProGuard Rules

```proguard
# Gson
-keepattributes Signature
-keepattributes *Annotation*
-keep class * implements com.google.gson.TypeAdapter

# AppLogger
-keep class com.app.logger.** { *; }
-keepclassmembers class com.app.logger.** { *; }
```

## Event Types

| Event Type | Description | Usage |
|------------|-------------|-------|
| `page_view` | Page/screen view | `trackPage()` |
| `click` | Button/element click | `trackClick()` |
| `api_request` | API request sent | `trackApiRequest()` or auto via interceptor |
| `api_response` | API response received | `trackApiResponse()` or auto via interceptor |
| `business` | Business action | `trackBusiness()` |
| `exception` | Caught exception | `trackException()` |
| `crash` | Uncaught crash | Automatic via CrashHandler |

## Data Flow

```
App → LogEvent → LogQueue (Room DB) → LogUploader → Server → ClickHouse
```

## Error Isolation

All logging operations are wrapped in try-catch blocks. Logging errors will never crash your application.

## Memory Usage

The library uses approximately 10-20MB of memory for:
- Room database
- In-memory queue
- Network buffers

Logs are deleted from local storage after successful upload.

## Troubleshooting

### Logs not appearing on server

1. Check initialization parameters are correct
2. Verify network connectivity
3. Check server is running and accessible
4. Verify API key matches server configuration
5. Check Android logcat for errors

### Crash handler not working

1. Ensure `CrashHandler.init(this).register()` is called in `Application.onCreate()`
2. Verify no other crash handlers are overriding it
3. Check ProGuard rules are applied

### Memory issues

1. Reduce log frequency
2. Ensure large request/response bodies are truncated
3. Check database size (logs are deleted after upload)

## Testing

```kotlin
// Test basic tracking
AppLogger.trackPage("TestActivity")

// Test with manual trace
TraceContext.startTrace("test_flow")
AppLogger.trackClick("TestActivity", "test_button")
TraceContext.endTrace()

// Test exception
AppLogger.trackException(Exception("Test exception"))
```
