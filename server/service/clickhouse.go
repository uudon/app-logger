package service

import (
	"context"
	"crypto/tls"
	"fmt"
	"app-logger-server/config"
	"app-logger-server/models"
	"time"

	"github.com/ClickHouse/clickhouse-go/v2"
	"github.com/ClickHouse/clickhouse-go/v2/lib/driver"
	"github.com/google/uuid"
)

// ClickHouseService handles all ClickHouse operations
type ClickHouseService struct {
	conn driver.Conn
	cfg  *config.Config
}

// NewClickHouseService creates a new ClickHouse service instance
func NewClickHouseService(cfg *config.Config) (*ClickHouseService, error) {
	options := clickhouse.Options{
		Addr: []string{cfg.ClickHouseHost},
		Auth: clickhouse.Auth{
			Database: cfg.ClickHouseDatabase,
			Username: cfg.ClickHouseUser,
			Password: cfg.ClickHousePassword,
		},
		Settings: clickhouse.Settings{
			"max_execution_time": 60,
		},
		DialTimeout:      30 * time.Second,
		MaxOpenConns:     5,
		MaxIdleConns:     2,
		ConnMaxLifetime:  time.Hour,
		ConnOpenStrategy: clickhouse.ConnOpenInOrder,
	}

	if cfg.ClickHouseSecure {
		options.TLS = &tls.Config{
			InsecureSkipVerify: false,
		}
	}

	conn, err := clickhouse.Open(&options)
	if err != nil {
		return nil, fmt.Errorf("failed to connect to ClickHouse: %w", err)
	}

	// Verify connection
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()

	if err := conn.Ping(ctx); err != nil {
		conn.Close()
		return nil, fmt.Errorf("failed to ping ClickHouse: %w", err)
	}

	return &ClickHouseService{
		conn: conn,
		cfg:  cfg,
	}, nil
}

// InsertEvents inserts a batch of events into ClickHouse
func (s *ClickHouseService) InsertEvents(ctx context.Context, events []models.Event) (int, error) {
	if len(events) == 0 {
		return 0, nil
	}

	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()

	// Use PrepareBatch for efficient bulk inserts
	batch, err := s.conn.PrepareBatch(ctx, fmt.Sprintf(
		"INSERT INTO %s.%s",
		s.cfg.ClickHouseDatabase,
		s.cfg.ClickHouseTable,
	))
	if err != nil {
		return 0, fmt.Errorf("failed to prepare batch: %w", err)
	}

	inserted := 0
	for _, event := range events {
		// Generate UUID if eventId is empty
		eventID := event.EventID
		if eventID == "" {
			eventID = uuid.New().String()
		}

		// Use server time if createdAt is zero
		createdAt := event.CreatedAt
		if createdAt.IsZero() {
			createdAt = time.Now()
		}

		// Append to batch
		err := batch.Append(
			eventID,
			event.AppID,
			event.Platform,
			event.AppVersion,
			event.EventType,
			event.EventName,
			event.UserPhoneHash,
			event.BizPhoneHash,
			event.UserPhoneMasked,
			event.BizPhoneMasked,
			event.SessionID,
			event.TraceID,
			event.PageName,
			event.ElementName,
			event.ApiURL,
			event.ApiMethod,
			event.HttpCode,
			event.BusinessCode,
			event.CostTimeMs,
			event.RequestBody,
			event.ResponseBody,
			event.ErrorMessage,
			event.StackTrace,
			event.DeviceModel,
			event.OsVersion,
			event.NetworkType,
			createdAt,
		)
		if err != nil {
			return 0, fmt.Errorf("failed to append event to batch: %w", err)
		}
		inserted++
	}

	// Flush the batch
	if err := batch.Send(); err != nil {
		return 0, fmt.Errorf("failed to send batch: %w", err)
	}

	return inserted, nil
}

