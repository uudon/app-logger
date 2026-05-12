# App Logger Server

Go server for receiving and storing Android application logs in ClickHouse.

## Prerequisites

- Go 1.21+
- ClickHouse server running

## Installation

1. Install Go dependencies:
```bash
go mod download
```

2. Create ClickHouse database and table:
```bash
clickhouse-client < sql/init.sql
```

3. Set environment variables:
```bash
export API_KEY=your-secret-api-key
export LOG_PHONE_SALT=your-salt-for-phone-hashing
export CLICKHOUSE_HOST=localhost:9000  # optional, default: localhost:9000
export CLICKHOUSE_DATABASE=app_stat    # optional, default: app_stat
export CLICKHOUSE_TABLE=app_event_log  # optional, default: app_event_log
export CLICKHOUSE_USER=default         # optional, default: default
export CLICKHOUSE_PASSWORD=            # optional, default: empty
export CLICKHOUSE_SECURE=false         # optional, default: false
export SERVER_PORT=8080                # optional, default: 8080
```

## Running the Server

```bash
go run main.go
```

Or build and run:
```bash
go build -o app-logger-server
./app-logger-server
```

The server will start on port 8080 (or the configured SERVER_PORT).

## API Endpoints

### Health Check
```
GET /health
```
No authentication required.

### Batch Insert Events
```
POST /api/v1/events/batch
Content-Type: application/json
X-API-Key: your-api-key

{
  "appId": "hnh_app",
  "platform": "android",
  "events": [
    {
      "eventId": "optional-uuid",
      "appId": "hnh_app",
      "platform": "android",
      "appVersion": "1.0.0",
      "eventType": "page_view",
      "eventName": "home_page",
      "userPhoneHash": "abc123...",
      "bizPhoneHash": "def456...",
      "userPhoneMasked": "138****5678",
      "bizPhoneMasked": "139****6789",
      "sessionId": "session-123",
      "traceId": "login_20260512_102030_abc",
      "pageName": "HomeActivity",
      "deviceModel": "Pixel 6",
      "osVersion": "13",
      "networkType": "wifi",
      "createdAt": "2026-05-12T10:20:30Z"
    }
  ]
}
```

Response:
```json
{
  "success": true,
  "data": {
    "received": 1,
    "inserted": 1
  }
}
```

### Search Events
```
GET /api/v1/events/search?userPhoneHash=abc123...&limit=10
X-API-Key: your-api-key
```

Query Parameters:
- `userPhoneHash` (optional): Filter by user phone hash
- `bizPhoneHash` (optional): Filter by business phone hash
- `traceId` (optional): Filter by trace ID
- `eventType` (optional): Filter by event type
- `startTime` (optional): ISO 8601 format, default: today 00:00:00
- `endTime` (optional): ISO 8601 format, default: now
- `limit` (optional): Max results, default: 100, max: 1000

Response:
```json
{
  "success": true,
  "data": {
    "total": 1,
    "logs": [...]
  }
}
```

## Testing with cURL

### 1. Health Check
```bash
curl http://localhost:8080/health
```

### 2. Batch Insert
```bash
curl -X POST http://localhost:8080/api/v1/events/batch \
  -H "Content-Type: application/json" \
  -H "X-API-Key: your-api-key" \
  -d '{
    "appId": "hnh_app",
    "platform": "android",
    "events": [
      {
        "eventType": "page_view",
        "eventName": "home_page",
        "sessionId": "session-123",
        "traceId": "test-trace-001",
        "pageName": "HomeActivity",
        "deviceModel": "Pixel 6",
        "osVersion": "13",
        "networkType": "wifi"
      }
    ]
  }'
```

### 3. Search Events
```bash
curl "http://localhost:8080/api/v1/events/search?limit=10" \
  -H "X-API-Key: your-api-key"
```

### 4. Verify in ClickHouse
```bash
clickhouse-client --query="SELECT * FROM app_stat.app_event_log LIMIT 10 FORMAT Pretty"
```

## Troubleshooting

### Connection Failed
- Verify ClickHouse is running: `clickhouse-client --query="SELECT 1"`
- Check CLICKHOUSE_HOST is correct (default: localhost:9000)
- Verify firewall settings

### Authentication Failed
- Ensure X-API-Key header is set
- Verify API_KEY environment variable matches

### Table Not Found
- Run: `clickhouse-client < sql/init.sql`
- Verify with: `clickhouse-client --query="SHOW TABLES FROM app_stat"`

## Development

### Run Tests
```bash
go test ./...
```

### Build for Production
```bash
CGO_ENABLED=0 GOOS=linux go build -a -installsuffix cgo -ldflags '-w' -o app-logger-server
```
