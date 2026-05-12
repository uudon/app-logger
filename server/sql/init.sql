-- Create database if not exists
CREATE DATABASE IF NOT EXISTS app_stat;

-- Create event log table
CREATE TABLE IF NOT EXISTS app_stat.app_event_log
(
    event_id String DEFAULT toString(generateUUIDv4()),
    app_id String DEFAULT 'hnh_app',
    platform String DEFAULT 'android',
    app_version String DEFAULT '',
    event_type String DEFAULT '',
    event_name String DEFAULT '',
    user_phone_hash String DEFAULT '',
    biz_phone_hash String DEFAULT '',
    user_phone_masked String DEFAULT '',
    biz_phone_masked String DEFAULT '',
    session_id String DEFAULT '',
    trace_id String DEFAULT '',
    page_name String DEFAULT '',
    element_name String DEFAULT '',
    api_url String DEFAULT '',
    api_method String DEFAULT '',
    http_code Int32 DEFAULT 0,
    business_code String DEFAULT '',
    cost_time_ms Int64 DEFAULT 0,
    request_body String DEFAULT '',
    response_body String DEFAULT '',
    error_message String DEFAULT '',
    stack_trace String DEFAULT '',
    device_model String DEFAULT '',
    os_version String DEFAULT '',
    network_type String DEFAULT '',
    created_at DateTime DEFAULT now()
)
ENGINE = MergeTree()
PARTITION BY toYYYYMM(created_at)
ORDER BY (app_id, platform, user_phone_hash, biz_phone_hash, trace_id, created_at)
TTL created_at + INTERVAL 7 DAY;