// SearchEvents searches for events based on the provided criteria
func (s *ClickHouseService) SearchEvents(ctx context.Context, req models.SearchRequest) (models.SearchResponse, error) {
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()

	// Build the query dynamically
	query := fmt.Sprintf(
		"SELECT event_id, app_id, platform, app_version, event_type, event_name, "+
			"user_phone_hash, biz_phone_hash, user_phone_masked, biz_phone_masked, "+
			"session_id, trace_id, page_name, element_name, api_url, api_method, "+
			"http_code, business_code, cost_time_ms, request_body, response_body, "+
			"error_message, stack_trace, device_model, os_version, network_type, created_at "+
			"FROM %s.%s WHERE 1=1",
		s.cfg.ClickHouseDatabase,
		s.cfg.ClickHouseTable,
	)

	args := make([]interface{}, 0)
	argPos := 1

	// Add filters
	if req.UserPhoneHash != nil && *req.UserPhoneHash != "" {
		query += fmt.Sprintf(" AND user_phone_hash = $%d", argPos)
		args = append(args, *req.UserPhoneHash)
		argPos++
	}

	if req.BizPhoneHash != nil && *req.BizPhoneHash != "" {
		query += fmt.Sprintf(" AND biz_phone_hash = $%d", argPos)
		args = append(args, *req.BizPhoneHash)
		argPos++
	}

	if req.TraceID != nil && *req.TraceID != "" {
		query += fmt.Sprintf(" AND trace_id = $%d", argPos)
		args = append(args, *req.TraceID)
		argPos++
	}

	if req.EventType != nil && *req.EventType != "" {
		query += fmt.Sprintf(" AND event_type = $%d", argPos)
		args = append(args, *req.EventType)
		argPos++
	}

	if req.StartTime != nil {
		query += fmt.Sprintf(" AND created_at >= $%d", argPos)
		args = append(args, *req.StartTime)
		argPos++
	}

	if req.EndTime != nil {
		query += fmt.Sprintf(" AND created_at <= $%d", argPos)
		args = append(args, *req.EndTime)
		argPos++
	}

	// Get total count first
	countQuery := fmt.Sprintf("SELECT count(*) FROM (%s)", query)
	var total int
	if err := s.conn.QueryRow(ctx, countQuery, args...).Scan(&total); err != nil {
		return models.SearchResponse{}, fmt.Errorf("failed to count events: %w", err)
	}

	// Add ordering and limit
	query += " ORDER BY created_at DESC"
	limit := req.Limit
	if limit <= 0 || limit > 1000 {
		limit = 100
	}
	query += fmt.Sprintf(" LIMIT %d", limit)

	// Execute the main query
	rows, err := s.conn.Query(ctx, query, args...)
	if err != nil {
		return models.SearchResponse{}, fmt.Errorf("failed to query events: %w", err)
	}
	defer rows.Close()

	var logs []models.Event
	for rows.Next() {
		var event models.Event
		err := rows.Scan(
			&event.EventID,
			&event.AppID,
			&event.Platform,
			&event.AppVersion,
			&event.EventType,
			&event.EventName,
			&event.UserPhoneHash,
			&event.BizPhoneHash,
			&event.UserPhoneMasked,
			&event.BizPhoneMasked,
			&event.SessionID,
			&event.TraceID,
			&event.PageName,
			&event.ElementName,
			&event.ApiURL,
			&event.ApiMethod,
			&event.HttpCode,
			&event.BusinessCode,
			&event.CostTimeMs,
			&event.RequestBody,
			&event.ResponseBody,
			&event.ErrorMessage,
			&event.StackTrace,
			&event.DeviceModel,
			&event.OsVersion,
			&event.NetworkType,
			&event.CreatedAt,
		)
		if err != nil {
			return models.SearchResponse{}, fmt.Errorf("failed to scan event: %w", err)
		}
		logs = append(logs, event)
	}

	if err := rows.Err(); err != nil {
		return models.SearchResponse{}, fmt.Errorf("error iterating rows: %w", err)
	}

	return models.SearchResponse{
		Total: total,
		Logs:  logs,
	}, nil
}

// Close closes the ClickHouse connection
func (s *ClickHouseService) Close() error {
	if s.conn != nil {
		return s.conn.Close()
	}
	return nil
}
