package handler

import (
	"net/http"
	"strings"

	"github.com/gin-gonic/gin"
)

// APIKeyAuth validates the X-API-Key header
func APIKeyAuth(apiKey string) gin.HandlerFunc {
	return func(c *gin.Context) {
		// Get API key from header
		clientKey := c.GetHeader("X-API-Key")

		// Check if API key is provided
		if clientKey == "" {
			c.JSON(http.StatusUnauthorized, gin.H{
				"success": false,
				"code":    401,
				"message": "API key is missing",
			})
			c.Abort()
			return
		}

		// Validate API key
		if !strings.EqualFold(clientKey, apiKey) {
			c.JSON(http.StatusUnauthorized, gin.H{
				"success": false,
				"code":    401,
				"message": "Invalid API key",
			})
			c.Abort()
			return
		}

		c.Next()
	}
}
