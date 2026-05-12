package handler

import (
	"fmt"
	"net/http"
	"time"
	"app-logger-server/models"
	"app-logger-server/service"
	"app-logger-server/utils"

	"github.com/gin-gonic/gin"
)

// BatchEventsHandler handles batch event insertion
func BatchEventsHandler(chService *service.ClickHouseService) gin.HandlerFunc {
	return func(c *gin.Context) {
		var req models.BatchRequest

		// Parse request body
		if err := c.ShouldBindJSON(&req); err != nil {
			c.JSON(http.StatusBadRequest, utils.Error(400, "Invalid request body: "+err.Error()))
			return
		}

		// Validate events array
		if len(req.Events) == 0 {
			c.JSON(http.StatusBadRequest, utils.Error(400, "Events array cannot be empty"))
			return
		}

		// Validate batch size (prevent abuse)
		if len(req.Events) > 10000 {
			c.JSON(http.StatusBadRequest, utils.Error(400, "Batch size exceeds maximum of 10000 events"))
			return
		}

		// Set default values from request metadata
		for i := range req.Events {
			if req.Events[i].AppID == "" {
				req.Events[i].AppID = req.AppID
			}
			if req.Events[i].Platform == "" {
				req.Events[i].Platform = req.Platform
			}
		}

		// Insert events
		inserted, err := chService.InsertEvents(c.Request.Context(), req.Events)
		if err != nil {
			c.JSON(http.StatusInternalServerError, utils.Error(500, "Failed to insert events: "+err.Error()))
			return
		}

		c.JSON(http.StatusOK, utils.Success(models.BatchResponse{
			Received: len(req.Events),
			Inserted: inserted,
		}))
	}
}

// SearchEventsHandler handles event search queries
func SearchEventsHandler(chService *service.ClickHouseService) gin.HandlerFunc {
	return func(c *gin.Context) {
		req := models.SearchRequest{
			Limit: 100, // Default limit
		}

		// Parse query parameters
		if userPhoneHash := c.Query("userPhoneHash"); userPhoneHash != "" {
			req.UserPhoneHash = &userPhoneHash
		}

		if bizPhoneHash := c.Query("bizPhoneHash"); bizPhoneHash != "" {
			req.BizPhoneHash = &bizPhoneHash
		}

		if traceID := c.Query("traceId"); traceID != "" {
			req.TraceID = &traceID
		}

		if eventType := c.Query("eventType"); eventType != "" {
			req.EventType = &eventType
		}

		// Parse time range with defaults
		now := time.Now()
		todayStart := time.Date(now.Year(), now.Month(), now.Day(), 0, 0, 0, 0, now.Location())

		if startTimeStr := c.Query("startTime"); startTimeStr != "" {
			if startTime, err := time.Parse(time.RFC3339, startTimeStr); err == nil {
				req.StartTime = &startTime
			}
		}
		if req.StartTime == nil {
			req.StartTime = &todayStart
		}

		if endTimeStr := c.Query("endTime"); endTimeStr != "" {
			if endTime, err := time.Parse(time.RFC3339, endTimeStr); err == nil {
				req.EndTime = &endTime
			}
		}
		if req.EndTime == nil {
			req.EndTime = &now
		}

		// Parse limit with maximum of 1000
		if limitStr := c.Query("limit"); limitStr != "" {
			if limit, err := parseLimit(limitStr); err == nil {
				req.Limit = limit
			}
		}
		if req.Limit > 1000 {
			req.Limit = 1000
		}
		if req.Limit <= 0 {
			req.Limit = 100
		}

		// Execute search
		result, err := chService.SearchEvents(c.Request.Context(), req)
		if err != nil {
			c.JSON(http.StatusInternalServerError, utils.Error(500, "Failed to search events: "+err.Error()))
			return
		}

		c.JSON(http.StatusOK, utils.Success(result))
	}
}

// parseLimit parses limit parameter
func parseLimit(s string) (int, error) {
	var limit int
	if _, err := fmt.Sscanf(s, "%d", &limit); err != nil {
		return 0, err
	}
	return limit, nil
}
