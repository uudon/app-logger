# Testing Guide

This guide covers testing the complete App Logger system.

## Prerequisites

- ClickHouse server running
- Go server running
- Android device/emulator connected
- Terminal for curl commands

## Phase 1: Server Testing

### 1.1 ClickHouse Setup

```bash
# Verify ClickHouse is running
clickhouse-client --query="SELECT 1"

# Create database and table
cd server
clickhouse-client --host localhost --port 9000 < sql/init.sql

# Verify table created
clickhouse-client --query="DESCRIBE app_stat.app_event_log FORMAT Pretty"
```

Expected output:
```
┌─name─────────────┬─type─────────┬─default_type─┬─default_expression─┐
│ event_id         │ String       │ DEFAULT       │ toString(generateUUIDv4()) │
│ app_id           │ String       │ DEFAULT       │ 'hnh_app'           │
│ platform         │ String       │ DEFAULT       │ 'android'           │
...
└──────────────────┴──────────────┴──────────────┴────────────────────┘
```

### 1.2 Server Startup

```bash
cd server

# Set environment variables
export API_KEY=test-key
export LOG_PHONE_SALT=test-salt
export CLICKHOUSE_HOST=localhost:9000

# Start server
go run main.go
```

Expected output:
```
Successfully connected to ClickHouse
Starting server on :8080
```

### 1.3 Health Check

```bash
curl http://localhost:8080/health
```

Expected response:
```json
{
  "status": "ok",
  "service": "app-logger-server"
}
```

### 1.4 Test Batch Insert

```bash
curl -X POST http://localhost:8080/api/v1/events/batch \
  -H "Content-Type: application/json" \
  -H "X-API-Key: test-key" \
  -d '{
    "appId": "hnh_app",
    "platform": "android",
    "events": [
      {
        "eventType": "page_view",
        "eventName": "test_page",
        "sessionId": "test-session-001",
        "traceId": "test-trace-001",
        "pageName": "TestActivity",
        "deviceModel": "Pixel 6",
        "osVersion": "13",
        "networkType": "wifi"
      },
      {
        "eventType": "click",
        "eventName": "test_button",
        "sessionId": "test-session-001",
        "traceId": "test-trace-001",
        "pageName": "TestActivity",
        "elementName": "test_button",
        "deviceModel": "Pixel 6",
        "osVersion": "13",
        "networkType": "wifi"
      }
    ]
  }'
```

Expected response:
```json
{
  "success": true,
  "data": {
    "received": 2,
    "inserted": 2
  }
}
```

### 1.5 Verify Data in ClickHouse

```bash
clickhouse-client --query="SELECT event_id, event_type, event_name, trace_id FROM app_stat.app_event_log ORDER BY created_at DESC LIMIT 5 FORMAT Pretty"
```

Expected output:
```
┌─event_id──────────────────────────┬─event_type─┬─event_name────┬─trace_id────────┐
│ abc123-def456-...                  │ page_view  │ test_page     │ test-trace-001  │
│ def456-ghi789-...                  │ click      │ test_button   │ test-trace-001  │
└────────────────────────────────────┴────────────┴───────────────┴─────────────────┘
```

### 1.6 Test Search Endpoint

```bash
curl "http://localhost:8080/api/v1/events/search?traceId=test-trace-001&limit=10" \
  -H "X-API-Key: test-key"
```

Expected response:
```json
{
  "success": true,
  "data": {
    "total": 2,
    "logs": [...]
  }
}
```

### 1.7 Test Authentication

```bash
# Test missing API key
curl -X POST http://localhost:8080/api/v1/events/batch \
  -H "Content-Type: application/json" \
  -d '{"appId":"test","platform":"android","events":[]}'
```

Expected response: `401 Unauthorized`

```bash
# Test invalid API key
curl -X POST http://localhost:8080/api/v1/events/batch \
  -H "Content-Type: application/json" \
  -H "X-API-Key: wrong-key" \
  -d '{"appId":"test","platform":"android","events":[]}'
```

