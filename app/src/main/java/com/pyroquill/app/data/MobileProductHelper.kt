package com.pyroquill.app.data

import java.util.Locale

object MobileProductHelper {
    val DATA_QUOTA_REGEX = Regex("\\b\\d+(?:[.,]\\d+)?\\s*(?:GB|MB|TB)\\b", RegexOption.IGNORE_CASE)
    val MOBILE_PHONE_REGEX = Regex("(?<!\\d)((?:\\+?62[\\s-]?|0)8\\d(?:[\\s-]?\\d){5,12})(?!\\d)")

    val STRONG_DATA_PACKAGE_KEYWORDS: List<String> = listOf(
        "PAKET DATA",
        "PAKET INTERNET",
        "DATA PACKAGE",
        "MOBILE DATA",
        "VOUCHER DATA",
        "VOUCHER INTERNET",
        "KUOTA",
        "QUOTA",
        "FREEDOM INTERNET",
        "FREEDOM COMBO",
        "FREEDOM U",
        "FREEDOM APPS",
        "FREEDOM HARIAN",
        "FREEDOM KUOTA",
        "XTRA COMBO",
        "XTRA ON",
        "XTRA KUOTA",
        "HOTROD",
        "BEBAS PUAS",
        "BRONET",
        "OWSEM",
        "WARNET",
        "BOOYAH",
        "ALWAYS ON",
        "COMBO SAKTI",
        "INTERNET SAKTI",
        "SUPER SERU",
        "MAXSTREAM",
        "KETENGAN",
        "ROAMAX",
        "GIGAMAX",
        "GOKIL MAX",
        "UNLIMITED NONSTOP",
        "UNLIMITED HARIAN",
        "KUOTA NONSTOP"
    )

    val STRONG_PULSA_KEYWORDS: List<String> = listOf(
        "ISI PULSA",
        "BELI PULSA",
        "PULSA REGULER",
        "PULSA REGULAR",
        "PULSA PRABAYAR",
        "PULSA TRANSFER",
        "PULSA"
    )

    val IGNORED_PHONE_LINE_HINTS: List<String> = listOf(
        "DANA ID",
        "ID DANA",
        "PENGIRIM",
        "SENDER",
        "FROM",
        "DARI",
        "TRANSACTION ID",
        "MERCHANT ORDER",
        "GROUP TRANSACTION",
        "ORDER ID",
        "NO. REF",
        "NO REF",
        "REFERENSI",
        "SN",
        "SERIAL NUMBER"
    )

    private val AON_REGEX = Regex("(^|[^A-Z0-9])AON([^A-Z0-9]|$)")
    private val OMG_REGEX = Regex("(^|[^A-Z0-9])OMG([^A-Z0-9]|$)")
    private val XL_REGEX = Regex("(^|[^A-Z0-9])XL([^A-Z0-9]|$)")
    private val AXIS_REGEX = Regex("(^|[^A-Z0-9])AXIS([^A-Z0-9]|$)")
    private val TRI_REGEX = Regex("(^|[^A-Z0-9])(?:TRI|THREE|3\\s+INDONESIA)([^A-Z0-9]|$)")
    private val BYU_REGEX = Regex("(^|[^A-Z0-9])(?:BY\\.U|BYU)([^A-Z0-9]|$)")
    private val TELKOMSEL_REGEX = Regex("(^|[^A-Z0-9])(?:TELKOMSEL|SIMPATI|KARTU\\s+AS|TSEL)([^A-Z0-9]|$)")
    private val INDOSAT_REGEX = Regex("(^|[^A-Z0-9])(?:INDOSAT|IM3|OOREDOO|MENTARI|ISAT)([^A-Z0-9]|$)")
    private val SMARTFREN_REGEX = Regex("(^|[^A-Z0-9])(?:SMARTFREN|SFREN)([^A-Z0-9]|$)")

    private val GENERIC_SERVICE_LABELS = setOf(
        "TAGIHAN",
        "LAINNYA",
        "DANA",
        "OVO",
        "GOPAY",
        "SHOPEEPAY",
        "LINKAJA",
        "PAKET DATA",
        "PULSA",
        "PULSA / DATA",
        "INTERNET"
    )

    private val TELKOMSEL_PREFIXES = setOf("0811", "0812", "0813", "0821", "0822", "0823", "0851", "0852", "0853")
    private val INDOSAT_PREFIXES = setOf("0814", "0815", "0816", "0855", "0856", "0857", "0858")
    private val XL_PREFIXES = setOf("0817", "0818", "0819", "0859", "0877", "0878")
    private val AXIS_PREFIXES = setOf("0831", "0832", "0833", "0838")
    private val TRI_PREFIXES = setOf("0895", "0896", "0897", "0898", "0899")
    private val SMARTFREN_PREFIXES = setOf("0881", "0882", "0883", "0884", "0885", "0886", "0887", "0888", "0889")

    private val OPERATOR_TEXT_RULES: List<Pair<String, Regex>> = listOf(
        "BY.U" to BYU_REGEX,
        "TELKOMSEL" to TELKOMSEL_REGEX,
        "INDOSAT" to INDOSAT_REGEX,
        "XL" to Regex("(^|[^A-Z0-9])(?:XL\\s+AXIATA|XL\\s+PREPAID|XL)([^A-Z0-9]|$)"),
        "AXIS" to AXIS_REGEX,
        "TRI" to TRI_REGEX,
        "SMARTFREN" to SMARTFREN_REGEX
    )

