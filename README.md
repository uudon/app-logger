# App Logger

A complete Android App → Go Server → ClickHouse logging system for tracking user operations by phone number or traceId.

## System Overview

```
Android App (applogger)
    ↓ (via HTTPS)
Go Server (app-logger-server)
    ↓ (via ClickHouse Protocol)
ClickHouse Database
    ↓
Query Interface (API/CLI)
```

## Features

### Android Library
- **Event Tracking**: Page views, clicks, API calls, business actions
- **Automatic API Logging**: OkHttp interceptor for request/response tracking
- **TraceID Management**: Manual and automatic trace generation for flow tracking
- **Phone Privacy**: Client-side SHA256 hashing and masking
- **Local Persistence**: Room database with retry logic
- **Crash Reporting**: Automatic crash detection and synchronous upload
- **Background Upload**: WorkManager-based uploads with network awareness

### Go Server
- **Batch Ingestion**: Efficient batch event insertion
- **Flexible Search**: Query by phone hash, traceId, event type, time range
- **API Authentication**: Simple API key-based authentication
- **ClickHouse Integration**: Native ClickHouse driver with connection pooling
- **Partitioning**: Automatic monthly partitioning with 7-day TTL

## Quick Start

### Prerequisites
- Go 1.21+
- ClickHouse server
- Android Studio (for building the app)
- Android device/emulator (API 21+)

### 1. Start ClickHouse

```bash
# Start ClickHouse (Docker example)
docker run -d \
  --name clickhouse \
  -p 8123:8123 \
  -p 9000:9000 \
  clickhouse/clickhouse-server

# Create database and table
cd server
clickhouse-client --host localhost --port 9000 < sql/init.sql
```

### 2. Start Go Server

```bash
cd server

# Set environment variables
export API_KEY=your-secret-api-key
export LOG_PHONE_SALT=your-salt-for-hashing

# Run server
go run main.go
```

Server will start on `http://localhost:8080`

### 3. Build and Run Android App

```bash
cd android

# Update uploadUrl in app/src/main/java/com/example/demo/MyApplication.kt
# Change YOUR_SERVER_IP to your actual server IP

# Build and install
./gradlew :app:installDebug
```

## Architecture

### Android Library Structure
```
applogger/
├── AppLogger.kt              # Main logger API
├── LogEvent.kt               # Event data model
├── PhoneUtils.kt             # Phone hashing/masking
├── TraceContext.kt           # TraceID management
├── LogQueue.kt               # Local persistence queue
├── LogUploader.kt            # Background upload logic
├── db/
│   ├── LogDatabase.kt        # Room database
│   ├── LogEntity.kt          # Log entity
│   └── LogDao.kt             # Database access
├── interceptors/
│   └── OkHttpLogInterceptor.kt  # Automatic API logging
└── crash/
    └── CrashHandler.kt       # Crash detection
```

### Go Server Structure
```
server/
├── main.go                   # Application entry point
├── config/
│   └── config.go             # Configuration management
├── models/
│   └── event.go              # Data models
├── handler/
│   ├── middleware.go         # API authentication
│   └── event.go              # Event handlers
├── service/
│   └── clickhouse.go         # ClickHouse service
├── utils/
│   ├── phone.go              # Phone utilities
│   └── response.go           # Response helpers
└── sql/
    └── init.sql              # Database schema
```

## API Endpoints

### Health Check
```
GET /health
```

### Batch Insert
```
POST /api/v1/events/batch
Content-Type: application/json
X-API-Key: your-api-key

{
  "appId": "hnh_app",
  "platform": "android",
  "events": [...]
}
```

### Search Events
```
GET /api/v1/events/search?userPhoneHash=xxx&limit=10
X-API-Key: your-api-key
```

Query parameters:
- `userPhoneHash`: Filter by user phone hash
- `bizPhoneHash`: Filter by business phone hash
- `traceId`: Filter by trace ID
- `eventType`: Filter by event type
- `startTime`: Start time (ISO 8601, default: today 00:00:00)
- `endTime`: End time (ISO 8601, default: now)
- `limit`: Max results (default: 100, max: 1000)

## Event Types

| Type | Description | Usage |
|------|-------------|-------|
| `page_view` | Page/screen view | User navigation |
| `click` | Button/element click | User interactions |
| `api_request` | API request sent | Outgoing API calls |
| `api_response` | API response received | API call results |
| `business` | Business action | Custom business events |
| `exception` | Caught exception | Handled errors |
| `crash` | Uncaught crash | App crashes |

## TraceID Format

Manual traces: `scene_YYYYMMDD_HHMMSS_random`
- Example: `login_20260512_102030_abc12345`

Auto traces: `auto_YYYYMMDD_HHMMSS_random`
- Example: `auto_20260512_102030_def67890`

## Phone Privacy

Phone numbers are hashed on the **client side**:
- **Hash**: SHA256(phone + salt) - for server queries
- **Mask**: 138****5678 format - for display
- **Salt**: Configured during init, must match server salt

## Testing

See [TESTING.md](TESTING.md) for detailed testing instructions.

### Quick Test

1. Launch Android demo app
2. Click "Track Page Visit"
3. Query ClickHouse:

```bash
clickhouse-client --query="SELECT * FROM app_stat.app_event_log ORDER BY created_at DESC LIMIT 10 FORMAT Pretty"
```

## Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for production deployment guide.

## Configuration

### Server Environment Variables

| Variable | Default | Description |
|----------|---------|-------------|
| `CLICKHOUSE_HOST` | localhost:9000 | ClickHouse server address |
| `CLICKHOUSE_DATABASE` | app_stat | Database name |
| `CLICKHOUSE_TABLE` | app_event_log | Table name |
| `CLICKHOUSE_USER` | default | ClickHouse user |
| `CLICKHOUSE_PASSWORD` | "" | ClickHouse password |
| `CLICKHOUSE_SECURE` | false | Use TLS |
| `API_KEY` | *required* | API authentication key |
| `LOG_PHONE_SALT` | *required* | Salt for phone hashing |
| `SERVER_PORT` | 8080 | Server port |

### Android Initialization

```kotlin
AppLogger.init(
    context = context,
    appId = "your_app_id",
    uploadUrl = "https://your-server.com/api/v1/events/batch",
    apiKey = "your_api_key",
    phoneSalt = "your_salt"
)
```

## Performance

- **Single log recording**: < 10ms
- **Batch upload (10 logs)**: < 2 seconds
- **Memory overhead**: ~20MB
- **Storage**: Logs auto-delete after 7 days

## Security

- API key authentication for all endpoints
- Phone numbers hashed on client before transmission
- TLS support for ClickHouse connections
- No sensitive data in logs by default

## Troubleshooting

### Server not receiving logs
- Check `uploadUrl` in Android app
- Verify server is running: `curl http://localhost:8080/health`
- Check API key matches
- Verify network connectivity

### Logs not in ClickHouse
- Check ClickHouse is running: `clickhouse-client --query="SELECT 1"`
- Verify table exists: `clickhouse-client --query="SHOW TABLES FROM app_stat"`
- Check server logs for errors

### Android app crashes
- Check ProGuard rules are applied
- Verify AppLogger is initialized before use
- Check Android logcat for errors

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests
5. Submit a pull request

## License

MIT License - see LICENSE file for details

## Support

For issues and questions:
- Check server/README.md for Go server details
- Check android/applogger/README.md for Android library details
- See TESTING.md for testing guide