Expected response: `401 Unauthorized`

## Phase 2: Android Library Testing

### 2.1 Build and Install

```bash
cd android

# Update server IP in app/src/main/java/com/example/demo/MyApplication.kt
# Change YOUR_SERVER_IP to your actual IP

# Build and install
./gradlew :applogger:assembleDebug
./gradlew :app:installDebug
```

### 2.2 Launch App

Launch the demo app on your device/emulator.

### 2.3 Test Basic Tracking

1. Click "Set User Phone"
2. Click "Track Page Visit"
3. Click "Track Button Click"
4. Check log output in app

Expected output in app:
```
[10:20:30] ✓ Tracked page view: MainActivity
[10:20:31] ✓ Tracked button click: demo_button
```

### 2.4 Verify Logs Received

```bash
clickhouse-client --query="SELECT event_type, event_name, user_phone_masked FROM app_stat.app_event_log ORDER BY created_at DESC LIMIT 5 FORMAT Pretty"
```

### 2.5 Test Trace Management

1. Click "Start Manual Trace"
2. Click "Track Page Visit" (should use manual trace)
3. Click "Track Button Click" (should use same trace)
4. Click "End Manual Trace"
5. Click "Track Page Visit" (should use auto trace)

Verify in ClickHouse:
```bash
clickhouse-client --query="SELECT trace_id, event_name FROM app_stat.app_event_log ORDER BY created_at DESC LIMIT 5 FORMAT Pretty"
```

Expected: First 3 events share same traceId, 4th event has different traceId.

### 2.6 Test API Call Tracking

1. Click "Make API Call (JSONPlaceholder)"
2. Wait for response
3. Check log output

Expected:
```
→ Making API call to JSONPlaceholder...
✓ API call completed:
  URL: https://jsonplaceholder.typicode.com/posts/1
  Status: 200
  Time: XXXms
  Response length: XXX chars
  (API call was auto-logged via interceptor)
```

Verify in ClickHouse:
```bash
clickhouse-client --query="SELECT event_type, event_name, api_url, http_code, cost_time_ms FROM app_stat.app_event_log WHERE event_type IN ('api_request', 'api_response') ORDER BY created_at DESC LIMIT 4 FORMAT Pretty"
```

### 2.7 Test Exception Tracking

1. Click "Throw Exception (Safe)"
2. Check log output

Expected:
```
✓ Caught and tracked exception: Demo exception from MainActivity
```

Verify in ClickHouse:
```bash
clickhouse-client --query="SELECT event_type, event_name, error_message FROM app_stat.app_event_log WHERE event_type = 'exception' ORDER BY created_at DESC LIMIT 1 FORMAT Pretty"
```

### 2.8 Test Crash Tracking

⚠️ **Warning: This will crash the app**

1. Click "Trigger Crash (Unsafe)"
2. App will crash
3. Check ClickHouse for crash log

Verify in ClickHouse:
```bash
clickhouse-client --query="SELECT event_type, event_name, error_message, stack_trace FROM app_stat.app_event_log WHERE event_type = 'crash' ORDER BY created_at DESC LIMIT 1 FORMAT Pretty"
```

### 2.9 Test Batch Upload

1. Generate multiple events (click buttons rapidly)
2. Wait for automatic upload (10 events or 30 seconds)
3. Check ClickHouse for new records

## Phase 3: Integration Testing

### 3.1 End-to-End Flow

1. Clear ClickHouse table:
```bash
clickhouse-client --query="TRUNCATE TABLE app_stat.app_event_log"
```

2. In Android app:
   - Set user phone
   - Start manual trace
   - Track page
   - Track click
   - Make API call
   - End trace

3. Verify all events in ClickHouse:
```bash
clickhouse-client --query="SELECT event_type, event_name, trace_id, user_phone_masked FROM app_stat.app_event_log ORDER BY created_at FORMAT Pretty"
```

