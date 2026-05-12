# Deployment Guide

This guide covers deploying the App Logger system to production.

## Table of Contents

1. [Server Deployment](#server-deployment)
2. [Android Integration](#android-integration)
3. [Configuration](#configuration)
4. [Security](#security)
5. [Monitoring](#monitoring)
6. [Scaling](#scaling)

## Server Deployment

### Production Environment

#### 1. Prepare Server

**System Requirements:**
- CPU: 2+ cores
- Memory: 4GB+
- Disk: 50GB+ SSD recommended
- OS: Linux (Ubuntu 20.04+ recommended)

#### 2. Install ClickHouse

```bash
# Add ClickHouse repository
sudo apt-get install -y apt-transport-https ca-certificates dirmngr
sudo apt-key adv --keyserver hkp://keyserver.ubuntu.com:80 --recv 8919F6BD2B48D756

echo "deb https://packages.clickhouse.com/deb stable main" | sudo tee \
    /etc/apt/sources.list.d/clickhouse.list

sudo apt-get update

# Install ClickHouse server
sudo apt-get install -y clickhouse-server clickhouse-client

# Start ClickHouse
sudo service clickhouse-server start

# Verify installation
clickhouse-client --query="SELECT 1"
```

#### 3. Create Database and Table

```bash
# Transfer init.sql to server
scp server/sql/init.sql user@server:/tmp/

# SSH into server
ssh user@server

# Create database and table
sudo clickhouse-client < /tmp/init.sql

# Verify
clickhouse-client --query="SHOW TABLES FROM app_stat"
```

#### 4. Deploy Go Server

```bash
# Build for Linux
cd server
GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go build \
    -a -installsuffix cgo -ldflags '-w' \
    -o app-logger-server

# Transfer to server
scp app-logger-server user@server:/opt/app-logger/

# SSH into server
ssh user@server

# Create systemd service
sudo tee /etc/systemd/system/app-logger.service << EOF
[Unit]
Description=App Logger Server
After=network.target clickhouse-server.service

[Service]
Type=simple
User=applogger
WorkingDirectory=/opt/app-logger
Environment="CLICKHOUSE_HOST=localhost:9000"
Environment="API_KEY=CHANGE_ME"
Environment="LOG_PHONE_SALT=CHANGE_ME"
Environment="SERVER_PORT=8080"
ExecStart=/opt/app-logger-server
Restart=always
RestartSec=10

[Install]
WantedBy=multi-user.target
EOF

# Create user
sudo useradd -r -s /bin/false applogger
sudo chown -R applogger:applogger /opt/app-logger

# Enable and start service
sudo systemctl enable app-logger
sudo systemctl start app-logger

# Check status
sudo systemctl status app-logger
```

#### 5. Configure Nginx Reverse Proxy (Optional)

```bash
# Install Nginx
sudo apt-get install -y nginx

# Create configuration
sudo tee /etc/nginx/sites-available/app-logger << EOF
server {
    listen 80;
    server_name your-domain.com;

    location / {
        proxy_pass http://localhost:8080;
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
    }
}
EOF

# Enable site
sudo ln -s /etc/nginx/sites-available/app-logger /etc/nginx/sites-enabled/
sudo nginx -t
sudo systemctl reload nginx
```

#### 6. Configure TLS/SSL (Recommended)

```bash
# Install Certbot
sudo apt-get install -y certbot python3-certbot-nginx

# Obtain certificate
sudo certbot --nginx -d your-domain.com

# Auto-renewal is configured automatically
```

### Docker Deployment

Alternative: Deploy using Docker Compose.

```yaml
# docker-compose.yml
version: '3.8'

services:
  clickhouse:
    image: clickhouse/clickhouse-server:latest
    ports:
      - "8123:8123"
      - "9000:9000"
    volumes:
      - clickhouse_data:/var/lib/clickhouse
      - ./server/sql/init.sql:/docker-entrypoint-initdb.d/init.sql
    environment:
      CLICKHOUSE_DB: app_stat
      CLICKHOUSE_USER: default
      CLICKHOUSE_PASSWORD: ""
      CLICKHOUSE_DEFAULT_ACCESS_MANAGEMENT: 1

  app-logger-server:
    build: ./server
    ports:
      - "8080:8080"
    depends_on:
      - clickhouse
    environment:
      CLICKHOUSE_HOST: clickhouse:9000
      CLICKHOUSE_DATABASE: app_stat
      CLICKHOUSE_TABLE: app_event_log
      CLICKHOUSE_USER: default
      CLICKHOUSE_PASSWORD: ""
      API_KEY: \${API_KEY}
      LOG_PHONE_SALT: \${LOG_PHONE_SALT}
      SERVER_PORT: 8080
    restart: unless-stopped

volumes:
  clickhouse_data:
```

Deploy:
```bash
# Set environment variables
export API_KEY=your-secure-api-key
export LOG_PHONE_SALT=your-secure-salt

# Start services
docker-compose up -d

# Check logs
docker-compose logs -f
```

## Android Integration

### 1. Add Library to Project

**Option A: Local Module**
```gradle
// settings.gradle
include ':applogger'

// app/build.gradle
dependencies {
    implementation project(':applogger')
}
```

**Option B: AAR/Maven**
```gradle
// app/build.gradle
dependencies {
    implementation 'com.yourcompany:applogger:1.0.0'
}
```

### 2. Initialize in Application

```kotlin
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        AppLogger.init(
            context = this,
            appId = BuildConfig.APPLICATION_ID,
            uploadUrl = "https://your-server.com/api/v1/events/batch",
            apiKey = BuildConfig.API_KEY, // Use BuildConfig for security
            phoneSalt = BuildConfig.PHONE_SALT
        )

        if (!BuildConfig.DEBUG) {
            // Only register crash handler in production
            CrashHandler.init(this).register()
        }
    }
}
```

### 3. Configure BuildConfig

```gradle
// app/build.gradle
android {
    ...
    buildTypes {
        debug {
            buildConfigField "String", "API_KEY", "\"test-key\""
            buildConfigField "String", "PHONE_SALT", "\"test-salt\""
        }
        release {
            buildConfigField "String", "API_KEY", "\"${System.getenv('PROD_API_KEY')}\""
            buildConfigField "String", "PHONE_SALT", "\"${System.getenv('PROD_PHONE_SALT')}\""
        }
    }
}
```

### 4. ProGuard Rules

```proguard
# app/proguard-rules.pro
-keep class com.app.logger.** { *; }
-keepclassmembers class com.app.logger.** { *; }
```

## Configuration

### Server Environment Variables

| Variable | Production Value | Description |
|----------|------------------|-------------|
| `CLICKHOUSE_HOST` | localhost:9000 | ClickHouse address |
| `CLICKHOUSE_DATABASE` | app_stat | Database name |
| `CLICKHOUSE_TABLE` | app_event_log | Table name |
| `CLICKHOUSE_USER` | clickhouse_user | ClickHouse username |
| `CLICKHOUSE_PASSWORD` | secure_password | ClickHouse password |
| `CLICKHOUSE_SECURE` | true | Use TLS for ClickHouse |
| `API_KEY` | *generate secure* | API authentication |
| `LOG_PHONE_SALT` | *generate secure* | Phone hashing salt |
| `SERVER_PORT` | 8080 | Server port |

### Generate Secure Values

```bash
# Generate API key (32 bytes hex)
openssl rand -hex 32

# Generate phone salt (32 bytes hex)
openssl rand -hex 32

# Or use stronger method
openssl rand -base64 32
```

### ClickHouse Production Config

```xml
<!-- /etc/clickhouse-server/config.d/app_logger.xml -->
<clickhouse>
    <logger>
        <level>warning</level>
        <size>100M</size>
        <count>10</count>
    </logger>

    <merge_tree>
        <max_bytes_to_merge_at_max_space_in_pool>10737418240</max_bytes_to_merge_at_max_space_in_pool>
    </merge_tree>

    <max_concurrent_queries>100</max_concurrent_queries>
    <max_connections>2048</max_connections>
</clickhouse>
```

## Security

### 1. Network Security

- **TLS/SSL**: Always use HTTPS in production
- **API Key**: Use strong, randomly generated API keys
- **Firewall**: Restrict access to necessary ports only
- **VPN**: Consider VPN for server access

```bash
# UFW firewall rules
sudo ufw allow 22/tcp    # SSH
sudo ufw allow 80/tcp    # HTTP
sudo ufw allow 443/tcp   # HTTPS
sudo ufw enable
```

### 2. ClickHouse Security

```sql
-- Create dedicated user
CREATE USER IF NOT EXISTS app_logger_user
IDENTIFIED WITH sha256_password BY 'secure_password';

-- Grant permissions
GRANT INSERT, SELECT ON app_stat.* TO app_logger_user;

-- Revoke default user
-- DROP USER IF EXISTS default;
```

### 3. Phone Salt Security

- **Storage**: Keep salt in environment variables, not code
- **Rotation**: Plan for salt rotation (requires database migration)
- **Length**: Use at least 32 bytes
- **Generation**: Use cryptographically secure random generator

### 4. API Key Rotation

Implement periodic API key rotation:

1. Add new API key to server
2. Update Android apps (gradual rollout)
3. Remove old API key from server
4. Monitor for issues

## Monitoring

### 1. Server Metrics

Monitor using Prometheus + Grafana:

```go
// Add to main.go
import "github.com/prometheus/client_golang/prometheus/promhttp"

router.GET("/metrics", gin.WrapH(promhttp.Handler()))
```

Key metrics:
- Request rate
- Response time
- Error rate
- ClickHouse connection pool
- Disk usage

### 2. ClickHouse Monitoring

```bash
# System tables for monitoring
clickhouse-client --query="
SELECT
    metric,
    value
FROM system.metrics
WHERE metric LIKE '%Insert%'
OR metric LIKE '%Select%'
"

# Query log
clickhouse-client --query="
SELECT
    type,
    query_duration_ms,
    exception
FROM system.query_log
WHERE type = 'QueryFinish'
ORDER BY event_time DESC
LIMIT 10
"
```

### 3. Android Monitoring

Monitor app health:
- Crash rate (via crash events)
- Upload success rate
- Average batch size
- Upload latency

### 4. Alerts

Set up alerts for:
- Server down
- High error rate (> 5%)
- ClickHouse connection failure
- Disk space < 20%
- High memory usage

## Scaling

### Horizontal Scaling

**Multiple Server Instances:**

```yaml
# docker-compose.yml (scaled version)
version: '3.8'

services:
  app-logger-server:
    image: app-logger:latest
    deploy:
      replicas: 3
    environment:
      CLICKHOUSE_HOST: clickhouse:9000
      ...
```

**Load Balancer:**

```nginx
upstream app_logger_backend {
    least_conn;
    server app-logger-1:8080;
    server app-logger-2:8080;
    server app-logger-3:8080;
}

server {
    listen 443 ssl;
    server_name your-domain.com;

    ssl_certificate /etc/letsencrypt/live/your-domain.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/your-domain.com/privkey.pem;

    location / {
        proxy_pass http://app_logger_backend;
        ...
    }
}
```

### ClickHouse Scaling

**Replicated Cluster:**

```xml
<!-- /etc/clickhouse-server/config.d/replica.xml -->
<clickhouse>
    <macros>
        <replica>replica1</replica>
        <shard>shard1</shard>
    </macros>

    <zookeeper>
        <node>
            <host>zookeeper1</host>
            <port>2181</port>
        </node>
    </zookeeper>

    <replicated_merge_tree>
        <replicated_database>app_stat</replicated_database>
        <replicated_table>app_event_log</replicated_table>
    </replicated_merge_tree>
</clickhouse>
```

**Sharding:**

```sql
-- Create sharded table
CREATE TABLE app_stat.app_event_log_sharded AS app_stat.app_event_log
ENGINE = Distributed(sharded_cluster, app_stat, app_event_log, cityHash64(user_phone_hash));
```

## Backup and Recovery

### ClickHouse Backup

```bash
# Manual backup
clickhouse-client --query="BACKUP TABLE app_stat.app_event_log TO Disk('backups', 'event_log_$(date +%Y%m%d)')"

# Automated backup (cron)
0 2 * * * clickhouse-client --query="BACKUP TABLE app_stat.app_event_log TO Disk('backups', 'event_log_$(date +\%Y\%m\%d)')"
```

### Restore

```sql
-- Restore from backup
RESTORE TABLE app_stat.app_event_log FROM Disk('backups', 'event_log_20260512');
```

## Troubleshooting

### Server Issues

**High memory usage:**
```bash
# Check ClickHouse memory
clickhouse-client --query="SELECT * FROM system.dictionaries WHERE formatReadableSize(bytes_allocated) LIKE '%GB%'"

# Optimize partitions
OPTIMIZE TABLE app_stat.app_event_log PARTITION '202605' FINAL;
```

**Slow queries:**
```bash
# Identify slow queries
clickhouse-client --query="SELECT query, query_duration_ms FROM system.query_log ORDER BY query_duration_ms DESC LIMIT 10"
```

### Android Issues

**Upload failures:**
- Check network connectivity
- Verify API key
- Check server logs
- Verify TLS certificate

**High battery usage:**
- Reduce upload frequency
- Optimize batch size
- Check for excessive logging

## Maintenance

### Regular Tasks

**Daily:**
- Check error rates
- Monitor disk usage
- Review crash logs

**Weekly:**
- Review query performance
- Clean up old partitions (TTL handles this automatically)
- Backup verification

**Monthly:**
- Security updates
- API key rotation (if required)
- Capacity planning

### Log Rotation

ClickHouse TTL automatically removes old logs. Verify:

```sql
-- Check TTL settings
SELECT
    name,
    engine,
    partition_key,
    sorting_key,
    ttl
FROM system.tables
WHERE database = 'app_stat'
AND name = 'app_event_log';
```

## Rollback Plan

### Server Rollback

```bash
# Keep previous version
sudo systemctl stop app-logger
sudo cp /opt/app-logger-server /opt/app-logger-server.backup
sudo cp new-version /opt/app-logger-server
sudo systemctl start app-logger

# Rollback if needed
sudo systemctl stop app-logger
sudo mv /opt/app-logger-server.backup /opt/app-logger-server
sudo systemctl start app-logger
```

### Database Rollback

```sql
-- Before major changes, create backup
CREATE TABLE app_stat.app_event_log_backup AS app_stat.app_event_log;

-- Rollback if needed
DROP TABLE app_stat.app_event_log;
RENAME TABLE app_stat.app_event_log_backup TO app_stat.app_event_log;
```
