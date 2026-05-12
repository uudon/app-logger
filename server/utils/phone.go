package utils

import (
	"crypto/sha256"
	"encoding/hex"
	"strings"
)

// HashPhone generates a SHA256 hash of the phone number with salt
func HashPhone(phone, salt string) string {
	if phone == "" {
		return ""
	}

	data := phone + salt
	hash := sha256.Sum256([]byte(data))
	return hex.EncodeToString(hash[:])
}

// MaskPhone masks the phone number in the format 138****5678
func MaskPhone(phone string) string {
	if phone == "" {
		return ""
	}

	// Remove any non-digit characters
	cleaned := strings.Map(func(r rune) rune {
		if r >= '0' && r <= '9' {
			return r
		}
		return -1
	}, phone)

	// Check if we have at least 11 digits (Chinese phone number format)
	if len(cleaned) < 11 {
		// For shorter numbers, mask middle characters
		if len(cleaned) <= 4 {
			return cleaned
		}
		return cleaned[:2] + "****" + cleaned[len(cleaned)-2:]
	}

	// Mask middle 4 digits for 11-digit numbers
	return cleaned[:3] + "****" + cleaned[7:]
}
