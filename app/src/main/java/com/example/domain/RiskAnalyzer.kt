package com.example.domain

import java.util.Locale

/**
 * Pure-Kotlin, deterministic heuristic phishing and scam risk analyzer.
 * Runs 100% locally on-device with zero network or API dependencies.
 */
object RiskAnalyzer {

    private val zeroWidthAlwaysSuspicious = charArrayOf('\u200B', '\uFEFF', '\u2060', '\u00AD')
    private val joinerChars = charArrayOf('\u200C', '\u200D')

    private val shortenerDomains = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "rb.gy", "is.gd", "cutt.ly",
        "ow.ly", "shorturl.at", "s.id", "tiny.cc", "rebrand.ly", "buff.ly",
        "lnkd.in", "clk.im", "tr.ee", "v.gd", "short.io", "bl.ink", "t.ly"
    )

    private val highRiskTlds = setOf(
        "xyz", "top", "click", "loan", "win", "gq", "tk", "ml", "cf", "ga",
        "buzz", "work", "icu", "cam", "rest", "cfd", "sbs", "monster",
        "vip", "club", "online", "site", "pw", "quest", "shop", "live"
    )

    private data class BrandRule(
        val id: String,
        val displayName: String,
        val keywords: List<String>,
        val officialDomains: List<String>
    )

    private val brandRules = listOf(
        BrandRule(
            id = "boc",
            displayName = "Bank of Ceylon (BOC)",
            keywords = listOf("bank of ceylon", "boc"),
            officialDomains = listOf("boc.lk")
        ),
        BrandRule(
            id = "combank",
            displayName = "Commercial Bank",
            keywords = listOf("commercial bank", "combank"),
            officialDomains = listOf("combank.lk", "combankdigital.com")
        ),
        BrandRule(
            id = "sampath",
            displayName = "Sampath Bank",
            keywords = listOf("sampath bank", "sampath", "vishwa"),
            officialDomains = listOf("sampath.lk", "sampathvishwa.com")
        ),
        BrandRule(
            id = "hnb",
            displayName = "HNB",
            keywords = listOf("hatton national", "hnb"),
            officialDomains = listOf("hnb.net", "hnb.lk")
        ),
        BrandRule(
            id = "peoples",
            displayName = "People's Bank",
            keywords = listOf("people's bank", "peoples bank"),
            officialDomains = listOf("peoplesbank.lk")
        ),
        BrandRule(
            id = "seylan",
            displayName = "Seylan Bank",
            keywords = listOf("seylan"),
            officialDomains = listOf("seylan.lk")
        ),
        BrandRule(
            id = "nsb",
            displayName = "NSB",
            keywords = listOf("national savings bank", "nsb"),
            officialDomains = listOf("nsb.lk")
        ),
        BrandRule(
            id = "dialog",
            displayName = "Dialog",
            keywords = listOf("dialog axiata", "dialog"),
            officialDomains = listOf("dialog.lk")
        ),
        BrandRule(
            id = "mobitel",
            displayName = "SLT-Mobitel",
            keywords = listOf("slt-mobitel", "slt mobitel", "mobitel", "slt"),
            officialDomains = listOf("mobitel.lk", "slt.lk", "sltmobitel.lk")
        ),
        BrandRule(
            id = "slpost",
            displayName = "Sri Lanka Post",
            keywords = listOf("sri lanka post", "sl post", "slpost"),
            officialDomains = listOf("slpost.gov.lk")
        ),
        BrandRule(
            id = "dhl",
            displayName = "DHL",
            keywords = listOf("dhl"),
            officialDomains = listOf("dhl.com", "dhl.lk")
        ),
        BrandRule(
            id = "fedex",
            displayName = "FedEx",
            keywords = listOf("fedex"),
            officialDomains = listOf("fedex.com")
        ),
        BrandRule(
            id = "paypal",
            displayName = "PayPal",
            keywords = listOf("paypal"),
            officialDomains = listOf("paypal.com")
        ),
        BrandRule(
            id = "amazon",
            displayName = "Amazon",
            keywords = listOf("amazon"),
            officialDomains = listOf("amazon.com", "amazon.in", "amazon.co.uk", "amzn.to")
        ),
        BrandRule(
            id = "daraz",
            displayName = "Daraz",
            keywords = listOf("daraz"),
            officialDomains = listOf("daraz.lk", "daraz.com")
        ),
        BrandRule(
            id = "whatsapp",
            displayName = "WhatsApp",
            keywords = listOf("whatsapp"),
            officialDomains = listOf("whatsapp.com", "wa.me")
        ),
        BrandRule(
            id = "telegram",
            displayName = "Telegram",
            keywords = listOf("telegram"),
            officialDomains = listOf("telegram.org", "t.me")
        ),
        BrandRule(
            id = "sbi",
            displayName = "SBI",
            keywords = listOf("state bank of india", "sbi"),
            officialDomains = listOf("sbi.co.in", "onlinesbi.sbi")
        ),
        BrandRule(
            id = "hdfc",
            displayName = "HDFC Bank",
            keywords = listOf("hdfc"),
            officialDomains = listOf("hdfcbank.com")
        )
    )

    private val credentialKeywords = listOf(
        // English
        "otp", "one time password", "one-time password", "pin number", "atm pin",
        "cvv", "card number", "password", "passcode", "secret code", "security code",
        "update kyc", "kyc", "verify your account", "verify account", "bank details",
        "login details", "confirm your pin", "share code", "enter your pin",
        // Sinhala
        "රහස්‍ය අංකය", "මුරපදය", "පින් අංකය", "කාඩ් අංකය", "බැංකු ගිණුම",
        "ගිණුම තහවුරු", "ගිණුම් විස්තර",
        // Singlish
        "otp eka", "pin eka", "password eka", "card eka", "account eka verify",
        "bank details", "code eka ewanna", "number eka ewanna",
        // Tamil
        "ரகசிய எண்", "கடவுச்சொல்", "பின் எண்", "வங்கி கணக்கு", "அட்டை எண்",
        "கணக்கை உறுதி", "கணக்கு விவரம்",
        // Tanglish
        "otp anuppunga", "pin number", "password sollunga", "kyc update",
        "code anuppu", "bank details"
    )

    private val urgencyKeywords = listOf(
        // English
        "urgent", "immediately", "within 24 hours", "within 12 hours", "act now",
        "suspended", "blocked", "frozen", "deactivated", "expired", "final notice",
        "last warning", "legal action", "penalty", "account will be closed",
        "avoid suspension", "confirm immediately",
        // Sinhala
        "වහාම", "අදම", "අවහිර කරනු ලැබේ", "අත්හිටුවා ඇත", "අවසන් නිවේදනය",
        "පැය 24", "හදිසි", "අවලංගු වේ",
        // Singlish
        "wahama", "adama", "ikmanata", "block wenawa", "suspend wenawa",
        "last warning", "account eka block",
        // Tamil
        "உடனடியாக", "அவசரம்", "முடக்கப்படும்", "நிறுத்தப்படும்", "இறுதி எச்சரிக்கை",
        "24 மணி நேரத்தில்", "தடை செய்யப்படும்",
        // Tanglish
        "udanadiyaga", "avasaram", "block agum", "suspend agum"
    )

    private val deliveryKeywords = listOf(
        // English
        "customs fee", "delivery fee", "redelivery", "parcel held", "package pending",
        "incomplete address", "pay small fee", "postage fee", "courier fee",
        "shipping fee", "parcel could not be delivered", "warehouse", "clearance fee",
        // Sinhala
        "පාර්සලය", "තැපැල් ගාස්තු", "රේගු ගාස්තු", "ලිපිනය සම්පූර්ණ", "බෙදාහැරීමේ ගාස්තු",
        // Singlish
        "parcel eka", "postage fee", "customs gewanna", "delivery fee", "address eka update",
        // Tamil
        "பார்சல்", "சுங்க கட்டணம்", "தபால் கட்டணம்", "டெலிவரி கட்டணம்", "முகவரி சரிபார்க்க",
        // Tanglish
        "parcel vanthu", "delivery charge", "customs fee"
    )

    private val jobPrizeKeywords = listOf(
        // English
        "earn daily", "work from home", "part time job", "part-time job", "daily income",
        "telegram task", "whatsapp job", "won a prize", "lucky winner", "claim reward",
        "claim your prize", "free gift", "crypto bonus", "double your money",
        "registration fee", "easy money", "guaranteed profit",
        // Sinhala
        "දිනපතා ආදායම්", "රැකියා අවස්ථා", "ත්‍යාගයක් දිනා", "මුදල් දිනා", "ලියාපදිංචි ගාස්තු",
        // Singlish
        "daily earn", "gedara idan", "part time", "salli dinanna", "dinuma ganna",
        "register wenna",
        // Tamil
        "தினசரி வருமானம்", "வீட்டில் இருந்து வேலை", "பரிசு வென்றுள்ளீர்கள்",
        "லக்கி வின்னர்", "பதிவு கட்டணம்",
        // Tanglish
        "veetla irunthu velai", "daily income", "prize win", "registration fee"
    )

    private val urlCandidateRegex = Regex(
        """(?i)\b(?:(?:https?|hxxps?|h\*\*ps?)://|www\.)[^\s<>"{}|\\^`]+|(?:[a-z0-9-]+(?:\[\.\]|\(\.\)|\{\.\}|\[dot\]|\.))+[a-z]{2,24}(?::\d{2,5})?(?:/[^\s<>"{}|\\^`]*)?|\b(?:\d{1,3}\.){3}\d{1,3}(?::\d{2,5})?(?:/[^\s<>"{}|\\^`]*)?"""
    )

    private val ipv4Regex = Regex("""^(?:\d{1,3}\.){3}\d{1,3}$""")

    fun analyze(
        rawInput: String,
        sourceType: ScanSourceType = ScanSourceType.MESSAGE,
        nowMillis: Long = System.currentTimeMillis()
    ): RiskAnalysisResult {
        if (rawInput.isBlank()) {
            return RiskAnalysisResult(
                inputText = rawInput,
                score = 0,
                verdict = RiskVerdict.SAFE,
                extractedUrls = emptyList(),
                extractedLinks = emptyList(),
                flags = emptyList(),
                sourceType = sourceType,
                analyzedAtMillis = nowMillis
            )
        }

        val flags = mutableListOf<RiskFlag>()
        val zeroWidthDetected = detectSuspiciousZeroWidth(rawInput)
        if (zeroWidthDetected != null) {
            flags += RiskFlag(
                id = "zero_width_obfuscation",
                severity = FlagSeverity.HIGH,
                titleEn = "Hidden Zero-Width Characters",
                titleSi = "සැඟවුණු අදෘශ්‍යමාන අකුරු",
                titleTa = "மறைக்கப்பட்ட பூஜ்ஜிய-அகல எழுத்துகள்",
                explanationEn = "This message hides invisible characters inside text or links. Scammers use this trick to bypass security filters.",
                explanationSi = "මෙම පණිවිඩයේ පෙළ හෝ සබැඳි තුළ නොපෙනෙන අකුරු සඟවා ඇත. ආරක්ෂක පෙරහන් මග හැරීමට වංචාකරුවන් මෙය භාවිතා කරයි.",
                explanationTa = "இந்தச் செய்தியில் உரை அல்லது இணைப்புகளுக்குள் கண்ணுக்குத் தெரியாத எழுத்துகள் மறைக்கப்பட்டுள்ளன. பாதுகாப்பு வடிகட்டிகளைத் தவிர்க்க மோசடியாளர்கள் இதைப் பயன்படுத்துகின்றனர்.",
                matchedText = zeroWidthDetected
            )
        }

        // Strip all invisible/zero-width chars before URL extraction & keyword matching
        // (preserving normal spacing).
        val sanitizedInput = stripZeroWidthForAnalysis(rawInput)
        val extractedLinks = extractLinks(sanitizedInput)
        val extractedUrls = extractedLinks.map { it.normalizedUrl }.distinct()

        if (extractedLinks.any { it.wasDefanged }) {
            val sample = extractedLinks.first { it.wasDefanged }.rawText
            flags += RiskFlag(
                id = "defanged_url",
                severity = FlagSeverity.MEDIUM,
                titleEn = "Disguised Link Formatting",
                titleSi = "වෙනස් කළ සබැඳි ආකෘතිය",
                titleTa = "மாற்றப்பட்ட இணைப்பு வடிவம்",
                explanationEn = "The link uses disguised brackets or 'hxxp' notation (like [.] or hxxps://). Always verify the domain before opening.",
                explanationSi = "මෙම සබැඳියේ [.] හෝ hxxps:// වැනි වෙනස් කළ ආකෘතියක් භාවිතා කර ඇත. විවෘත කිරීමට පෙර වෙබ් ලිපිනය හොඳින් පරීක්ෂා කරන්න.",
                explanationTa = "இந்த இணைப்பில் [.] அல்லது hxxps:// போன்ற மாற்றப்பட்ட வடிவம் உள்ளது. திறப்பதற்கு முன் இணைய முகவரியை உறுதிப்படுத்தவும்.",
                matchedText = sample
            )
        }

        // Language-independent URL & domain checks
        analyzeUrlTechnicalFlags(extractedLinks, sourceType, flags)

        // Language-aware content checks
        val lowerText = sanitizedInput.lowercase(Locale.ROOT)

        findFirstKeywordMatch(sanitizedInput, lowerText, credentialKeywords)?.let { matched ->
            flags += RiskFlag(
                id = "credential_request",
                severity = FlagSeverity.HIGH,
                titleEn = "Asks for OTP, PIN, or Account Details",
                titleSi = "OTP, PIN හෝ ගිණුම් විස්තර ඉල්ලයි",
                titleTa = "OTP, PIN அல்லது கணக்கு விவரங்களைக் கேட்கிறது",
                explanationEn = "Real banks and official services never ask for your OTP, PIN, password, or card details via a message link.",
                explanationSi = "සැබෑ බැංකු හෝ නිල ආයතන කිසි විටෙක පණිවිඩ සබැඳියක් හරහා ඔබගේ OTP, PIN, මුරපද හෝ කාඩ්පත් විස්තර ඉල්ලන්නේ නැත.",
                explanationTa = "உண்மையான வங்கிகளும் அதிகாரப்பூர்வ நிறுவனங்களும் குறுஞ்செய்தி இணைப்பு மூலம் உங்கள் OTP, PIN, கடவுச்சொல் அல்லது அட்டை விவரங்களைக் கேட்க மாட்டார்கள்.",
                matchedText = matched
            )
        }

        findFirstKeywordMatch(sanitizedInput, lowerText, urgencyKeywords)?.let { matched ->
            flags += RiskFlag(
                id = "urgency_pressure",
                severity = FlagSeverity.MEDIUM,
                titleEn = "Urgency or Account Threat Language",
                titleSi = "හදිසි බවක් හෝ ගිණුම් අවදානමක් පෙන්වයි",
                titleTa = "அவசரம் அல்லது கணக்கு முடக்க அச்சுறுத்தல்",
                explanationEn = "Scammers create panic about account suspension or deadlines so you tap quickly without checking.",
                explanationSi = "ඔබ සිතා බැලීමට පෙර ඉක්මනින් සබැඳිය ක්ලික් කිරීමට පෙළඹවීම සඳහා ගිණුම අවහිර වන බව පවසා බිය ගන්වයි.",
                explanationTa = "நீங்கள் சரிபார்க்காமல் அவசரமாக இணைப்பைத் தட்ட வேண்டும் என்பதற்காகக் கணக்கு முடக்கப்படும் என அச்சுறுத்துகின்றனர்.",
                matchedText = matched
            )
        }

        findFirstKeywordMatch(sanitizedInput, lowerText, deliveryKeywords)?.let { matched ->
            flags += RiskFlag(
                id = "fake_delivery_fee",
                severity = FlagSeverity.MEDIUM,
                titleEn = "Suspicious Parcel or Fee Request",
                titleSi = "සැකසහිත පාර්සල් හෝ ගාස්තු ඉල්ලීමක්",
                titleTa = "சந்தேகத்திற்கிடமான பார்சல் அல்லது கட்டணக் கோரிக்கை",
                explanationEn = "Fake courier messages claim a package is held and ask for a small customs or redelivery fee to steal card info.",
                explanationSi = "පාර්සලයක් රඳවා ඇති බව පවසා කුඩා ගාස්තුවක් ගෙවන ලෙස ඉල්ලමින් බැංකු කාඩ්පත් විස්තර සොරා ගැනීමට උත්සාහ කරයි.",
                explanationTa = "பார்சல் நிறுத்தப்பட்டுள்ளதாகக் கூறி சிறிய கட்டணம் செலுத்தச் சொல்லி அட்டை விவரங்களைத் திருடும் போலி செய்தியாக இருக்கலாம்.",
                matchedText = matched
            )
        }

        findFirstKeywordMatch(sanitizedInput, lowerText, jobPrizeKeywords)?.let { matched ->
            flags += RiskFlag(
                id = "job_prize_lure",
                severity = FlagSeverity.HIGH,
                titleEn = "Unrealistic Job, Prize, or Bonus Offer",
                titleSi = "අසාමාන්‍ය රැකියා, ත්‍යාග හෝ මුදල් පොරොන්දු",
                titleTa = "நம்பத்தகாத வேலை, பரிசு அல்லது போனஸ் சலுகை",
                explanationEn = "Promises of easy daily income, WhatsApp/Telegram tasks, or surprise prizes are common financial scam traps.",
                explanationSi = "පහසුවෙන් දිනපතා මුදල් ඉපයීම්, WhatsApp/Telegram රැකියා හෝ ත්‍යාග පොරොන්දු බොහෝ විට මුදල් වංචා වේ.",
                explanationTa = "எளிதான தினசரி வருமானம், WhatsApp/Telegram வேலைகள் அல்லது பரிசு வாக்குறுதிகள் பொதுவான நிதி மோசடிகள் ஆகும்.",
                matchedText = matched
            )
        }

        // Brand impersonation check paired with extracted domains
        detectBrandImpersonation(sanitizedInput, lowerText, extractedLinks)?.let { flag ->
            flags += flag
        }

        val uniqueFlags = flags.distinctBy { it.id }
        val totalScore = computeTotalScore(uniqueFlags)
        val verdict = when {
            totalScore >= 60 -> RiskVerdict.HIGH_RISK
            totalScore >= 25 -> RiskVerdict.SUSPICIOUS
            else -> RiskVerdict.SAFE
        }

        return RiskAnalysisResult(
            inputText = rawInput,
            score = totalScore,
            verdict = verdict,
            extractedUrls = extractedUrls,
            extractedLinks = extractedLinks,
            flags = uniqueFlags,
            sourceType = sourceType,
            analyzedAtMillis = nowMillis
        )
    }

    private fun computeTotalScore(flags: List<RiskFlag>): Int {
        var sum = 0
        for (flag in flags) {
            val weight = when (flag.id) {
                "raw_ip_url" -> 45
                "at_obfuscation" -> 60
                "punycode_homograph" -> 35
                "url_shortener" -> 28
                "high_risk_tld" -> 24
                "non_https_link" -> 25
                "deceptive_subdomain" -> 32
                "risky_uri_scheme" -> 40
                "defanged_url" -> 26
                "zero_width_obfuscation" -> 30
                "credential_request" -> 38
                "urgency_pressure" -> 22
                "fake_delivery_fee" -> 25
                "job_prize_lure" -> 32
                "brand_impersonation" -> 42
                else -> flag.severity.weight
            }
            sum += weight
        }
        return sum.coerceIn(0, 100)
    }

    private fun detectSuspiciousZeroWidth(text: String): String? {
        for (i in text.indices) {
            val ch = text[i]
            if (ch in zeroWidthAlwaysSuspicious) {
                val start = (i - 6).coerceAtLeast(0)
                val end = (i + 7).coerceAtMost(text.length)
                return text.substring(start, end)
            }
            if (ch in joinerChars) {
                val prev = text.getOrNull(i - 1)
                val next = text.getOrNull(i + 1)
                val isSinhalaJoiner = (prev != null && prev.code in 0x0D80..0x0DFF) ||
                    (next != null && next.code in 0x0D80..0x0DFF)
                val isTamilJoiner = (prev != null && prev.code in 0x0B80..0x0BFF) ||
                    (next != null && next.code in 0x0B80..0x0BFF)
                if (!isSinhalaJoiner && !isTamilJoiner) {
                    val start = (i - 6).coerceAtLeast(0)
                    val end = (i + 7).coerceAtMost(text.length)
                    return text.substring(start, end)
                }
            }
        }
        return null
    }

    private fun stripZeroWidthForAnalysis(text: String): String {
        val sb = StringBuilder(text.length)
        for (i in text.indices) {
            val ch = text[i]
            if (ch in zeroWidthAlwaysSuspicious) continue
            if (ch in joinerChars) {
                val prev = text.getOrNull(i - 1)
                val next = text.getOrNull(i + 1)
                val isIndicScript = (prev != null && (prev.code in 0x0D80..0x0DFF || prev.code in 0x0B80..0x0BFF)) ||
                    (next != null && (next.code in 0x0D80..0x0DFF || next.code in 0x0B80..0x0BFF))
                if (isIndicScript) {
                    sb.append(ch)
                }
                continue
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    internal fun extractLinks(text: String): List<ExtractedLinkInfo> {
        val results = mutableListOf<ExtractedLinkInfo>()
        val trimmed = text.trim()

        // Check special non-http QR/URI schemes first
        val specialSchemeRegex = Regex("""(?i)\b(javascript|data|smsto|sms|tel|upi|bitcoin):[^\s]+""")
        specialSchemeRegex.findAll(trimmed).forEach { match ->
            val raw = match.value.trimEnd('.', ',', ';', ')', ']', '!', '?')
            val scheme = raw.substringBefore(':').lowercase(Locale.ROOT)
            results += ExtractedLinkInfo(
                rawText = raw,
                normalizedUrl = raw,
                domain = scheme,
                scheme = scheme,
                wasDefanged = false
            )
        }

        // Also handle explicit userinfo @ links like https://trusted.com@evil.xyz/path
        val atUrlRegex = Regex("""(?i)\b(?:https?|hxxps?|h\*\*ps?)://[^\s<>"{}|\\^`]+@[^\s<>"{}|\\^`]+""")
        val seenRaw = mutableSetOf<String>()
        atUrlRegex.findAll(trimmed).forEach { match ->
            val raw = cleanTrailingPunctuation(match.value)
            seenRaw += raw
            results += parseLinkCandidate(raw)
        }

        urlCandidateRegex.findAll(trimmed).forEach { match ->
            val raw = cleanTrailingPunctuation(match.value)
            if (raw.isBlank()) return@forEach
            if (seenRaw.any { it.contains(raw) || raw.contains(it) }) return@forEach
            // Skip plain version numbers like 1.0 or decimal numbers like 250.00
            if (!raw.contains("://") && !raw.startsWith("www.", ignoreCase = true) &&
                Regex("""^\d+\.\d+$""").matches(raw)
            ) {
                return@forEach
            }
            // Skip obvious email addresses unless preceded by scheme
            val startIndex = match.range.first
            if (startIndex > 0 && trimmed[startIndex - 1] == '@' && !raw.contains("://")) {
                return@forEach
            }
            seenRaw += raw
            results += parseLinkCandidate(raw)
        }

        return results.distinctBy { it.normalizedUrl }
    }

    private fun cleanTrailingPunctuation(value: String): String {
        var s = value.trim()
        while (s.isNotEmpty() && s.last() in charArrayOf('.', ',', ';', ')', ']', '}', '!', '?', '"', '\'')) {
            s = s.dropLast(1)
        }
        return s
    }

    private fun parseLinkCandidate(raw: String): ExtractedLinkInfo {
        var normalized = raw
        var wasDefanged = false

        val defangPatterns = listOf(
            Regex("(?i)^hxxps://") to "https://",
            Regex("(?i)^hxxp://") to "http://",
            Regex("(?i)^h\\*\\*ps://") to "https://",
            Regex("(?i)^h\\*\\*p://") to "http://"
        )
        for ((pattern, replacement) in defangPatterns) {
            if (pattern.containsMatchIn(normalized)) {
                normalized = pattern.replace(normalized, replacement)
                wasDefanged = true
            }
        }

        val dotDefangRegex = Regex("""(?i)\[\.]|\(\.\)|\{\.\}|\[dot]""")
        if (dotDefangRegex.containsMatchIn(normalized)) {
            normalized = dotDefangRegex.replace(normalized, ".")
            wasDefanged = true
        }

        if (normalized.contains("[:]//")) {
            normalized = normalized.replace("[:]//", "://")
            wasDefanged = true
        }

        val scheme: String
        val withScheme = when {
            normalized.startsWith("https://", ignoreCase = true) -> {
                scheme = "https"
                "https://" + normalized.substring(8)
            }
            normalized.startsWith("http://", ignoreCase = true) -> {
                scheme = "http"
                "http://" + normalized.substring(7)
            }
            else -> {
                scheme = "unspecified"
                "https://$normalized"
            }
        }

        val authorityPart = withScheme
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')

        val hostPort = if (authorityPart.contains('@')) {
            authorityPart.substringAfterLast('@')
        } else {
            authorityPart
        }

        val domain = hostPort
            .substringBefore(':')
            .lowercase(Locale.ROOT)
            .trimEnd('.')

        return ExtractedLinkInfo(
            rawText = raw,
            normalizedUrl = if (scheme == "unspecified") normalized else withScheme,
            domain = domain,
            scheme = scheme,
            wasDefanged = wasDefanged
        )
    }

    private fun analyzeUrlTechnicalFlags(
        links: List<ExtractedLinkInfo>,
        sourceType: ScanSourceType,
        flags: MutableList<RiskFlag>
    ) {
        if (links.isEmpty()) return

        for (link in links) {
            if (link.scheme in setOf("javascript", "data", "smsto", "upi", "bitcoin")) {
                flags += RiskFlag(
                    id = "risky_uri_scheme",
                    severity = FlagSeverity.HIGH,
                    titleEn = "Executable or Payment Action Link",
                    titleSi = "ක්‍රියාත්මක වන හෝ ගෙවීම් සබැඳියක්",
                    titleTa = "செயல்பாட்டு அல்லது கட்டண இணைப்பு",
                    explanationEn = "This ${if (sourceType == ScanSourceType.QR) "QR code" else "message"} points to an action command (${link.scheme}:) that can trigger payments or scripts.",
                    explanationSi = "මෙම ${if (sourceType == ScanSourceType.QR) "QR කේතය" else "පණිවිඩය"} මුදල් ගෙවීම් හෝ විධාන ක්‍රියාත්මක කළ හැකි (${link.scheme}:) සබැඳියකට යොමු කරයි.",
                    explanationTa = "இந்த ${if (sourceType == ScanSourceType.QR) "QR குறியீடு" else "செய்தி"} கட்டணம் அல்லது கட்டளைகளை இயக்கும் (${link.scheme}:) இணைப்புக்கு அழைத்துச் செல்கிறது.",
                    matchedText = link.rawText
                )
            }

            if (link.normalizedUrl.substringAfter("://").substringBefore('/').contains('@')) {
                flags += RiskFlag(
                    id = "at_obfuscation",
                    severity = FlagSeverity.CRITICAL,
                    titleEn = "Misleading '@' Link Trick",
                    titleSi = "නොමග යවන '@' සබැඳි උපක්‍රමය",
                    titleTa = "திசைதிருப்பும் '@' இணைப்பு தந்திரம்",
                    explanationEn = "This link uses '@' to hide the real website. Your browser ignores everything before '@' and opens '${link.domain}' instead.",
                    explanationSi = "මෙම සබැඳිය සැබෑ වෙබ් අඩවිය සැඟවීමට '@' භාවිතා කරයි. ඔබේ බ්‍රව්සරය '@' ට පෙර කොටස නොසලකා '${link.domain}' විවෘත කරයි.",
                    explanationTa = "உண்மையான இணையதளத்தை மறைக்க '@' பயன்படுத்தப்பட்டுள்ளது. '@' க்கு முந்தைய பகுதியைப் புறக்கணித்து '${link.domain}' திறக்கப்படும்.",
                    matchedText = link.rawText
                )
            }

            if (ipv4Regex.matches(link.domain)) {
                flags += RiskFlag(
                    id = "raw_ip_url",
                    severity = FlagSeverity.CRITICAL,
                    titleEn = "Direct IP Address Instead of Website Name",
                    titleSi = "වෙබ් නාමයක් වෙනුවට IP ලිපිනයක් භාවිතා කරයි",
                    titleTa = "இணையதள பெயருக்குப் பதிலாக நேரடி IP முகவரி",
                    explanationEn = "Legitimate banks, couriers, and government portals use named domains, never raw IP numbers like ${link.domain}.",
                    explanationSi = "නිල බැංකු සහ ආයතන කිසි විටෙක ${link.domain} වැනි IP අංක භාවිතා නොකරයි. මෙය වංචනික සබැඳියක් විය හැක.",
                    explanationTa = "உண்மையான வங்கிகளும் சேவைகளும் ${link.domain} போன்ற IP எண்களைப் பயன்படுத்துவதில்லை; இது மோசடியாக இருக்கலாம்.",
                    matchedText = link.rawText
                )
            }

            if (link.domain.contains("xn--")) {
                flags += RiskFlag(
                    id = "punycode_homograph",
                    severity = FlagSeverity.HIGH,
                    titleEn = "Lookalike Encoded Domain (Punycode)",
                    titleSi = "ව්‍යාජ ලෙස සැකසූ වෙබ් ලිපිනයක් (Punycode)",
                    titleTa = "போலி தோற்றமுடைய குறியாக்க முகவரி (Punycode)",
                    explanationEn = "The domain contains 'xn--' encoding, which can disguise foreign characters to imitate trusted brand names.",
                    explanationSi = "විශ්වාසවන්ත ආයතනවල නම් අනුකරණය කිරීමට වෙනත් අකුරු සඟවන 'xn--' කේතනයක් මෙහි ඇත.",
                    explanationTa = "நம்பகமான நிறுவனங்களின் பெயர்களைப் போல தோற்றமளிக்க 'xn--' குறியாக்கம் இந்த முகவரியில் உள்ளது.",
                    matchedText = link.domain
                )
            }

            val cleanDomain = link.domain.removePrefix("www.")
            if (cleanDomain in shortenerDomains) {
                flags += RiskFlag(
                    id = "url_shortener",
                    severity = FlagSeverity.MEDIUM,
                    titleEn = "Shortened Link Hides Destination",
                    titleSi = "සැබෑ ගමනාන්තය සඟවන කෙටි සබැඳියක්",
                    titleTa = "உண்மையான முகவரியை மறைக்கும் குறுகிய இணைப்பு",
                    explanationEn = "Short links (${cleanDomain}) mask where the link actually goes. Avoid tapping shortened links in unexpected SMS or chat messages.",
                    explanationSi = "කෙටි සබැඳි (${cleanDomain}) මගින් ඔබ යන සැබෑ වෙබ් අඩවිය සඟවයි. නොදන්නා පණිවිඩවල ඇති කෙටි සබැඳි විවෘත නොකරන්න.",
                    explanationTa = "குறுகிய இணைப்புகள் (${cleanDomain}) உண்மையான இணையதளத்தை மறைக்கின்றன. தெரியாத செய்திகளில் உள்ள இவற்றைத் தட்ட வேண்டாம்.",
                    matchedText = link.rawText
                )
            }

            val tld = cleanDomain.substringAfterLast('.', "")
            if (tld in highRiskTlds && !ipv4Regex.matches(cleanDomain)) {
                flags += RiskFlag(
                    id = "high_risk_tld",
                    severity = FlagSeverity.MEDIUM,
                    titleEn = "High-Risk or Disposable Domain Ending (.$tld)",
                    titleSi = "අවදානම් සහිත වෙබ් අගය (.$tld)",
                    titleTa = "அதிக ஆபத்துள்ள இணையதள முடிவு (.$tld)",
                    explanationEn = "The '.$tld' domain ending is cheap or free and frequently abused in temporary scam campaigns.",
                    explanationSi = "'.$tld' වැනි අඩු වියදම් හෝ නොමිලේ ලැබෙන වෙබ් නාම බොහෝ විට තාවකාලික වංචා සඳහා යොදා ගැනේ.",
                    explanationTa = "'.$tld' போன்ற குறைந்த விலை அல்லது இலவச முகவரிகள் தற்காலிக மோசடிகளுக்கு அதிகம் பயன்படுத்தப்படுகின்றன.",
                    matchedText = cleanDomain
                )
            }

            if (link.scheme == "http") {
                flags += RiskFlag(
                    id = "non_https_link",
                    severity = FlagSeverity.MEDIUM,
                    titleEn = "Unencrypted Link (http:// instead of https://)",
                    titleSi = "ආරක්ෂිත නොවන සබැඳියක් (http://)",
                    titleTa = "பாதுகாப்பற்ற இணைப்பு (http://)",
                    explanationEn = "This link uses unencrypted HTTP without HTTPS security. Never enter passwords, OTPs, or payment details on HTTP pages.",
                    explanationSi = "මෙම සබැඳියේ HTTPS ආරක්ෂාව නොමැත. එවැනි අඩවිවල මුරපද, OTP හෝ ගෙවීම් විස්තර ඇතුළත් නොකරන්න.",
                    explanationTa = "இந்த இணைப்பில் HTTPS பாதுகாப்பு இல்லை. இதில் கடவுச்சொற்கள், OTP அல்லது கட்டண விவரங்களை ஒருபோதும் உள்ளிட வேண்டாம்.",
                    matchedText = link.rawText
                )
            }

            val domainLabels = cleanDomain.split('.').filter { it.isNotBlank() }
            val hyphenCount = cleanDomain.count { it == '-' }
            if (!ipv4Regex.matches(cleanDomain) && (hyphenCount >= 3 || domainLabels.size >= 4)) {
                flags += RiskFlag(
                    id = "deceptive_subdomain",
                    severity = FlagSeverity.HIGH,
                    titleEn = "Suspicious Multi-Part or Hyphenated Domain",
                    titleSi = "සැකසහිත දිගු හෝ ඉරි සහිත වෙබ් නාමයක්",
                    titleTa = "சந்தேகத்திற்கிடமான பல-பகுதி இணைய முகவரி",
                    explanationEn = "Scammers add extra hyphens or fake brand subdomains (like '${cleanDomain}') to make a spoofed domain look official.",
                    explanationSi = "වංචාකරුවන් නිල වෙබ් අඩවි මෙන් පෙන්වීමට '${cleanDomain}' වැනි අමතර ඉරි හෝ කොටස් එකතු කරයි.",
                    explanationTa = "அதிகாரப்பூர்வமாகத் தோன்ற '${cleanDomain}' போன்று கூடுதல் கோடுகள் அல்லது துணைப் பெயர்களை மோசடியாளர்கள் சேர்க்கிறார்கள்.",
                    matchedText = cleanDomain
                )
            }
        }
    }

    private fun detectBrandImpersonation(
        originalText: String,
        lowerText: String,
        links: List<ExtractedLinkInfo>
    ): RiskFlag? {
        if (links.isEmpty()) return null

        for (brand in brandRules) {
            val matchedKeyword = brand.keywords.firstOrNull { kw ->
                containsWordOrPhrase(lowerText, kw)
            } ?: continue

            val hasMatchingOfficialLink = links.any { link ->
                val host = link.domain.removePrefix("www.")
                brand.officialDomains.any { official ->
                    host == official || host.endsWith(".$official")
                }
            }

            if (!hasMatchingOfficialLink) {
                val suspiciousDomain = links.first().domain
                val originalSnippet = extractOriginalCaseMatch(originalText, matchedKeyword)
                return RiskFlag(
                    id = "brand_impersonation",
                    severity = FlagSeverity.CRITICAL,
                    titleEn = "Possible ${brand.displayName} Impersonation",
                    titleSi = "${brand.displayName} නාමය අනුකරණය කිරීමේ අවදානම",
                    titleTa = "${brand.displayName} போலியாகப் பயன்படுத்தப்படும் அபாயம்",
                    explanationEn = "The message mentions '$originalSnippet', but the link goes to '$suspiciousDomain' instead of an official ${brand.displayName} website (${brand.officialDomains.first()}).",
                    explanationSi = "මෙම පණිවිඩයේ '$originalSnippet' සඳහන් වුවද, සබැඳිය නිල වෙබ් අඩවිය (${brand.officialDomains.first()}) වෙනුවට '$suspiciousDomain' වෙත යොමු වේ.",
                    explanationTa = "செய்தியில் '$originalSnippet' குறிப்பிடப்பட்டுள்ளது, ஆனால் இணைப்பு அதிகாரப்பூர்வ இணையதளத்திற்கு (${brand.officialDomains.first()}) பதிலாக '$suspiciousDomain' க்கு செல்கிறது.",
                    matchedText = "$originalSnippet -> $suspiciousDomain"
                )
            }
        }
        return null
    }

    private fun findFirstKeywordMatch(
        originalText: String,
        lowerText: String,
        keywords: List<String>
    ): String? {
        for (keyword in keywords) {
            if (containsWordOrPhrase(lowerText, keyword)) {
                return extractOriginalCaseMatch(originalText, keyword)
            }
        }
        return null
    }

    private fun containsWordOrPhrase(lowerText: String, keyword: String): Boolean {
        val isAscii = keyword.all { it.code < 128 }
        return if (isAscii) {
            val escaped = Regex.escape(keyword)
            Regex("""\b$escaped\b""").containsMatchIn(lowerText)
        } else {
            lowerText.contains(keyword)
        }
    }

    private fun extractOriginalCaseMatch(originalText: String, keyword: String): String {
        val index = originalText.lowercase(Locale.ROOT).indexOf(keyword)
        return if (index >= 0 && index + keyword.length <= originalText.length) {
            originalText.substring(index, index + keyword.length)
        } else {
            keyword
        }
    }
}