    private val PACKAGE_SERIES_RULES: List<Pair<String, List<String>>> = listOf(
        "INDOSAT" to listOf("FREEDOM"),
        "TELKOMSEL" to listOf("COMBO SAKTI", "INTERNET SAKTI", "SUPER SERU", "MAXSTREAM", "KETENGAN", "ROAMAX", "GIGAMAX", "TALKMANIA"),
        "XL" to listOf("XTRA COMBO", "XTRA ON", "XTRA KUOTA", "HOTROD", "BEBAS PUAS"),
        "AXIS" to listOf("BRONET", "OWSEM", "WARNET", "BOOYAH", "BOOSTR"),
        "TRI" to listOf("ALWAYS ON"),
        "SMARTFREN" to listOf("GOKIL MAX", "UNLIMITED NONSTOP", "KUOTA NONSTOP", "ION+")
    )

    private val MOBILE_OPERATOR_KEYWORDS: List<String> = listOf(
        "PULSA", "TELKOMSEL", "SIMPATI", "KARTU AS", "TSEL",
        "INDOSAT", "IM3", "ISAT", "XL AXIATA", "AXIS",
        "SMARTFREN", "BY.U", "BYU"
    )

    fun hasDataQuota(text: String): Boolean = DATA_QUOTA_REGEX.containsMatchIn(text)

    fun hasDataPackageKeyword(upperText: String): Boolean {
        if (STRONG_DATA_PACKAGE_KEYWORDS.any { upperText.contains(it) }) return true
        if (AON_REGEX.containsMatchIn(upperText)) return true
        if (OMG_REGEX.containsMatchIn(upperText)) {
            val hasContext = hasDataQuota(upperText) ||
                upperText.contains("DATA") ||
                upperText.contains("KUOTA") ||
                upperText.contains("QUOTA") ||
                upperText.contains("INTERNET") ||
                TELKOMSEL_REGEX.containsMatchIn(upperText)
            if (hasContext) return true
        }
        return false
    }

    fun hasPulsaKeyword(upperText: String): Boolean {
        return STRONG_PULSA_KEYWORDS.any { upperText.contains(it) }
    }

    fun isLikelyMobileData(text: String): Boolean {
        return hasDataQuota(text) || hasDataPackageKeyword(text.uppercase(Locale.ROOT))
    }

    fun hasMobileOperatorKeyword(upperText: String): Boolean {
        return MOBILE_OPERATOR_KEYWORDS.any { upperText.contains(it) } ||
            XL_REGEX.containsMatchIn(upperText) ||
            TRI_REGEX.containsMatchIn(upperText)
    }

    fun normalizePhoneNumber(raw: String): String {
        val cleaned = raw.trim().filter { it.isDigit() || it == '+' }
        val normalized = when {
            cleaned.startsWith("+628") -> "08" + cleaned.removePrefix("+628")
            cleaned.startsWith("628") -> "08" + cleaned.removePrefix("628")
            else -> cleaned
        }
        return normalized.filter { it.isDigit() }
    }

    fun detectProviderFromPhone(phone: String): String {
        val normalized = normalizePhoneNumber(phone)
        if (normalized.length < 4) return ""
        val prefix = normalized.take(4)
        return when (prefix) {
            in TELKOMSEL_PREFIXES -> "TELKOMSEL"
            in INDOSAT_PREFIXES -> "INDOSAT"
            in XL_PREFIXES -> "XL"
            in AXIS_PREFIXES -> "AXIS"
            in TRI_PREFIXES -> "TRI"
            in SMARTFREN_PREFIXES -> "SMARTFREN"
            else -> ""
        }
    }

    fun detectProviderFromText(text: String): String {
        if (text.isBlank()) return ""
        val upper = text.uppercase(Locale.ROOT)
        for ((provider, regex) in OPERATOR_TEXT_RULES) {
            if (regex.containsMatchIn(upper)) return provider
        }
        for ((provider, keywords) in PACKAGE_SERIES_RULES) {
            if (keywords.any { upper.contains(it) }) return provider
        }
        if (AON_REGEX.containsMatchIn(upper)) return "TRI"
        return ""
    }

    fun detectProvider(
        packageName: String,
        phoneNo: String,
        fallbackLines: List<String> = emptyList()
    ): String {
        detectProviderFromText(packageName).let { if (it.isNotEmpty()) return it }
        detectProviderFromPhone(phoneNo).let { if (it.isNotEmpty()) return it }
        for (line in fallbackLines) {
            val upper = line.uppercase(Locale.ROOT)
            if (IGNORED_PHONE_LINE_HINTS.any { upper.contains(it) }) continue
            if (upper.contains("PAYMENT METHOD") || upper.contains("METODE PEMBAYARAN") ||
                upper.contains("DANA BALANCE") || upper.contains("SALDO DANA")
            ) continue
            detectProviderFromText(line).let { if (it.isNotEmpty()) return it }
        }
        return ""
    }

    fun extractPhoneAndCleanPackage(rawLine: String): Pair<String, String> {
        val match = MOBILE_PHONE_REGEX.find(rawLine) ?: return rawLine.trim() to ""
        val normalizedPhone = normalizePhoneNumber(match.groupValues[1])
        val withoutPhone = rawLine.removeRange(match.range)
            .replace(Regex("\\(\\s*\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('-', '–', '—', '/', '•', '·', '|', ':', ',', ' ')
            .trim()
        return withoutPhone to normalizedPhone
    }

    fun isGenericServiceLabel(value: String): Boolean {
        val trimmed = value.trim().uppercase(Locale.ROOT)
        return trimmed.isEmpty() || trimmed in GENERIC_SERVICE_LABELS
    }
}
