package com.example.domain.activation

/**
 * Normalizes and validates Iranian mobile numbers across Persian (۰..۹), Arabic-Indic (٠..٩),
 * and ASCII digits into a canonical `989xxxxxxxxx` format used for token binding.
 */
object Tak1PhoneNormalizer {

    private val IRAN_MOBILE_REGEX = Regex("^989\\d{9}$")

    fun normalizeDigitsOnly(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                else -> Unit
            }
        }
        return sb.toString()
    }

    /**
     * Converts inputs such as `09123456789`, `۰۹۱۲۳۴۵۶۷۸۹`, `+98 912 345 6789`,
     * `0098-912-345-6789`, or `9123456789` into canonical `989123456789`.
     * Returns null if the number is not a valid Iranian mobile number.
     */
    fun normalize(raw: String): String? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        // Reject unexpected letters so arbitrary text never masquerades as a phone number
        for (ch in cleaned) {
            val isAllowedPunctuation = ch == '+' || ch == '-' || ch == ' ' ||
                ch == '(' || ch == ')' || ch == '\u200C' || ch == '\u200F' || ch == '\u200E'
            val isDigit = (ch in '0'..'9') || (ch in '\u06F0'..'\u06F9') || (ch in '\u0660'..'\u0669')
            if (!isDigit && !isAllowedPunctuation) {
                return null
            }
        }

        val digits = normalizeDigitsOnly(cleaned)
        val canonical = when {
            digits.length == 14 && digits.startsWith("00989") -> digits.substring(2)
            digits.length == 12 && digits.startsWith("989") -> digits
            digits.length == 11 && digits.startsWith("09") -> "98" + digits.substring(1)
            digits.length == 10 && digits.startsWith("9") -> "98$digits"
            else -> return null
        }

        return canonical.takeIf { IRAN_MOBILE_REGEX.matches(it) }
    }

    fun isValid(raw: String): Boolean = normalize(raw) != null

    fun formatLocalDisplay(canonicalOrRaw: String): String {
        val canonical = normalize(canonicalOrRaw) ?: return canonicalOrRaw.trim()
        return "0${canonical.substring(2)}"
    }

    fun maskForDisplay(canonicalOrRaw: String): String {
        val local = formatLocalDisplay(canonicalOrRaw)
        return if (local.length == 11) {
            "${local.substring(0, 4)}***${local.substring(7)}"
        } else {
            local
        }
    }
}