Expected: All events share the same traceId and user phone hash.

### 3.2 Phone Hash Query Test

1. Set user phone: "13800138000"
2. Track some events
3. Calculate hash (or get from database):
```bash
clickhouse-client --query="SELECT user_phone_hash FROM app_stat.app_event_log WHERE user_phone_masked = '138****8000' LIMIT 1"
```

4. Query by phone hash:
```bash
curl "http://localhost:8080/api/v1/events/search?userPhoneHash=<HASH_FROM_ABOVE>&limit=10" \
  -H "X-API-Key: test-key"
```

### 3.3 Concurrent Request Test

Test server with concurrent requests:

```bash
# Install hey (HTTP load generator)
go install github.com/rakyll/hey@latest

# Send 100 concurrent requests
hey -n 100 -c 10 -H "X-API-Key: test-key" \
  -T "application/json" \
  -d @test-payload.json \
  POST http://localhost:8080/api/v1/events/batch
```

Where `test-payload.json` contains:
```json
{
  "appId": "test",
  "platform": "android",
  "events": [
    {
      "eventType": "test",
      "eventName": "load_test",
      "sessionId": "load-001",
      "traceId": "load-test"
    }
  ]
}
```

## Phase 4: Performance Testing

### 4.1 Single Log Performance

In Android app:
```kotlin
val start = System.nanoTime()
AppLogger.trackPage("PerfTest")
val duration = (System.nanoTime() - start) / 1_000_000 // ms
Log.d("Perf", "Single log took ${duration}ms")
```

Expected: < 10ms

### 4.2 Batch Upload Performance

Generate 50 events and measure upload time:

```bash
# In ClickHouse, monitor insert rate
clickhouse-client --query="SELECT count() FROM app_stat.app_event_log"
```

Expected: 50 events uploaded in < 5 seconds

### 4.3 Memory Usage

Monitor Android app memory:
```bash
adb shell dumpsys meminfo com.example.demo
```

Expected: AppLogger overhead < 50MB

## Test Checklist

### Server Tests
- [ ] ClickHouse table created
- [ ] Server starts without errors
- [ ] Health check returns 200
- [ ] Batch insert accepts valid data
- [ ] Batch insert rejects empty events
- [ ] Batch insert rejects missing API key
- [ ] Search returns correct results
- [ ] Search defaults work (time range, limit)
- [ ] 10 concurrent requests succeed

### Android Tests
- [ ] AppLogger.init() succeeds
- [ ] All track methods work
- [ ] TraceId auto-generation works
- [ ] Manual startTrace/endTrace works
- [ ] Phone hashing/masking correct
- [ ] Database persists logs
- [ ] Upload triggers at 10 logs
- [ ] Upload triggers on background
- [ ] OkHttp interceptor captures API calls
- [ ] Exception tracking works
- [ ] Crash tracking works
- [ ] All exceptions isolated (no app crash)

### Integration Tests
- [ ] End-to-end flow works
- [ ] Phone hash query returns correct results
- [ ] TraceId groups related events
- [ ] Concurrent requests handled correctly
- [ ] Memory usage acceptable
- [ ] Performance meets requirements

## Common Issues

### "Failed to connect to ClickHouse"
- Verify ClickHouse is running
- Check CLICKHOUSE_HOST is correct
- Verify firewall settings

### "API key is missing"
- Set X-API-Key header
- Verify API_KEY environment variable

### "Failed to track page"
- Ensure AppLogger.init() was called
- Check initialization parameters

### "Logs not appearing in ClickHouse"
- Check uploadUrl is correct
- Verify server is accessible from device
- Check network connectivity
- Check server logs for errors

### "Crash handler not working"
- Verify CrashHandler.init().register() called
- Check ProGuard rules
- Ensure no other crash handlers override
