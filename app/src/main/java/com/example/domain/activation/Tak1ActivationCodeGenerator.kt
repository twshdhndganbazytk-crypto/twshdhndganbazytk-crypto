package com.example.domain.activation

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Deterministic TAK1 phone-based offline activation code generator & validator.
 *
 * Exact algorithm:
 * 1. Input phone must be a strict 11-digit Iranian mobile string (`09xxxxxxxxx`, no spaces, no symbols, no letters).
 * 2. Extract digits at 1-based odd positions: 1, 3, 5, 7, 9, and 11 (0-based indices 0, 2, 4, 6, 8, 10).
 * 3. Extract the last 4 digits (0-based indices 7, 8, 9, 10).
 * 4. Concatenate both parts into an exact 10-digit string (preserving any leading '0').
 * 5. No prefix, suffix, symbol, space, or extra character is added.
 *
 * Example: `09339509691` -> odd=`039061`, last4=`9691` -> `0390619691`.
 */
object Tak1ActivationCodeGenerator {

    private const val EXPECTED_PHONE_LENGTH = 11
    private const val EXPECTED_CODE_LENGTH = 10
    private val MOBILE_11_REGEX = Regex("^09\\d{9}$")
    private val CODE_10_REGEX = Regex("^\\d{10}$")

    /**
     * Strictly accepts an 11-character digit-only Iranian mobile string (`09xxxxxxxxx`).
     * Persian (۰..۹) and Arabic-Indic (٠..٩) digits are mapped character-by-character to ASCII digits.
     * Any length != 11, leading/trailing spaces, `+`, `-`, `#`, `*`, or letters are rejected (returns null).
     */
    fun normalizeMobile11Digits(rawPhone: String): String? {
        if (rawPhone.length != EXPECTED_PHONE_LENGTH) return null
        val asciiDigits = mapStrictDigitsOnly(rawPhone) ?: return null
        return asciiDigits.takeIf { MOBILE_11_REGEX.matches(it) }
    }

    /**
     * Generates the exact 10-digit activation code string for a valid 11-digit mobile number.
     * Preserves leading zero by operating purely on characters/strings.
     */
    fun generateCodeForPhone(rawPhone: String): String? {
        val digits = normalizeMobile11Digits(rawPhone) ?: return null
        // 1-based odd positions: 1, 3, 5, 7, 9, 11 -> 0-based indices: 0, 2, 4, 6, 8, 10
        val oddPositionDigits = buildString(6) {
            append(digits[0])
            append(digits[2])
            append(digits[4])
            append(digits[6])
            append(digits[8])
            append(digits[10])
        }
        val lastFourDigits = digits.substring(7, 11)
        return oddPositionDigits + lastFourDigits
    }

    /**
     * Strictly validates a 10-digit activation code string.
     * Any length != 10, spaces, symbols (`#`, `*`, `-`, `+`), or letters return null.
     */
    fun normalizeEnteredCode(rawCode: String): String? {
        if (rawCode.length != EXPECTED_CODE_LENGTH) return null
        val asciiDigits = mapStrictDigitsOnly(rawCode) ?: return null
        return asciiDigits.takeIf { CODE_10_REGEX.matches(it) }
    }

    private fun mapStrictDigitsOnly(input: String): String? {
        val out = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '0'..'9' -> out.append(ch)
                in '\u06F0'..'\u06F9' -> out.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                in '\u0660'..'\u0669' -> out.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                else -> return null
            }
        }
        return out.toString()
    }

    fun constantTimeEquals(expected: String, actual: String): Boolean {
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            actual.toByteArray(StandardCharsets.UTF_8)
        )
    }
}
