package main

import (
	"fmt"
	"log"
	"app-logger-server/config"
	"app-logger-server/handler"
	"app-logger-server/service"

	"github.com/gin-gonic/gin"
)

func main() {
	// Load configuration
	cfg, err := config.LoadConfig()
	if err != nil {
		log.Fatalf("Failed to load configuration: %v", err)
	}

	// Initialize ClickHouse service
	chService, err := service.NewClickHouseService(cfg)
	if err != nil {
		log.Fatalf("Failed to initialize ClickHouse service: %v", err)
	}
	defer chService.Close()

	log.Println("Successfully connected to ClickHouse")

	// Set Gin mode
	gin.SetMode(gin.ReleaseMode)

	// Create Gin router
	router := gin.New()
	router.Use(gin.Recovery())
	router.Use(gin.Logger())

	// API v1 routes
	v1 := router.Group("/api/v1")
	{
		// Apply API key authentication middleware to all routes
		v1.Use(handler.APIKeyAuth(cfg.APIKey))

		// Event routes
		v1.POST("/events/batch", handler.BatchEventsHandler(chService))
		v1.GET("/events/search", handler.SearchEventsHandler(chService))
	}

	// Health check endpoint (no auth required)
	router.GET("/health", func(c *gin.Context) {
		c.JSON(200, gin.H{
			"status": "ok",
			"service": "app-logger-server",
		})
	})

	// Start server
	addr := fmt.Sprintf(":%s", cfg.ServerPort)
	log.Printf("Starting server on %s", addr)
	if err := router.Run(addr); err != nil {
		log.Fatalf("Failed to start server: %v", err)
	}
}
