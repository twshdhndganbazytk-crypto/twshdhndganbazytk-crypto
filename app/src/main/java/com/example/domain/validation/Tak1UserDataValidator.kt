package com.example.domain.validation

import com.example.domain.activation.Tak1PhoneNormalizer

data class ValidationResult(
    val isValid: Boolean,
    val normalizedValue: String,
    val errorMessage: String? = null
)

/**
 * Centralized validator for Persian user full name and 11-digit Iranian mobile numbers.
 * Enforces strict Iranian standards across all screens:
 * - Mobile: Exactly 11 digits starting with 09 (supports ASCII, Persian ۰-۹, Arabic-Indic ٠-٩).
 * - Name: Standard Persian alphabet only (2-50 chars), normalizes ي/ی and ك/ک, rejects Latin and digits.
 */
object Tak1UserDataValidator {

    private val STRICT_11_DIGIT_IRAN_MOBILE_REGEX = Regex("^09\\d{9}$")

    fun validateIranMobile(rawPhone: String): ValidationResult {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(
                isValid = false,
                normalizedValue = "",
                errorMessage = "لطفاً شماره تماس خود را وارد کنید."
            )
        }

        for (ch in trimmed) {
            val isDigit = (ch in '0'..'9') || (ch in '\u06F0'..'\u06F9') || (ch in '\u0660'..'\u0669')
            if (!isDigit) {
                return ValidationResult(
                    isValid = false,
                    normalizedValue = "",
                    errorMessage = "شماره تماس فقط باید شامل ارقام عددی باشد."
                )
            }
        }

        val ascii = Tak1PhoneNormalizer.normalizeDigitsOnly(trimmed)
        if (ascii.length != 11) {
            return ValidationResult(
                isValid = false,
                normalizedValue = ascii,
                errorMessage = "شماره تماس باید دقیقاً ۱۱ رقم باشد."
            )
        }

        if (!ascii.startsWith("09")) {
            return ValidationResult(
                isValid = false,
                normalizedValue = ascii,
                errorMessage = "شماره تماس باید با ۰۹ شروع شود."
            )
        }

        if (!STRICT_11_DIGIT_IRAN_MOBILE_REGEX.matches(ascii)) {
            return ValidationResult(
                isValid = false,
                normalizedValue = ascii,
                errorMessage = "شماره تماس ۱۱ رقمی نامعتبر است."
            )
        }

        return ValidationResult(
            isValid = true,
            normalizedValue = ascii,
            errorMessage = null
        )
    }

    fun validatePersianName(rawName: String): ValidationResult {
        val normalized = rawName.trim()
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ى', 'ی')
            .replace(Regex("\\s+"), " ")

        if (normalized.isBlank()) {
            return ValidationResult(
                isValid = false,
                normalizedValue = "",
                errorMessage = "لطفاً نام و نام خانوادگی خود را وارد کنید."
            )
        }

        if (normalized.length < 2) {
            return ValidationResult(
                isValid = false,
                normalizedValue = normalized,
                errorMessage = "نام و نام خانوادگی باید حداقل ۲ کاراکتر باشد."
            )
        }

        if (normalized.length > 50) {
            return ValidationResult(
                isValid = false,
                normalizedValue = normalized,
                errorMessage = "نام و نام خانوادگی نباید بیش از ۵۰ کاراکتر باشد."
            )
        }

        for (ch in normalized) {
            val isLatin = ch in 'a'..'z' || ch in 'A'..'Z'
            val isDigit = ch in '0'..'9' || ch in '\u06F0'..'\u06F9' || ch in '\u0660'..'\u0669'
            if (isLatin || isDigit) {
                return ValidationResult(
                    isValid = false,
                    normalizedValue = normalized,
                    errorMessage = "لطفاً نام را فقط با حروف فارسی و بدون عدد یا حروف انگلیسی وارد کنید."
                )
            }

            val isAllowedChar = ch == ' ' || ch == '\u200C' || ch == '\u200F' ||
                (ch in '\u0621'..'\u064A') || (ch in '\u067E'..'\u06AF') ||
                ch == 'چ' || ch == 'پ' || ch == 'گ' || ch == 'ژ' || ch == 'ک' || ch == 'ی' ||
                ch == 'آ' || ch == 'أ' || ch == 'إ' || ch == 'ؤ' || ch == 'ة' || ch == 'ء' || ch == 'ئ'

            if (!isAllowedChar) {
                return ValidationResult(
                    isValid = false,
                    normalizedValue = normalized,
                    errorMessage = "نام و نام خانوادگی فقط باید شامل حروف فارسی باشد."
                )
            }
        }

        return ValidationResult(
            isValid = true,
            normalizedValue = normalized,
            errorMessage = null
        )
    }
}
