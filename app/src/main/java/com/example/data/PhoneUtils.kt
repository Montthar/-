package com.example.data

import java.security.SecureRandom

object PhoneUtils {
    private val secureRandom = SecureRandom()

    /**
     * Converts Arabic-Indic (٠-٩) and Persian (۰-۹) digits to Western ASCII digits (0-9).
     */
    fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> append('0' + (ch - '٠'))
                in '۰'..'۹' -> append('0' + (ch - '۰'))
                else -> append(ch)
            }
        }
    }

    /**
     * Normalizes phone numbers by converting Arabic digits and stripping spaces/dashes/parens.
     */
    fun normalizePhoneNumber(input: String): String {
        val ascii = normalizeDigits(input.trim())
        val hasLeadingPlus = ascii.startsWith("+")
        val digitsOnly = ascii.filter { it.isDigit() }
        return if (hasLeadingPlus && digitsOnly.isNotEmpty()) "+$digitsOnly" else digitsOnly
    }

    /**
     * Accepts Iraqi mobile numbers (07XXXXXXXXX / 7XXXXXXXXX / +9647XXXXXXXXX)
     * as well as standard 8-15 digit phone numbers.
     */
    fun isValidPhoneNumber(input: String): Boolean {
        val normalized = normalizePhoneNumber(input)
        val digits = normalized.filter { it.isDigit() }
        return digits.length in 8..15
    }

    /**
     * Masks middle digits before broadcasting on the local Wi-Fi network.
     */
    fun maskPhoneForBroadcast(phone: String): String {
        val digits = normalizePhoneNumber(phone).filter { it.isDigit() }
        if (digits.length < 7) return "••••"
        return "${digits.take(4)}•••${digits.takeLast(3)}"
    }

    fun generatePairingPin(): String {
        val value = secureRandom.nextInt(10_000)
        return value.toString().padStart(4, '0')
    }

    fun isValidPairingPin(pin: String): Boolean {
        val normalized = normalizeDigits(pin.trim())
        return normalized.length == 4 && normalized.all { it.isDigit() }
    }

    private const val TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generateLinkToken(length: Int = 8): String = buildString(length) {
        repeat(length) {
            append(TOKEN_ALPHABET[secureRandom.nextInt(TOKEN_ALPHABET.length)])
        }
    }

    fun normalizeCloudLinkCode(input: String): String =
        normalizeDigits(input.trim()).replace("-", "").replace(" ", "").uppercase()

    fun isValidCloudLinkCode(input: String): Boolean {
        val cleaned = normalizeCloudLinkCode(input)
        return cleaned.length in 4..16 && cleaned.all { it in 'A'..'Z' || it in '0'..'9' }
    }
}
