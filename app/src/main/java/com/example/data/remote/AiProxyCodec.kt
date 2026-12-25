package com.example.data.remote

import com.example.domain.AiDeepScanResult
import com.example.domain.AiQuotaCache
import com.example.domain.AppLanguage
import com.example.domain.RiskVerdict
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import okio.Buffer

object AiProxyCodec {
    const val MAX_MESSAGE_LENGTH = 2000
    const val MAX_SUMMARY_LENGTH = 400
    const val MAX_BULLET_LENGTH = 160
    const val MAX_KEY_REASONS = 5
    const val MAX_SAFETY_ADVICE = 4

    private val zeroWidthAlwaysStrip = charArrayOf('\u200B', '\uFEFF', '\u2060', '\u00AD')
    private val joinerChars = charArrayOf('\u200C', '\u200D')

    fun sanitizeMessageForProxy(raw: String): String {
        return stripControlChars(raw, preserveNewlines = false).trim()
    }

    fun sanitizePlainText(raw: String, maxLength: Int): String {
        val cleaned = stripControlChars(raw, preserveNewlines = false)
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (cleaned.length <= maxLength) cleaned else cleaned.take(maxLength).trimEnd()
    }

    fun encodeRequestJson(
        messageText: String,
        localScore: Int,
        localFlagIds: List<String>,
        language: AppLanguage
    ): String {
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginObject()
            writer.name("messageText").value(messageText)
            writer.name("localScore").value(localScore.coerceIn(0, 100))
            writer.name("localFlagIds")
            writer.beginArray()
            for (flagId in localFlagIds.distinct().take(20)) {
                val safeId = sanitizePlainText(flagId, 64)
                if (safeId.isNotEmpty()) {
                    writer.value(safeId)
                }
            }
            writer.endArray()
            writer.name("language").value(language.code)
            writer.endObject()
        }
        return buffer.readUtf8()
    }

    fun parseResponseJson(rawJson: String): AiDeepScanResult? {
        if (rawJson.isBlank()) return null

        return runCatching {
            val buffer = Buffer().writeUtf8(rawJson)
            val reader = JsonReader.of(buffer)
            reader.isLenient = false

            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) return null

            var verdict: RiskVerdict? = null
            var score: Int? = null
            var summary = ""
            val keyReasons = mutableListOf<String>()
            val safetyAdvice = mutableListOf<String>()
            var remainingQuota = 0
            var resetAt = ""

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "aiVerdict" -> {
                        if (reader.peek() == JsonReader.Token.STRING) {
                            verdict = parseStrictVerdict(reader.nextString())
                            if (verdict == null) return null
                        } else {
                            reader.skipValue()
                            return null
                        }
                    }

                    "aiRiskScore" -> {
                        if (reader.peek() == JsonReader.Token.NUMBER) {
                            val numeric = reader.nextDouble()
                            if (numeric.isNaN() || numeric.isInfinite()) return null
                            score = numeric.toInt().coerceIn(0, 100)
                        } else {
                            reader.skipValue()
                            return null
                        }
                    }

                    "summary" -> {
                        if (reader.peek() == JsonReader.Token.STRING) {
                            summary = sanitizePlainText(reader.nextString(), MAX_SUMMARY_LENGTH)
                        } else {
                            reader.skipValue()
                        }
                    }

                    "keyReasons" -> {
                        readBoundedStringList(reader, MAX_KEY_REASONS, MAX_BULLET_LENGTH, keyReasons)
                    }

                    "safetyAdvice" -> {
                        readBoundedStringList(reader, MAX_SAFETY_ADVICE, MAX_BULLET_LENGTH, safetyAdvice)
                    }

                    "remainingQuota" -> {
                        if (reader.peek() == JsonReader.Token.NUMBER) {
                            val q = reader.nextDouble()
                            if (!q.isNaN() && !q.isInfinite()) {
                                remainingQuota = q.toInt().coerceIn(0, AiQuotaCache.DEFAULT_MONTHLY_LIMIT)
                            }
                        } else {
                            reader.skipValue()
                        }
                    }

                    "resetAt" -> {
                        if (reader.peek() == JsonReader.Token.STRING) {
                            resetAt = sanitizePlainText(reader.nextString(), 40)
                        } else {
                            reader.skipValue()
                        }
                    }

                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            val validVerdict = verdict ?: return null
            val validScore = score ?: return null

            AiDeepScanResult(
                aiVerdict = validVerdict,
                aiRiskScore = validScore,
                summary = summary,
                keyReasons = keyReasons.toList(),
                safetyAdvice = safetyAdvice.toList(),
                remainingQuota = remainingQuota,
                resetAt = resetAt
            )
        }.getOrNull()
    }

    fun parseErrorResetAt(rawJson: String): String? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val buffer = Buffer().writeUtf8(rawJson)
            val reader = JsonReader.of(buffer)
            if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) return null
            var resetAt: String? = null
            reader.beginObject()
            while (reader.hasNext()) {
                if (reader.nextName() == "resetAt" && reader.peek() == JsonReader.Token.STRING) {
                    resetAt = sanitizePlainText(reader.nextString(), 40).takeIf { it.isNotBlank() }
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
            resetAt
        }.getOrNull()
    }

    fun parseStrictVerdict(raw: String): RiskVerdict? = when (raw.trim()) {
        "SAFE" -> RiskVerdict.SAFE
        "SUSPICIOUS" -> RiskVerdict.SUSPICIOUS
        "HIGH_RISK" -> RiskVerdict.HIGH_RISK
        else -> null
    }

    private fun readBoundedStringList(
        reader: JsonReader,
        maxItems: Int,
        maxItemLength: Int,
        out: MutableList<String>
    ) {
        if (reader.peek() != JsonReader.Token.BEGIN_ARRAY) {
            reader.skipValue()
            return
        }
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() == JsonReader.Token.STRING && out.size < maxItems) {
                val item = sanitizePlainText(reader.nextString(), maxItemLength)
                if (item.isNotEmpty()) {
                    out += item
                }
            } else {
                reader.skipValue()
            }
        }
        reader.endArray()
    }

    private fun stripControlChars(input: String, preserveNewlines: Boolean): String {
        val sb = StringBuilder(input.length)
        for (i in input.indices) {
            val ch = input[i]
            if (ch in zeroWidthAlwaysStrip) continue
            if (ch in joinerChars) {
                val prev = input.getOrNull(i - 1)
                val next = input.getOrNull(i + 1)
                val isIndic = (prev != null && (prev.code in 0x0D80..0x0DFF || prev.code in 0x0B80..0x0BFF)) ||
                    (next != null && (next.code in 0x0D80..0x0DFF || next.code in 0x0B80..0x0BFF))
                if (isIndic) sb.append(ch)
                continue
            }
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> {
                    sb.append(if (preserveNewlines && ch == '\n') '\n' else ' ')
                }
                ch.code < 0x20 || ch.code == 0x7F -> continue
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
