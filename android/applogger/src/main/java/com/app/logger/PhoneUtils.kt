package com.app.logger
import java.security.MessageDigest
import java.util.Locale

/**
 * Utility functions for phone number processing
 */
object PhoneUtils {

    /**
     * Generates SHA256 hash of phone number with salt
     * @param phone Phone number
     * @param salt Salt for hashing (configured during initialization)
     * @return Hex-encoded SHA256 hash
     */
    fun hashPhone(phone: String, salt: String): String {
        if (phone.isEmpty()) {
            return ""
        }

        val data = phone + salt
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(data.toByteArray())
        return hash.joinToString("") { "%02x".format(it) }
    }

    /**
     * Masks phone number in format: 138****5678
     * @param phone Phone number to mask
     * @return Masked phone number
     */
    fun maskPhone(phone: String): String {
        if (phone.isEmpty()) {
            return ""
        }

        // Remove any non-digit characters
        val cleaned = phone.filter { it.isDigit() }

        // Check if we have at least 11 digits (Chinese phone number format)
        return if (cleaned.length >= 11) {
            // Mask middle 4 digits for 11-digit numbers
            cleaned.substring(0, 3) + "****" + cleaned.substring(7)
        } else {
            // For shorter numbers, mask middle characters
            when {
                cleaned.length <= 4 -> cleaned
                else -> cleaned.substring(0, 2) + "****" + cleaned.substring(cleaned.length - 2)
            }
        }
    }
}
