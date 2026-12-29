package com.morezageek.swiftsms.util

object OtpExtractor {

    private val keywordPatterns = listOf(
        // Persian OTP patterns: کد تایید، رمز یکبار مصرف، رمز پویا، کد ورود، کد فعال‌سازی
        Regex("""(?:کد|رمز)(?:[\s:：\-]+[^\s\d:：\-]+){0,3}[\s:：\-]+(?<!\d)([0-9]{4,8})(?!\d)"""),
        // English OTP patterns: code, otp, pin, verification, passcode, password
        Regex("""(?i)(?:code|otp|pin|passcode|verification|verify|token|password)(?:[\s:：\-]+(?:is|your|for|code|number))*[\s:：\-]+(?<!\d)([0-9]{4,8})(?!\d)"""),
        // Code before keyword
        Regex("""(?<!\d)([0-9]{4,8})(?!\d)[\s\-]+(?:is your|کد|رمز)""", RegexOption.IGNORE_CASE),
        // G-123456 style Google verification codes
        Regex("""\bG-([0-9]{6})\b""")
    )

    private val standaloneCodeRegex = Regex("""(?<!\d)([0-9]{4,8})(?!\d)""")

    private val otpHintWords = listOf(
        "کد", "رمز", "تایید", "تأیید", "ورود", "پویا", "فعال", "یکبار",
        "code", "otp", "verify", "verification", "pin", "passcode", "login", "auth"
    )

    /**
     * Extracts a likely verification/OTP code (4-8 digits) from Persian or English SMS text.
     */
    fun extractOtp(body: String): String? {
        if (body.isBlank()) return null
        val normalized = PhoneNumberMatcher.toLatinDigits(body)

        for (pattern in keywordPatterns) {
            val match = pattern.find(normalized)
            if (match != null) {
                return match.groupValues[1]
            }
        }

        val lower = normalized.lowercase()
        val hasHint = otpHintWords.any { lower.contains(it) }
        if (hasHint) {
            val candidate = standaloneCodeRegex.findAll(normalized)
                .map { it.groupValues[1] }
                .firstOrNull { code ->
                    // Avoid matching common years like 2025/2026/1404/1405 unless nothing else
                    code !in setOf("1403", "1404", "1405", "1406", "2024", "2025", "2026", "2027")
                }
            if (candidate != null) return candidate
        }
        return null
    }
}
