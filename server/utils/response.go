package utils

import "github.com/gin-gonic/gin"

// Success returns a successful response with data
func Success(data interface{}) gin.H {
	return gin.H{
		"success": true,
		"data":    data,
	}
}

// Error returns an error response with code and message
func Error(code int, message string) gin.H {
	return gin.H{
		"success": false,
		"code":    code,
		"message": message,
	}
}
