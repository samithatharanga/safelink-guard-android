package com.example.domain

/**
 * Client-side pre-check that warns users before sending potential OTPs, PINs,
 * card/bank account numbers, or national ID numbers to the optional AI proxy.
 */
object SensitiveInputChecker {

    private val otpContextCodeRegex = Regex(
        """(?i)(?:otp|pin|passcode|password|code|cvv|verification|verify|secret|රහස්‍ය|පින්|මුරපද|ரகசிய|பின்|கடவுச்சொல்)\D{0,18}\b(\d{4,8})\b|\b(\d{4,8})\b\D{0,18}(?:otp|pin|passcode|code|eka|number|anuppunga)"""
    )

    private val longDigitSequenceRegex = Regex(
        """(?<!\d)(?:\d[\s\-]?){12,19}(?!\d)"""
    )

    private val oldNicRegex = Regex("""(?i)\b\d{9}[vx]\b""")

    private val urlPrefixRegex = Regex("""(?i)\bhttps?://\S+""")

    fun containsPotentialSensitiveDigits(text: String): Boolean {
        if (text.isBlank()) return false
        val withoutUrls = urlPrefixRegex.replace(text, " ")
        return otpContextCodeRegex.containsMatchIn(withoutUrls) ||
            longDigitSequenceRegex.containsMatchIn(withoutUrls) ||
            oldNicRegex.containsMatchIn(withoutUrls)
    }

    fun redactSensitiveDigits(text: String): String {
        if (text.isBlank()) return text

        // Protect URLs from accidental redaction by temporarily indexing them
        val urlMatches = urlPrefixRegex.findAll(text).toList()
        val placeholders = mutableListOf<Pair<String, String>>()
        var working = text
        urlMatches.reversed().forEachIndexed { idx, match ->
            val token = "__URL_SAFE_TOKEN_${idx}__"
            placeholders += token to match.value
            working = working.replaceRange(match.range, token)
        }

        working = otpContextCodeRegex.replace(working) { match ->
            val g1 = match.groups[1]
            val g2 = match.groups[2]
            val full = match.value
            when {
                g1 != null -> {
                    val relStart = g1.range.first - match.range.first
                    val relEnd = g1.range.last - match.range.first + 1
                    full.replaceRange(relStart, relEnd, "[REDACTED]")
                }
                g2 != null -> {
                    val relStart = g2.range.first - match.range.first
                    val relEnd = g2.range.last - match.range.first + 1
                    full.replaceRange(relStart, relEnd, "[REDACTED]")
                }
                else -> full
            }
        }

        working = longDigitSequenceRegex.replace(working) { match ->
            val digitsOnly = match.value.count { it.isDigit() }
            if (digitsOnly >= 12) "[REDACTED]" else match.value
        }

        working = oldNicRegex.replace(working, "[REDACTED]")

        for ((token, originalUrl) in placeholders) {
            working = working.replace(token, originalUrl)
        }

        return working
    }
}
