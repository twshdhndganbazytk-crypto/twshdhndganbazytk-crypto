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
 * 4. Add '8' at the beginning and '8' at the end -> 12 digits exact ("8" + odd6 + last4 + "8").
 *
 * Example: `09339509691` -> odd=`039061`, last4=`9691` -> `803906196918`.
 */
object Tak1ActivationCodeGenerator {

    private const val EXPECTED_PHONE_LENGTH = 11
    private const val EXPECTED_CODE_LENGTH = 12
    private val MOBILE_11_REGEX = Regex("^09\\d{9}$")
    private val CODE_12_REGEX = Regex("^8\\d{10}8$")

    fun normalizeMobile11Digits(rawPhone: String): String? {
        if (rawPhone.length != EXPECTED_PHONE_LENGTH) return null
        val asciiDigits = mapStrictDigitsOnly(rawPhone) ?: return null
        return asciiDigits.takeIf { MOBILE_11_REGEX.matches(it) }
    }

    fun generateCodeForPhone(rawPhone: String): String? {
        val digits = normalizeMobile11Digits(rawPhone) ?: return null
        val oddPositionDigits = buildString(6) {
            append(digits[0])
            append(digits[2])
            append(digits[4])
            append(digits[6])
            append(digits[8])
            append(digits[10])
        }
        val lastFourDigits = digits.substring(7, 11)
        return "8$oddPositionDigits${lastFourDigits}8"
    }

    fun normalizeEnteredCode(rawCode: String): String? {
        if (rawCode.length != EXPECTED_CODE_LENGTH) return null
        val asciiDigits = mapStrictDigitsOnly(rawCode) ?: return null
        return asciiDigits.takeIf { CODE_12_REGEX.matches(it) }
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

