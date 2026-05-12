package config

import (
	"fmt"
	"os"
	"strconv"
)

// Config holds all configuration for the application
type Config struct {
	// ClickHouse settings
	ClickHouseHost     string
	ClickHouseDatabase string
	ClickHouseTable    string
	ClickHouseUser     string
	ClickHousePassword string
	ClickHouseSecure   bool

	// API settings
	APIKey string

	// Security
	LogPhoneSalt string

	// Server settings
	ServerPort string
}

// LoadConfig loads configuration from environment variables with defaults
func LoadConfig() (*Config, error) {
	cfg := &Config{
		ClickHouseHost:     getEnv("CLICKHOUSE_HOST", "localhost:9000"),
		ClickHouseDatabase: getEnv("CLICKHOUSE_DATABASE", "app_stat"),
		ClickHouseTable:    getEnv("CLICKHOUSE_TABLE", "app_event_log"),
		ClickHouseUser:     getEnv("CLICKHOUSE_USER", "default"),
		ClickHousePassword: getEnv("CLICKHOUSE_PASSWORD", ""),
		ClickHouseSecure:   getEnvBool("CLICKHOUSE_SECURE", false),
		APIKey:             getEnv("API_KEY", ""),
		LogPhoneSalt:       getEnv("LOG_PHONE_SALT", ""),
		ServerPort:         getEnv("SERVER_PORT", "8080"),
	}

	// Validate required fields
	if cfg.APIKey == "" {
		return nil, fmt.Errorf("API_KEY is required")
	}
	if cfg.LogPhoneSalt == "" {
		return nil, fmt.Errorf("LOG_PHONE_SALT is required")
	}

	return cfg, nil
}

// getEnv gets an environment variable with a default value
func getEnv(key, defaultValue string) string {
	if value := os.Getenv(key); value != "" {
		return value
	}
	return defaultValue
}

// getEnvBool gets a boolean environment variable with a default value
func getEnvBool(key string, defaultValue bool) bool {
	if value := os.Getenv(key); value != "" {
		boolVal, err := strconv.ParseBool(value)
		if err == nil {
			return boolVal
		}
	}
	return defaultValue
}
