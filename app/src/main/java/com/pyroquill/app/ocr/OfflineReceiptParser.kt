package com.pyroquill.app.ocr

import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.MobileProductHelper
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OfflineReceiptParser {

    fun parseOcrText(
        ocrText: String,
        mode: ScanMode,
        settings: AppSettings = AppSettings(),
        nowStr: String = currentTimestampStr()
    ): Result<ParsedReceiptResult> = runCatching {
        require(ocrText.isNotBlank()) {
            "Teks pada gambar tidak terbaca. Pastikan gambar jelas dan tidak terpotong."
        }

        val lines = ocrText.lines()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
        val upperFull = lines.joinToString("\n").uppercase(Locale.ROOT)

        val (detectedType, confident) = when (mode) {
            ScanMode.AUTO -> detectType(upperFull, lines)
            ScanMode.TRF -> ReceiptType.TRF to true
            ScanMode.PLN -> ReceiptType.PLN to true
            ScanMode.TAGIHAN -> ReceiptType.TAGIHAN to true
        }

        val dateStr = extractDate(lines) ?: nowStr
        val refStr = extractRef(lines)
        val noteStr = extractNote(lines)
        val amount = extractAmount(lines, detectedType)
        val adminFee = AdminFeeCalculator.calculate(amount, settings)

        val defaultSender = if (settings.showSender && settings.defaultSenderIndex in settings.savedSenders.indices) {
            settings.savedSenders[settings.defaultSenderIndex]
        } else {
            null
        }

        val record = when (detectedType) {
            ReceiptType.TRF -> buildTransferRecord(
                lines = lines,
                upperFull = upperFull,
                settings = settings,
                dateStr = dateStr,
                refStr = refStr,
                noteStr = noteStr,
                amount = amount,
                adminFee = adminFee,
                defaultSenderName = defaultSender?.name.orEmpty(),
                defaultSenderBank = defaultSender?.bank.orEmpty(),
                defaultSenderAccount = defaultSender?.accountNumber.orEmpty()
            )
            ReceiptType.PLN -> buildPlnRecord(
                lines = lines,
                settings = settings,
                dateStr = dateStr,
                refStr = refStr,
                noteStr = noteStr,
                amount = amount,
                adminFee = adminFee
            )
            ReceiptType.TAGIHAN -> buildTagihanRecord(
                lines = lines,
                upperFull = upperFull,
                settings = settings,
                dateStr = dateStr,
                refStr = refStr,
                noteStr = noteStr,
                amount = amount,
                adminFee = adminFee
            )
        }.withRecalculatedTotal()

        ParsedReceiptResult(
            detectedType = detectedType,
            confident = confident,
            record = record
        )
    }

    private fun detectType(upperFull: String, lines: List<String>): Pair<ReceiptType, Boolean> {
        val tokenFound = extractToken20(lines).isNotEmpty()
        val tokenPrefix16Found = !tokenFound && extractToken16Prefix(lines).isNotEmpty()
        var plnScore = 0
        var billScore = 0
        var trfScore = 0

        if (tokenFound) plnScore += 6
        if (tokenPrefix16Found) plnScore += 4
        if (upperFull.contains("STROOM")) plnScore += 3
        if (upperFull.contains("TOKEN")) plnScore += 3
        if (upperFull.contains("KWH")) plnScore += 3
        if (upperFull.contains("TOKEN LISTRIK") || upperFull.contains("TOKEN PLN")) plnScore += 5
        if (upperFull.contains("TOKEN NUMBER") || upperFull.contains("NOMOR TOKEN") || upperFull.contains("KODE TOKEN")) plnScore += 4
        if (upperFull.contains("ELECTRIC METER") || upperFull.contains("METERAN LISTRIK") || upperFull.contains("KWH AMOUNT")) plnScore += 4
        if (upperFull.contains("PLN PRABAYAR") || upperFull.contains("LISTRIK PRABAYAR")) plnScore += 4
        if (upperFull.contains("NO. METER") || upperFull.contains("NO METER") || upperFull.contains("NOMOR METER")) plnScore += 3
        if (upperFull.contains("TARIF/DAYA") || upperFull.contains("TARIF / DAYA")) plnScore += 1

        val linesForProduct = lines.filterNot { isNoteLine(it) }
        val hasDataQuota = linesForProduct.any { MobileProductHelper.hasDataQuota(it) }
        val hasDataKw = linesForProduct.any { MobileProductHelper.hasDataPackageKeyword(it.uppercase(Locale.ROOT)) }
        val hasPulsaKw = linesForProduct.any { MobileProductHelper.hasPulsaKeyword(it.uppercase(Locale.ROOT)) }
        val hasMobileProductLine = extractUnlabeledMobileProductLineWithIndex(lines) != null

        val strongBillKeywords = listOf(
            "PLN PASCABAYAR", "PASCABAYAR", "NON TAGLIS", "NONTAGLIS",
            "PDAM", "PERUMDA", "AIR MINUM", "BPJS", "INDIHOME", "TELKOM",
            "STAND METER", "BL/TH", "BL / TH", "ANGSURAN", "CICILAN",
            "FIFGROUP", "ADIRA", "WOM FINANCE", "BAF", "HOME CREDIT", "KREDIVO", "AKULAKU",
            "SAMSAT", "PKB", "PBB", "PGN", "BIZNET", "FIRST MEDIA", "MYREPUBLIC", "ICONNET",
            "ELECTRICITY BILL", "ELECTRICITY BILLS", "UNPAID ELECTRICITY", "POSTPAID",
            "WATER BILL", "INTERNET BILL", "BILL DETAILS", "TOTAL BILL AMOUNT",
            "TOTAL BILL STATEMENT", "BILL PERIOD", "BILL AMOUNT"
        )
        val mediumBillKeywords = listOf(
            "TAGIHAN", "IURAN", "PULSA", "PAKET DATA", "LEMBAR", "PEMAKAIAN",
            "TENOR", "NO. PEL", "NO PELANGGAN", "ID PELANGGAN", "IDPEL", "PREMI", "PAJAK",
            "CUSTOMER NUMBER", "CUSTOMER NAME", "BILLING PERIOD", "ORDER DETAILS",
            "ORDER DETAIL", "DETAIL PESANAN", "BILL"
        )
        strongBillKeywords.forEach { if (upperFull.contains(it)) billScore += 4 }
        mediumBillKeywords.forEach { if (upperFull.contains(it)) billScore += 2 }
        if (hasDataQuota) billScore += 8
        if (hasDataKw) billScore += 6
        if (hasPulsaKw) billScore += 5
        if (hasMobileProductLine && !hasDataQuota && !hasDataKw && !hasPulsaKw) billScore += 4
        if (tokenFound || tokenPrefix16Found) billScore -= 4

        val strongTrfKeywords = listOf(
            "TRANSFER", "KIRIM UANG", "KIRIM KE", "PENERIMA", "REKENING TUJUAN",
            "BANK TUJUAN", "NO. REKENING", "NOMOR REKENING", "BI-FAST", "BIFAST",
            "KIRIM DANA", "TRANSFER BERHASIL", "BUKTI TRANSFER", "SUMBER DANA",
            "DARI REKENING", "QRIS", "SEND MONEY", "RECEIVER DETAIL", "RECIPIENT DETAIL",
            "DANA ACCOUNT", "OVO ACCOUNT", "GOPAY ACCOUNT", "SHOPEEPAY ACCOUNT",
            "TRANSFER AMOUNT", "TRANSFER METHOD"
        )
        val genericPaymentKeywords = listOf(
            "DANA", "DANA BALANCE", "TOTAL PAYMENT", "TRANSACTION SUCCESS",
            "PAYMENT METHOD", "TRANSACTION COMPLETED", "TRANSACTION RECEIPT"
        )
        val hasStrongTrfKeyword = strongTrfKeywords.any { upperFull.contains(it) }
        strongTrfKeywords.forEach { if (upperFull.contains(it)) trfScore += 2 }
        if (upperFull.contains("KIRIM UANG") || upperFull.contains("BUKTI TRANSFER") ||
            upperFull.contains("TRANSFER BERHASIL") || upperFull.contains("KIRIM KE") ||
            upperFull.contains("SEND MONEY") || upperFull.contains("RECEIVER DETAIL") ||
            upperFull.contains("RECIPIENT DETAIL") || upperFull.contains("TRANSFER AMOUNT") ||
            upperFull.contains("TRANSFER METHOD")
        ) {
            trfScore += 3
        }
        if (hasStrongTrfKeyword || (!hasDataQuota && !hasDataKw && !hasPulsaKw && billScore < 4 && plnScore < 4)) {
            val genericScore = genericPaymentKeywords.count { upperFull.contains(it) }.coerceAtMost(3)
            trfScore += genericScore
            if (detectBankName(upperFull).isNotEmpty()) trfScore += 2
        }

        val scores = listOf(
            ReceiptType.PLN to plnScore,
            ReceiptType.TAGIHAN to billScore,
            ReceiptType.TRF to trfScore
        ).sortedByDescending { it.second }

        val top = scores[0]
        val second = scores[1]
        val confident = when {
            top.second == 0 -> false
            top.first == ReceiptType.PLN && tokenFound -> true
            top.second >= 4 && (top.second - second.second) >= 2 -> true
            else -> false
        }
        return top.first to confident
    }

    private fun buildTransferRecord(
        lines: List<String>,
        upperFull: String,
        settings: AppSettings,
        dateStr: String,
        refStr: String,
        noteStr: String,
        amount: Long,
        adminFee: Long,
        defaultSenderName: String,
        defaultSenderBank: String,
        defaultSenderAccount: String
    ): ReceiptRecord {
        val sendMoneyMatch = SEND_MONEY_TO_REGEX.find(lines.joinToString(" "))
        val sendMoneyName = sendMoneyMatch?.groupValues?.getOrNull(1)?.let { sanitizePersonName(it) }.orEmpty()
        val sendMoneyAccount = sendMoneyMatch?.groupValues?.getOrNull(2).orEmpty()

        val fromStartIdx = findSectionStart(lines, FROM_SECTION_LABELS)
        val toStartIdx = findSectionStart(lines, TO_SECTION_LABELS)
        val fromRange = fromStartIdx?.let {
            buildSectionRange(lines, it, TO_SECTION_LABELS + SECTION_STOP_LABELS)
        }
        val toRange = toStartIdx?.let {
            buildSectionRange(lines, it, FROM_SECTION_LABELS + SECTION_STOP_LABELS)
        }
        val fromLines = fromRange?.let { lines.slice(it) }.orEmpty()
        val toLines = toRange?.let { lines.slice(it) }.orEmpty()
        val linesWithoutFrom = if (fromRange != null) {
            lines.filterIndexed { idx, _ -> idx !in fromRange }
        } else {
            lines
        }

        val recipientNameLabels = listOf(
            "NAMA PENERIMA", "PENERIMA", "TUJUAN TRANSFER", "KEPADA",
            "NAMA TUJUAN", "KIRIM KE", "TERIMA OLEH", "TRANSFER KE", "DIKIRIM KE",
            "RECEIVER NAME", "RECIPIENT NAME", "RECEIVER", "RECIPIENT", "NAME", "TO"
        )
        val recipientNameExclude = listOf(
            "BANK NAME", "SENDER NAME", "STORE NAME", "SENDER", "PENGIRIM",
            "DETAIL", "ACCOUNT", "INFO", "REKENING", "BANK", "FROM", "DARI"
        )
        val rawRecipientName = (
            if (toLines.isNotEmpty()) {
                extractLabeledValue(toLines, recipientNameLabels, excludeLabels = recipientNameExclude)
            } else {
                ""
            }
            ).ifEmpty {
                extractLabeledValue(linesWithoutFrom, recipientNameLabels, excludeLabels = recipientNameExclude)
            }.let { sanitizePersonName(it) }

        val recipientBankLabel = extractLabeledValue(
            linesWithoutFrom,
            listOf("BANK TUJUAN", "NAMA BANK", "BANK PENERIMA", "METODE", "TUJUAN", "BANK")
        )
        val recipientBank = normalizeBankName(recipientBankLabel)
            .ifEmpty { if (toLines.isNotEmpty()) detectRecipientBank(toLines, toLines.joinToString("\n").uppercase(Locale.ROOT)) else "" }
            .ifEmpty { detectRecipientBank(linesWithoutFrom, upperFull) }

        val recipientAccLabels = listOf(
            "REKENING TUJUAN", "NO. REKENING TUJUAN", "NO REKENING TUJUAN",
            "NOMOR REKENING TUJUAN", "NO. REKENING", "NO REKENING",
            "NOMOR REKENING", "NO. HP TUJUAN", "NOMOR HP", "NO. TELEPON",
            "NO. AKUN", "NOMOR AKUN", "NO. TUJUAN", "NO TUJUAN", "REKENING",
            "DANA ACCOUNT", "OVO ACCOUNT", "GOPAY ACCOUNT", "SHOPEEPAY ACCOUNT",
            "BANK ACCOUNT", "DESTINATION ACCOUNT", "RECEIVER ACCOUNT", "RECIPIENT ACCOUNT",
            "ACCOUNT NUMBER", "ACCOUNT NO.", "ACCOUNT NO", "PHONE NUMBER", "MOBILE NUMBER"
        )
        val recipientAccExclude = listOf("SUMBER", "PENGIRIM", "DARI", "SENDER", "FROM", "SOURCE")
        val rawRecipientAcc = (
            if (toLines.isNotEmpty()) {
                extractLabeledValue(toLines, recipientAccLabels, excludeLabels = recipientAccExclude)
                    .ifEmpty { extractFallbackAccountNumber(toLines, excludeSender = false, excludeRef = refStr) }
            } else {
                ""
            }
            )
            .ifEmpty {
                extractLabeledValue(linesWithoutFrom, recipientAccLabels, excludeLabels = recipientAccExclude)
            }
            .ifEmpty { sendMoneyAccount }
            .ifEmpty { extractFallbackAccountNumber(linesWithoutFrom, excludeSender = true, excludeRef = refStr) }

        val recipientAccount = DeepSeekReceiptParser.cleanMaskedAccount(
            extractAccountToken(rawRecipientAcc)
        )

        val recipientName = rawRecipientName
            .ifEmpty { sendMoneyName }
            .ifEmpty { extractDanaRecipientName(linesWithoutFrom) }
            .ifEmpty { extractNameNearBank(linesWithoutFrom) }

        val senderName = (
            if (fromLines.isNotEmpty()) {
                extractLabeledValue(fromLines, listOf("NAMA PENGIRIM", "PENGIRIM", "DARI NAMA", "FROM", "DARI", "SENDER", "NAME"))
            } else {
                ""
            }
            )
            .ifEmpty { extractLabeledValue(lines, listOf("NAMA PENGIRIM", "PENGIRIM", "DARI NAMA", "FROM")) }
            .let { sanitizePersonName(it) }
            .ifEmpty { defaultSenderName }

        val senderBankRaw = extractLabeledValue(
            lines,
            listOf(
                "BANK PENGIRIM", "SUMBER DANA", "DARI BANK",
                "METODE PEMBAYARAN", "PAYMENT METHOD", "SOURCE OF FUND", "PAID WITH"
            )
        )
        val senderBank = normalizeBankName(senderBankRaw)
            .ifEmpty { if (fromLines.isNotEmpty()) detectBankName(fromLines.joinToString("\n").uppercase(Locale.ROOT)) else "" }
            .ifEmpty { extractDanaSenderBank(lines) }
            .ifEmpty { defaultSenderBank }

        val rawSenderAcc = (
            if (fromLines.isNotEmpty()) {
                extractFallbackAccountNumber(fromLines, excludeSender = false, excludeRef = refStr)
            } else {
                ""
            }
            ).ifEmpty {
                extractLabeledValue(
                    lines,
                    listOf(
                        "REKENING SUMBER", "REKENING PENGIRIM", "DARI REKENING",
                        "NO. REKENING PENGIRIM", "NO REKENING PENGIRIM", "SUMBER REKENING"
                    )
                )
            }
        val senderAccount = DeepSeekReceiptParser.cleanMaskedAccount(
            extractAccountToken(rawSenderAcc)
        ).ifEmpty { defaultSenderAccount }

        return ReceiptRecord(
            type = ReceiptType.TRF,
            date = dateStr,
            ref = refStr,
            storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
            storeAddress = settings.storeAddress,
            footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
            amount = amount,
            adminFee = adminFee,
            note = noteStr,
            templateIndex = settings.templateFor(ReceiptType.TRF),
            recipientBank = recipientBank,
            recipientAccount = recipientAccount,
            recipientName = recipientName,
            senderName = senderName,
            senderBank = senderBank,
            senderAccount = senderAccount
        )
    }

    private fun buildPlnRecord(
        lines: List<String>,
        settings: AppSettings,
        dateStr: String,
        refStr: String,
        noteStr: String,
        amount: Long,
        adminFee: Long
    ): ReceiptRecord {
        val token = extractToken20(lines).ifEmpty { extractToken16Prefix(lines) }
        val summaryMatch = lines.firstNotNullOfOrNull { DANA_TOKEN_SUMMARY_REGEX.find(it) }
        val summaryMeter = summaryMatch?.groupValues?.getOrNull(1).orEmpty()
        val summaryName = summaryMatch?.groupValues?.getOrNull(2)?.let { sanitizePersonName(it) }.orEmpty()

        val labeledIdPel = extractLabeledValue(
            lines,
            listOf(
                "ID PELANGGAN", "ID. PELANGGAN", "IDPEL", "ID PEL",
                "CUSTOMER NUMBER", "CUSTOMER NO.", "CUSTOMER NO", "CUSTOMER ID"
            )
        ).filter { it.isDigit() }
        val idPel = labeledIdPel.ifEmpty { if (summaryMeter.length == 12) summaryMeter else "" }
        val labeledMeterNo = extractLabeledValue(
            lines,
            listOf(
                "NO. METER", "NO METER", "NOMOR METER", "NO METER/IDPEL",
                "METER NO.", "METER NO", "METER NUMBER"
            )
        ).filter { it.isDigit() }
        val meterNo = labeledMeterNo.ifEmpty { summaryMeter }.ifEmpty { idPel }
        val labeledCustomerName = extractLabeledValue(
            lines,
            listOf("NAMA PELANGGAN", "CUSTOMER NAME", "SUBSCRIBER NAME", "NAMA", "NAME"),
            excludeLabels = listOf("NUMBER", "NO", "ID")
        ).let { sanitizePersonName(it) }
        val customerName = labeledCustomerName.ifEmpty { summaryName }
        val tarifDaya = extractLabeledValue(
            lines,
            listOf(
                "TARIF/DAYA", "TARIF / DAYA", "TARIF DAYA",
                "POWER TARIFF", "TARIFF/POWER", "TARIFF / POWER", "TARIFF"
            )
        ).ifEmpty {
            TARIF_DAYA_REGEX.find(lines.joinToString(" "))?.value.orEmpty()
        }
        val kwh = extractKwh(lines)
        val materai = extractOptionalAmountByLabels(lines, listOf("MATERAI", "BEA METERAI", "METERAI"))
        val ppn = extractOptionalAmountByLabels(lines, listOf("PPN"))
        val ppj = extractOptionalAmountByLabels(lines, listOf("PPJ", "PAJAK PENERANGAN"))
        val angsuran = extractOptionalAmountByLabels(lines, listOf("ANGSURAN"))
        val rpStroom = extractOptionalAmountByLabels(
            lines,
            listOf("RP STROOM/TOKEN", "RP STROOM", "STROOM/TOKEN", "RP. STROOM", "TOKEN/STROOM")
        )
        val info = extractLabeledValue(lines, listOf("INFO", "INFORMASI", "PESAN"))

        return ReceiptRecord(
            type = ReceiptType.PLN,
            date = dateStr,
            ref = refStr,
            storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
            storeAddress = settings.storeAddress,
            footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
            amount = amount,
            adminFee = adminFee,
            note = noteStr,
            templateIndex = settings.templateFor(ReceiptType.PLN),
            idPel = idPel,
            meterNo = meterNo,
            customerName = customerName,
            tarifDaya = tarifDaya.uppercase(Locale.ROOT),
            kwh = kwh,
            token = token,
            materai = materai,
            ppn = ppn,
            ppj = ppj,
            angsuran = angsuran,
            rpStroom = rpStroom,
            info = info
        )
    }

    private data class MobileProductInfo(
        val cleanedPackage: String,
        val inlinePhone: String,
        val wrappedPhone: String,
        val productLineIdx: Int?
    )

    private fun isNoteLine(line: String): Boolean {
        val upper = line.uppercase(Locale.ROOT)
        return listOf("CATATAN", "BERITA", "KETERANGAN", "PESAN", "NOTE").any { matchesLabelPrefix(upper, it) }
    }

    private fun isPaymentMetaLine(line: String): Boolean {
        val upper = line.uppercase(Locale.ROOT)
        return MobileProductHelper.IGNORED_PHONE_LINE_HINTS.any { upper.contains(it) } ||
            upper.contains("PAYMENT METHOD") ||
            upper.contains("METODE PEMBAYARAN") ||
            upper.contains("DANA BALANCE") ||
            upper.contains("SALDO DANA") ||
            upper.contains("DANA PROTECTION") ||
            upper.contains("SECURED BY") ||
            upper.contains("ORDER DETAIL") ||
            upper.contains("TRANSACTION DETAIL") ||
            upper.contains("DETAIL PESANAN") ||
            upper.contains("TOTAL PAYMENT") ||
            upper.contains("TOTAL BAYAR") ||
            upper.contains("BIAYA ADMIN") ||
            upper == "DANA" || upper == "OVO" || upper == "GOPAY" || upper == "SHOPEEPAY"
    }

    private fun extractUnlabeledMobileProductLineWithIndex(lines: List<String>): Pair<String, Int>? {
        val successMarkers = listOf("TRANSACTION SUCCESS", "TRANSAKSI BERHASIL", "PEMBAYARAN BERHASIL")
        for (i in lines.indices) {
            val line = lines[i]
            if (isNoteLine(line) || isPaymentMetaLine(line)) continue
            val upper = line.uppercase(Locale.ROOT)
            if (upper.startsWith("RP") || upper.startsWith("IDR") || upper.startsWith("SEND MONEY") ||
                upper.startsWith("KIRIM UANG") || upper.startsWith("TRANSFER") || upper.startsWith("ADMIN") ||
                looksLikeStandaloneLabel(line)
            ) continue
            if (upper.all { it.isDigit() || it == ' ' || it == '-' || it == ':' || it == '.' || it == '/' }) continue
            if (MobileProductHelper.hasDataQuota(line) ||
                MobileProductHelper.hasDataPackageKeyword(upper) ||
                MobileProductHelper.hasPulsaKeyword(upper)
            ) {
                return line to i
            }
        }
        for (i in 0 until lines.size - 1) {
            val upper = lines[i].uppercase(Locale.ROOT).trimEnd('!', '.')
            if (successMarkers.any { upper == it || upper.contains(it) }) {
                val next = lines[i + 1]
                val nextUpper = next.uppercase(Locale.ROOT)
                if (!isNoteLine(next) && !isPaymentMetaLine(next) &&
                    !nextUpper.startsWith("SEND MONEY") &&
                    !nextUpper.startsWith("KIRIM UANG") &&
                    !nextUpper.startsWith("TRANSFER") &&
                    MobileProductHelper.MOBILE_PHONE_REGEX.containsMatchIn(next)
                ) {
                    return next to (i + 1)
                }
            }
        }
        return null
    }

    private fun extractMobileProductInfo(lines: List<String>): MobileProductInfo {
        val productLabels = listOf(
            "NAMA PAKET", "PAKET DATA", "PAKET", "NAMA PRODUK", "PRODUK",
            "PRODUCT NAME", "PRODUCT", "JENIS PAKET", "DETAIL PRODUK", "ITEM"
        )
        val labeledPair = extractLabeledValueWithIndex(lines, productLabels)
        val (rawLine, lineIdx) = labeledPair ?: extractUnlabeledMobileProductLineWithIndex(lines) ?: ("" to null)
        if (rawLine.isBlank()) {
            return MobileProductInfo("", "", "", null)
        }
        val (cleanedPkg, inlinePhone) = MobileProductHelper.extractPhoneAndCleanPackage(rawLine)
        val wrappedPhone = if (inlinePhone.isEmpty() && lineIdx != null && lineIdx + 1 < lines.size) {
            val next = lines[lineIdx + 1].trim()
            if (PURE_MOBILE_PHONE_REGEX.matches(next)) MobileProductHelper.normalizePhoneNumber(next) else ""
        } else {
            ""
        }
        return MobileProductInfo(
            cleanedPackage = cleanedPkg,
            inlinePhone = inlinePhone,
            wrappedPhone = wrappedPhone,
            productLineIdx = lineIdx
        )
    }

    private fun buildTagihanRecord(
        lines: List<String>,
        upperFull: String,
        settings: AppSettings,
        dateStr: String,
        refStr: String,
        noteStr: String,
        amount: Long,
        adminFee: Long
    ): ReceiptRecord {
        val labeledServiceName = extractServiceName(lines, upperFull)
        val mobileInfo = extractMobileProductInfo(lines)
        val rawCustomerNo = extractLabeledValue(
            lines,
            listOf(
                "ID PELANGGAN", "ID. PELANGGAN", "IDPEL", "ID PEL",
                "NO. PELANGGAN", "NO PELANGGAN", "NO. PEL", "NO PEL",
                "NO. VA", "NO VA", "NOMOR VA", "VIRTUAL ACCOUNT",
                "NO. KPJ", "NO KPJ", "NO. KONTRAK", "NO KONTRAK",
                "NO. REGISTRASI", "NO REGISTRASI", "NO. SAMBUNGAN", "NO SAMBUNGAN",
                "NO. HANDPHONE", "NOMOR HANDPHONE", "NO. TELEPON", "NOMOR TELEPON",
                "NO. HP", "NO HP", "NOMOR HP", "NO. TUJUAN", "NO TUJUAN", "NOMOR TUJUAN",
                "PHONE NUMBER", "MOBILE NUMBER", "MSISDN",
                "CUSTOMER NUMBER", "CUSTOMER NO.", "CUSTOMER NO", "CUSTOMER ID", "SUBSCRIBER NUMBER"
            ),
            excludeLabels = listOf("DANA ID", "ID DANA", "SENDER", "PENGIRIM")
        ).filter { it.isDigit() || it == '-' || it == '*' }.trim()
        var customerNo = rawCustomerNo
            .ifEmpty { mobileInfo.inlinePhone }
            .ifEmpty { mobileInfo.wrappedPhone }

        val customerName = extractLabeledValue(
            lines,
            listOf(
                "NAMA PELANGGAN", "NAMA PESERTA", "NAMA DEBITUR", "NAMA", "PELANGGAN",
                "CUSTOMER NAME", "SUBSCRIBER NAME", "NAME"
            ),
            excludeLabels = listOf(
                "NAMA PAKET", "NAMA PRODUK", "NAMA LAYANAN", "NAMA TOKO", "NAMA MERCHANT",
                "PRODUCT NAME", "PACKAGE NAME", "BANK NAME", "STORE NAME"
            )
        ).let { sanitizePersonName(it) }
        val period = extractLabeledValue(
            lines,
            listOf(
                "PERIODE", "BL/TH", "BL / TH", "BULAN/TAHUN", "BULAN TAGIHAN", "BULAN",
                "BILL PERIOD", "BILLING PERIOD", "PERIOD"
            )
        )
        val penalty = extractOptionalAmountByLabels(lines, listOf("DENDA")) ?: 0L

        val primaryHaystack = listOf(mobileInfo.cleanedPackage, labeledServiceName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val filteredHaystack = lines
            .filterNot { isNoteLine(it) || isPaymentMetaLine(it) }
            .joinToString(" ")
        val category = BillProfiles.inferCategory(primaryHaystack, null)
            .let { if (it == "LAINNYA") BillProfiles.inferCategory(filteredHaystack, null) else it }

        val isMobilePrepaid = BillProfiles.isMobilePrepaid(category)
        if (isMobilePrepaid) {
            if (customerNo.isBlank()) {
                for (line in lines) {
                    if (isNoteLine(line) || isPaymentMetaLine(line)) continue
                    val match = MobileProductHelper.MOBILE_PHONE_REGEX.find(line)
                    if (match != null) {
                        customerNo = MobileProductHelper.normalizePhoneNumber(match.groupValues[1])
                        break
                    }
                }
            } else if (customerNo.none { it == '*' }) {
                val normalized = MobileProductHelper.normalizePhoneNumber(customerNo)
                if (normalized.startsWith("08")) customerNo = normalized
            }
        }

        val detectedProvider = if (isMobilePrepaid) {
            MobileProductHelper.detectProvider(
                packageName = mobileInfo.cleanedPackage,
                phoneNo = customerNo,
                fallbackLines = lines
            )
        } else {
            ""
        }

        val finalServiceName = if (isMobilePrepaid) {
            detectedProvider
                .ifEmpty {
                    labeledServiceName.takeIf { !MobileProductHelper.isGenericServiceLabel(it) }.orEmpty()
                }
                .ifEmpty { BillProfiles.get(category).shortName }
        } else {
            labeledServiceName.ifEmpty { BillProfiles.get(category).shortName }
        }

        val detailLabels = listOf(
            "TARIF/DAYA" to listOf("TARIF/DAYA", "TARIF / DAYA"),
            "STAND METER" to listOf("STAND METER", "ST. METER", "ST METER"),
            "PEMAKAIAN" to listOf("PEMAKAIAN", "M3", "CUBIC"),
            "LEMBAR" to listOf(
                "LEMBAR", "JML LEMBAR", "JUMLAH LEMBAR", "JML BLN",
                "TOTAL BILL STATEMENT", "BILL STATEMENT"
            ),
            "GOLONGAN" to listOf("GOLONGAN", "GOL"),
            "ALAMAT" to listOf("ALAMAT"),
            "CABANG" to listOf("CABANG"),
            "JML PESERTA" to listOf("JML PESERTA", "JUMLAH PESERTA"),
            "JML BULAN" to listOf("JML BULAN", "JUMLAH BULAN"),
            "PRODUK" to listOf("PRODUK", "NAMA PRODUK", "PAKET", "NAMA PAKET"),
            "SN" to listOf("SERIAL NUMBER", "NO. SN", "SN"),
            "ANGSURAN KE" to listOf("ANGSURAN KE", "PEMBAYARAN KE"),
            "TENOR" to listOf("TENOR"),
            "PROGRAM" to listOf("PROGRAM"),
            "JENIS TRANSAKSI" to listOf("JENIS TRANSAKSI")
        )

        val details = buildList {
            val cleanedPkgUpper = mobileInfo.cleanedPackage.uppercase(Locale.ROOT)
            val hasPrimaryPkg = isMobilePrepaid &&
                cleanedPkgUpper.isNotEmpty() &&
                cleanedPkgUpper != finalServiceName.uppercase(Locale.ROOT)
            if (hasPrimaryPkg) {
                val pkgLabel = if (category == "PAKET_DATA") "PAKET" else "PRODUK"
                add(BillDetailRow(pkgLabel, cleanedPkgUpper.take(64)))
            }
            for ((canonicalLabel, aliases) in detailLabels) {
                if (hasPrimaryPkg && (canonicalLabel == "PRODUK" || canonicalLabel == "PAKET")) continue
                val value = extractLabeledValue(lines, aliases).trim().uppercase(Locale.ROOT)
                if (value.isNotEmpty() && value != "-") {
                    add(BillDetailRow(canonicalLabel.take(16), value.take(64)))
                }
                if (size >= 12) break
            }
        }

        return ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            date = dateStr,
            ref = refStr,
            storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
            storeAddress = settings.storeAddress,
            footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
            amount = amount,
            adminFee = adminFee,
            note = noteStr,
            templateIndex = settings.templateFor(ReceiptType.TAGIHAN),
            serviceName = finalServiceName,
            billCategory = category,
            customerNo = customerNo,
            customerName = customerName,
            period = period,
            penalty = penalty,
            details = details
        )
    }

    private fun extractServiceName(lines: List<String>, upperFull: String): String {
        val labeled = extractLabeledValue(
            lines,
            listOf("LAYANAN", "PRODUK", "INSTANSI", "MERCHANT", "PENYEDIA", "JENIS TAGIHAN", "Biller"),
            excludeLabels = listOf("MERCHANT ORDER", "ORDER ID")
        )
        if (labeled.isNotEmpty()) return labeled.uppercase(Locale.ROOT)

        val knownServices = listOf(
            "BPJS KETENAGAKERJAAN", "BPJS KESEHATAN", "PLN PASCABAYAR", "PLN NON-TAGLIS",
            "PLN NONTAGLIS", "INDIHOME", "TELKOMSEL", "TELKOM", "FIFGROUP", "ADIRA FINANCE", "ADIRA",
            "WOM FINANCE", "HOME CREDIT", "KREDIVO", "AKULAKU", "INDODANA", "BAF",
            "BIZNET", "FIRST MEDIA", "MYREPUBLIC", "ICONNET", "SAMSAT", "PBB", "PGN"
        )
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            if (upper.contains("PDAM") || upper.contains("PERUMDA")) {
                return line.replace(Regex("(?i)^PEMBAYARAN\\s+"), "").trim().uppercase(Locale.ROOT).take(32)
            }
        }
        for (svc in knownServices) {
            val matched = if (svc == "TELKOM") {
                Regex("(^|[^A-Z0-9])TELKOM([^A-Z0-9]|$)").containsMatchIn(upperFull)
            } else {
                upperFull.contains(svc)
            }
            if (matched) return svc
        }
        if (upperFull.contains("ELECTRICITY BILL") ||
            upperFull.contains("ELECTRICITY BILLS") ||
            upperFull.contains("UNPAID ELECTRICITY") ||
            upperFull.contains("POSTPAID ELECTRICITY")
        ) {
            return "PLN PASCABAYAR"
        }
        if (upperFull.contains("WATER BILL")) {
            return "PDAM"
        }
        return ""
    }

    private fun extractToken20(lines: List<String>): String {
        val grouped = TOKEN_GROUPED_REGEX.find(lines.joinToString("\n"))
        if (grouped != null) {
            val digits = grouped.value.filter { it.isDigit() }
            if (digits.length == 20) return digits
        }

        for (i in lines.indices) {
            val m16 = TOKEN_16_GROUPED_REGEX.find(lines[i]) ?: continue
            val first16 = m16.groupValues[1].filter { it.isDigit() }
            if (first16.length != 16) continue
            for (offset in 1..2) {
                val nextLine = lines.getOrNull(i + offset) ?: continue
                val m4 = TOKEN_CONT_4_REGEX.find(nextLine) ?: continue
                return first16 + m4.groupValues[1]
            }
        }

        val labeled = extractLabeledValue(lines, listOf("TOKEN", "STROOM/TOKEN", "STROOM", "NO. TOKEN", "KODE TOKEN"))
        val labeledDigits = labeled.filter { it.isDigit() }
        if (labeledDigits.length == 20) return labeledDigits

        for (line in lines) {
            val digits = line.filter { it.isDigit() }
            if (digits.length == 20) return digits
        }
        return ""
    }

    private fun extractToken16Prefix(lines: List<String>): String {
        val upperJoined = lines.joinToString("\n").uppercase(Locale.ROOT)
        val hasPlnContext = listOf("TOKEN", "STROOM", "ELECTRIC METER", "KWH", "PLN").any {
            upperJoined.contains(it)
        }
        if (!hasPlnContext) return ""
        val match = TOKEN_16_GROUPED_REGEX.find(upperJoined) ?: return ""
        return match.groupValues[1].filter { it.isDigit() }.takeIf { it.length == 16 }.orEmpty()
    }

    private fun extractKwh(lines: List<String>): String {
        val labeled = extractLabeledValue(lines, listOf("KWH AMOUNT", "JML KWH", "JUMLAH KWH", "KWH"))
        val match = KWH_NUMBER_REGEX.find(labeled)
            ?: KWH_INLINE_REGEX.find(lines.joinToString("\n"))
        if (match != null) {
            return match.groupValues[1].replace(',', '.')
        }
        val ignored = listOf("RP", "IDR", "NOMINAL", "TOTAL", "TRANSFER", "PAYMENT", "ADMIN", "BILL")
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            if (ignored.any { upper.contains(it) }) continue
            val overlapMatch = KWH_OVERLAP_REGEX.find(line)
            if (overlapMatch != null) {
                return overlapMatch.groupValues[1].replace(',', '.')
            }
        }
        return ""
    }

    private fun extractDate(lines: List<String>): String? {
        val joined = lines.joinToString("\n")
        NUMERIC_DATE_REGEX.find(joined)?.let { m ->
            val p1 = m.groupValues[1].toIntOrNull() ?: return@let
            val p2 = m.groupValues[2].toIntOrNull() ?: return@let
            val p3 = m.groupValues[3].toIntOrNull() ?: return@let
            val (day, month, year) = if (m.groupValues[1].length == 4) {
                Triple(p3, p2, p1)
            } else {
                Triple(p1, p2, if (p3 < 100) 2000 + p3 else p3)
            }
            if (month in 1..12 && day in 1..31 && year in 2000..2100) {
                val time = normalizeTime(m.groupValues[4])
                return String.format(Locale.ROOT, "%02d-%02d-%04d %s", day, month, year, time)
            }
        }

        TEXT_DATE_REGEX.find(joined)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let
            val monthToken = m.groupValues[2].lowercase(Locale.ROOT).take(3)
            val month = MONTH_MAP[monthToken] ?: return@let
            val rawYear = m.groupValues[3].toIntOrNull() ?: return@let
            val year = if (rawYear < 100) 2000 + rawYear else rawYear
            if (day in 1..31 && year in 2000..2100) {
                val time = normalizeTime(m.groupValues[4])
                return String.format(Locale.ROOT, "%02d-%02d-%04d %s", day, month, year, time)
            }
        }
        return null
    }

    private fun normalizeTime(raw: String): String {
        val cleaned = raw.trim().replace('.', ':')
        if (cleaned.isEmpty()) return "00:00:00"
        val parts = cleaned.split(':')
        val hh = parts.getOrNull(0)?.padStart(2, '0') ?: "00"
        val mm = parts.getOrNull(1)?.padStart(2, '0') ?: "00"
        val ss = parts.getOrNull(2)?.padStart(2, '0') ?: "00"
        return "$hh:$mm:$ss"
    }

    private fun extractRef(lines: List<String>): String {
        val labels = listOf(
            "NO. REFERENSI", "NO REFERENSI", "NOMOR REFERENSI", "NO. REF", "NO REF",
            "REFERENCE NO.", "REFERENCE NO", "REFERENCE NUMBER",
            "TRANSACTION NO.", "TRANSACTION NO", "TRANSACTION NUMBER",
            "ID TRANSAKSI", "NO. TRANSAKSI", "NO TRANSAKSI", "NOMOR TRANSAKSI",
            "TRX ID", "TRANSACTION ID", "ID ORDER", "ORDER ID", "ID PESANAN",
            "ID DANA", "NO. ID DANA", "RRN", "KODE TRANSAKSI", "SERIAL NUMBER",
            "NO. SN", "SN", "REFERENSI", "REF"
        ).sortedByDescending { it.length }

        for (label in labels) {
            for (i in lines.indices) {
                val upper = lines[i].uppercase(Locale.ROOT)
                if (!matchesLabelPrefix(upper, label)) continue

                val after = stripLabelPrefix(lines[i], label)
                val (raw, valueLineIdx) = if (after.isNotEmpty() && after != "-" && after != ":") {
                    after to i
                } else if (i + 1 < lines.size) {
                    val next = lines[i + 1].trim()
                    if (next.isNotEmpty() && !looksLikeStandaloneLabel(next)) next to (i + 1) else continue
                } else {
                    continue
                }

                val firstToken = raw.split(' ').firstOrNull { token -> token.any { it.isDigit() } }
                    ?: raw.takeIf { it.isNotBlank() }
                    ?: continue
                if (firstToken.any { it.isDigit() } && !firstToken.contains(' ') &&
                    valueLineIdx + 1 < lines.size
                ) {
                    val cont = lines[valueLineIdx + 1].trim()
                    if (isRefContinuation(cont)) {
                        return firstToken + cont
                    }
                }
                return firstToken
            }
        }
        return ""
    }

    private fun isRefContinuation(line: String): Boolean {
        if (line.length < 6 || line.contains(' ')) return false
        if (!line.all { it.isLetterOrDigit() || it == '-' }) return false
        if (line.none { it.isDigit() }) return false
        if (looksLikeStandaloneLabel(line)) return false
        val upper = line.uppercase(Locale.ROOT)
        if (upper.startsWith("RP") || upper.startsWith("IDR")) return false
        if (line.startsWith("08") && line.length in 10..14 && line.all { it.isDigit() }) return false
        return true
    }

    private fun extractNote(lines: List<String>): String {
        return extractLabeledValue(
            lines,
            listOf("CATATAN", "BERITA", "KETERANGAN", "PESAN", "NOTE")
        ).take(80)
    }

    private fun extractAmount(lines: List<String>, type: ReceiptType): Long {
        val priorityLabels = when (type) {
            ReceiptType.TRF -> listOf(
                "NOMINAL TRANSFER", "JUMLAH TRANSFER", "JUMLAH KIRIM", "TRANSFER AMOUNT",
                "PAYMENT AMOUNT", "NOMINAL", "JUMLAH", "AMOUNT",
                "TOTAL PAYMENT", "TOTAL BAYAR", "TOTAL PEMBAYARAN", "TOTAL TRANSAKSI", "TOTAL"
            )
            ReceiptType.PLN -> listOf(
                "NOMINAL AMOUNT", "NOMINAL", "SUBTOTAL", "RP BAYAR",
                "TOTAL PAYMENT", "TOTAL BAYAR", "HARGA", "TAGIHAN", "TOTAL", "JUMLAH"
            )
            ReceiptType.TAGIHAN -> listOf(
                "RP TAG PLN", "UNPAID ELECTRICITY BILLS", "UNPAID ELECTRICITY BILL",
                "BILL AMOUNT", "TAGIHAN", "RP TAG", "NOMINAL", "IURAN",
                "JUMLAH TAGIHAN", "HARGA", "AMOUNT", "JUMLAH", "SUBTOTAL",
                "TOTAL BILL AMOUNT", "TOTAL PAYMENT", "TOTAL BAYAR", "TOTAL"
            )
        }

        // First pass: non-total exact priority labels (prefer base nominal over grand total if both exist)
        val baseLabels = priorityLabels.filterNot { it.startsWith("TOTAL") }
        val totalLabels = priorityLabels.filter { it.startsWith("TOTAL") }
        val rpCandidates = lines.mapNotNull { line ->
            val upper = line.uppercase(Locale.ROOT)
            if (IGNORED_AMOUNT_KEYWORDS.any { upper.contains(it) }) return@mapNotNull null
            if (!upper.contains("RP") && !upper.contains("IDR")) return@mapNotNull null
            parseRupiahFromLine(line)?.takeIf { it in 100L..500_000_000L }
        }

        if (type == ReceiptType.TRF) {
            val baseAmount = extractAmountByLabels(lines, baseLabels)?.takeIf { it > 0L }
            val sendMoneyAmount = extractSendMoneyAmount(lines)
            val totalAmount = extractAmountByLabels(lines, totalLabels)?.takeIf { it > 0L }
            val primary = baseAmount ?: sendMoneyAmount ?: totalAmount ?: rpCandidates.maxOrNull() ?: 0L
            if (primary <= 0L) return 0L
            val trfCandidates = buildList {
                baseAmount?.let { add(it) }
                sendMoneyAmount?.let { add(it) }
                totalAmount?.let { add(it) }
                addAll(rpCandidates)
            }
            return reconcileDroppedLeadingOne(primary, trfCandidates)
        }

        extractAmountByLabels(lines, baseLabels)?.let { if (it > 0L) return it }

        // Second pass: total labels
        extractAmountByLabels(lines, totalLabels)?.let { if (it > 0L) return it }

        // Fallback: largest plausible Rupiah amount on non-ignored lines
        return rpCandidates.maxOrNull() ?: 0L
    }

    private fun extractSendMoneyAmount(lines: List<String>): Long? {
        val match = SEND_MONEY_AMOUNT_REGEX.find(lines.joinToString(" ")) ?: return null
        return parseRupiahFromLine(match.groupValues[1])?.takeIf { it > 0L }
    }

    private fun reconcileDroppedLeadingOne(amount: Long, candidates: List<Long>): Long {
        if (amount <= 0L) return amount
        val expectedWithLeadingOne = "1$amount"
        return candidates.firstOrNull { candidate ->
            candidate > amount && candidate.toString() == expectedWithLeadingOne
        } ?: amount
    }

    private fun extractAmountByLabels(lines: List<String>, labels: List<String>): Long? {
        for (label in labels) {
            for (i in lines.indices) {
                val line = lines[i]
                val upper = line.uppercase(Locale.ROOT)
                if (IGNORED_AMOUNT_KEYWORDS.any { upper.contains(it) }) continue
                if (!matchesLabelPrefix(upper, label)) continue

                val after = stripLabelPrefix(line, label)
                val inlineVal = parseRupiahFromLine(after)
                if (inlineVal != null && inlineVal > 0L) return inlineVal

                if (after.isEmpty() && i + 1 < lines.size) {
                    val nextLine = lines[i + 1]
                    val nextUpper = nextLine.uppercase(Locale.ROOT)
                    if (IGNORED_AMOUNT_KEYWORDS.none { nextUpper.contains(it) }) {
                        val nextVal = parseRupiahFromLine(nextLine)
                        if (nextVal != null && nextVal > 0L) return nextVal
                    }
                }
            }
        }
        return null
    }

    private fun extractOptionalAmountByLabels(lines: List<String>, labels: List<String>): Long? {
        for (label in labels) {
            for (i in lines.indices) {
                val line = lines[i]
                val upper = line.uppercase(Locale.ROOT)
                if (!matchesLabelPrefix(upper, label)) continue
                val after = stripLabelPrefix(line, label)
                val inlineVal = parseRupiahFromLine(after)
                if (inlineVal != null) return inlineVal
                if (after.isEmpty() && i + 1 < lines.size) {
                    val nextVal = parseRupiahFromLine(lines[i + 1])
                    if (nextVal != null) return nextVal
                }
            }
        }
        return null
    }

    private fun extractLabeledValue(
        lines: List<String>,
        labels: List<String>,
        excludeLabels: List<String> = emptyList()
    ): String {
        return extractLabeledValueWithIndex(lines, labels, excludeLabels)?.first.orEmpty()
    }

    private fun extractLabeledValueWithIndex(
        lines: List<String>,
        labels: List<String>,
        excludeLabels: List<String> = emptyList()
    ): Pair<String, Int>? {
        val sortedLabels = labels.sortedByDescending { it.length }
        for (label in sortedLabels) {
            for (i in lines.indices) {
                val line = lines[i]
                val upper = line.uppercase(Locale.ROOT)
                if (excludeLabels.any { upper.contains(it) }) continue
                if (!matchesLabelPrefix(upper, label)) continue

                val after = stripLabelPrefix(line, label)
                if (after.isNotEmpty() && after != "-" && after != ":") {
                    return after to i
                }
                if (i + 1 < lines.size) {
                    val next = lines[i + 1].trim()
                    if (next.isNotEmpty() && !looksLikeStandaloneLabel(next)) {
                        return next to (i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun matchesLabelPrefix(upperLine: String, label: String): Boolean {
        val upperLabel = label.uppercase(Locale.ROOT)
        if (!upperLine.startsWith(upperLabel)) return false
        if (upperLine.length == upperLabel.length) return true
        val next = upperLine[upperLabel.length]
        return next == ' ' || next == ':' || next == '\t' || next == '-' || next == '='
    }

    private fun stripLabelPrefix(line: String, label: String): String {
        return line.substring(label.length).trim().trimStart(':', '-', '=', ' ').trim()
    }

    private fun looksLikeStandaloneLabel(line: String): Boolean {
        val upper = line.uppercase(Locale.ROOT).trimEnd(':')
        val knownHeaders = listOf(
            "NOMINAL", "JUMLAH", "TOTAL", "TOTAL BAYAR", "BIAYA ADMIN", "ADMIN",
            "TANGGAL", "WAKTU", "NO. REF", "NO REF", "ID TRANSAKSI", "STATUS",
            "CATATAN", "BERITA", "PENGIRIM", "PENERIMA", "SUMBER DANA", "BANK TUJUAN",
            "NO. REKENING", "REKENING TUJUAN", "DETAIL TRANSAKSI", "RINCIAN",
            "METODE PEMBAYARAN", "KETERANGAN", "NO. METER", "IDPEL", "TOKEN",
            "STROOM", "TARIF/DAYA", "PERIODE", "DENDA",
            "RECEIVER DETAIL", "RECIPIENT DETAIL", "TRANSACTION DETAIL",
            "PAYMENT METHOD", "DANA ACCOUNT", "TRANSACTION ID", "MERCHANT ORDER ID"
        )
        return knownHeaders.any { upper == it } || line.endsWith(":")
    }

    private fun extractDanaRecipientName(lines: List<String>): String {
        for (i in lines.indices) {
            val upper = lines[i].uppercase(Locale.ROOT)
            if (upper.startsWith("KIRIM KE") || upper.startsWith("TRANSFER KE")) {
                val inline = stripLabelPrefix(lines[i], if (upper.startsWith("KIRIM KE")) "KIRIM KE" else "TRANSFER KE")
                if (inline.isNotEmpty()) return sanitizePersonName(inline)
                if (i + 1 < lines.size) return sanitizePersonName(lines[i + 1])
            }
            if (upper.contains("•") || upper.contains("****")) {
                if (i > 0) {
                    val prev = lines[i - 1]
                    val prevUpper = prev.uppercase(Locale.ROOT)
                    if (!prevUpper.contains("RP") && !prevUpper.contains("BANK") &&
                        !prevUpper.contains("SUMBER") && !prevUpper.contains("BERHASIL") &&
                        !prevUpper.contains("TOTAL") && !prevUpper.contains("ADMIN") &&
                        !prevUpper.startsWith("FROM ") && !prevUpper.startsWith("DARI ")
                    ) {
                        val cleaned = sanitizePersonName(prev)
                        if (cleaned.length >= 3) return cleaned
                    }
                }
            }
        }
        return ""
    }

    private fun extractNameNearBank(lines: List<String>): String {
        for (i in lines.indices) {
            val upper = lines[i].uppercase(Locale.ROOT)
            if (upper.contains("BANK ") && i > 0) {
                val candidate = sanitizePersonName(lines[i - 1])
                if (candidate.length >= 3 && !IGNORED_NAME_WORDS.any { candidate.uppercase(Locale.ROOT).contains(it) }) {
                    return candidate
                }
            }
        }
        return ""
    }

    private fun extractDanaSenderBank(lines: List<String>): String {
        for (i in lines.indices) {
            val upper = lines[i].uppercase(Locale.ROOT)
            if (upper.contains("SUMBER DANA") || upper.contains("METODE PEMBAYARAN") || upper.contains("DIBAYAR DENGAN")) {
                val inline = detectBankName(upper)
                if (inline.isNotEmpty()) return inline
                if (i + 1 < lines.size) {
                    val nextBank = detectBankName(lines[i + 1].uppercase(Locale.ROOT))
                    if (nextBank.isNotEmpty()) return nextBank
                }
            }
        }
        return ""
    }

    private fun detectRecipientBank(lines: List<String>, upperFull: String): String {
        val ewalletAccountPrefixes = listOf(
            "DANA ACCOUNT" to "DANA",
            "OVO ACCOUNT" to "OVO",
            "GOPAY ACCOUNT" to "GOPAY",
            "SHOPEEPAY ACCOUNT" to "SHOPEEPAY",
            "LINKAJA ACCOUNT" to "LINKAJA"
        )
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            for ((prefix, wallet) in ewalletAccountPrefixes) {
                if (matchesLabelPrefix(upper, prefix)) return wallet
            }
        }

        val ignoredHints = listOf(
            "SUMBER", "PENGIRIM", "DARI", "ID DANA", "NO. ID", "NO ID",
            "DANA ID", "DANA PROTECTION", "SECURED BY", "DANA BALANCE",
            "SALDO", "ID TRANSAKSI", "NO. REF", "NO REF", "ORDER ID",
            "METODE PEMBAYARAN", "DIBAYAR DENGAN",
            "PAYMENT METHOD", "SOURCE OF FUND", "PAID WITH"
        )
        // Prefer bank name sitting on the same line as an account/masked number (e.g., "BCA •••• 1234")
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            if (ignoredHints.any { upper.contains(it) }) continue
            if (ACCOUNT_TOKEN_REGEX.containsMatchIn(line)) {
                val bank = detectBankName(upper)
                if (bank.isNotEmpty()) return bank
            }
        }
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            if (ignoredHints.any { upper.contains(it) }) continue
            val bank = detectBankName(upper)
            if (bank.isNotEmpty()) return bank
        }
        return detectBankName(upperFull)
    }

    private fun detectBankName(upper: String): String {
        for ((canonical, aliases) in BANK_ALIASES) {
            for (alias in aliases) {
                val pattern = Regex("(^|[^A-Z])${Regex.escape(alias)}([^A-Z]|$)")
                if (pattern.containsMatchIn(upper)) return canonical
            }
        }
        return ""
    }

    private fun normalizeBankName(raw: String): String {
        if (raw.isBlank()) return ""
        val detected = detectBankName(raw.uppercase(Locale.ROOT))
        return detected.ifEmpty { raw.trim().uppercase(Locale.ROOT).take(24) }
    }

    private fun extractFallbackAccountNumber(
        lines: List<String>,
        excludeSender: Boolean,
        excludeRef: String = ""
    ): String {
        val refDigits = excludeRef.filter { it.isDigit() }
        for (line in lines) {
            val upper = line.uppercase(Locale.ROOT)
            if (excludeSender && (
                    upper.contains("SUMBER") || upper.contains("PENGIRIM") || upper.contains("DARI") ||
                        upper.contains("SENDER") || upper.contains("FROM")
                    )
            ) continue
            if (upper.contains("REF") || upper.contains("REFERENCE") ||
                upper.contains("ORDER") || upper.contains("TRANSAKSI") ||
                upper.contains("TRANSACTION") ||
                upper.contains("ID DANA") || upper.contains("DANA ID") ||
                upper.contains("MERCHANT ORDER") ||
                upper.contains("DANA PROTECTION") || upper.contains("SECURED BY") ||
                upper.contains("RP") || upper.contains("WIB") ||
                upper.contains("WITA") || upper.contains("WIT")
            ) continue
            val token = extractAccountToken(line)
            if (token.isEmpty()) continue
            val hasMask = token.contains('*') || token.contains('•')
            val digitCount = token.count { it.isDigit() }
            if (!hasMask && digitCount > 16) continue
            if (!hasMask && refDigits.isNotEmpty() && token.filter { it.isDigit() } == refDigits) continue
            if (token.length >= 6 && (digitCount >= 4 || hasMask)) {
                return token
            }
        }
        return ""
    }

    private fun extractAccountToken(raw: String): String {
        if (raw.isBlank()) return ""
        MASKED_ACCOUNT_REGEX.findAll(raw).forEach { m ->
            val candidate = m.value
            val maskCount = candidate.count { it == '*' || it == '•' || it == '·' || it == 'x' || it == 'X' }
            val digitCount = candidate.count { it.isDigit() }
            if (maskCount >= 2 && digitCount >= 3) {
                return candidate
                    .replace('•', '*')
                    .replace('·', '*')
                    .replace('x', '*')
                    .replace('X', '*')
                    .filter { it.isDigit() || it == '*' }
            }
        }
        val match = ACCOUNT_TOKEN_REGEX.find(raw)
        return match?.value?.replace(" ", "").orEmpty()
    }

    private fun findSectionStart(lines: List<String>, startLabels: List<String>): Int? {
        for (label in startLabels) {
            for (i in lines.indices) {
                if (matchesLabelPrefix(lines[i].uppercase(Locale.ROOT), label)) {
                    return i
                }
            }
        }
        return null
    }

    private fun buildSectionRange(lines: List<String>, startIdx: Int, stopLabels: List<String>): IntRange {
        for (i in (startIdx + 1) until lines.size) {
            val upper = lines[i].uppercase(Locale.ROOT)
            if (stopLabels.any { matchesLabelPrefix(upper, it) }) {
                return startIdx until i
            }
        }
        return startIdx until lines.size
    }

    private fun sanitizePersonName(raw: String): String {
        val cleaned = raw
            .replace(Regex("(?i)\\b(rp|idr)\\s*[\\d.,]+"), "")
            .replace(Regex("[•*]{2,}\\s*\\d*"), "")
            .trim()
            .trim('-', ':', '|', '•')
            .trim()
        if (cleaned.length < 2) return ""
        val upper = cleaned.uppercase(Locale.ROOT)
        if (IGNORED_NAME_WORDS.any { upper == it }) return ""
        return cleaned.take(40)
    }

    private fun parseRupiahFromLine(raw: String): Long? {
        if (raw.isBlank()) return null
        val ocrNormalized = normalizeRupiahOcr(raw)
        val match = RUPIAH_VALUE_REGEX.find(ocrNormalized) ?: return null
        val numPart = match.groupValues[1].trim()
        if (numPart.isEmpty()) return null
        val normalized = numPart.replace(Regex("[.,]\\d{1,2}$"), "")
        val digits = normalized.filter { it.isDigit() }
        return digits.toLongOrNull()
    }

    companion object {
        internal fun normalizeRupiahOcr(raw: String): String {
            if (raw.isBlank()) return raw
            val withCurrency = RP_OCR_TOKEN_REGEX.replace(raw) { m ->
                val prefix = m.groupValues[1]
                val token = m.groupValues[2]
                val realDigits = token.count { it.isDigit() }
                if (realDigits < 2) {
                    m.value
                } else {
                    val fixed = token
                        .replace(Regex("[Il|!i\\]\\[]"), "1")
                        .replace(Regex("/(?=\\d|[.,])"), "1")
                        .replace(Regex("[Oo]"), "0")
                    prefix + fixed
                }
            }
            return STANDALONE_OCR_LEADING_ONE_REGEX.replace(withCurrency) { m ->
                "1" + m.groupValues[1]
            }
        }

        private val RP_OCR_TOKEN_REGEX = Regex(
            "(?i)\\b((?:RP|IDR)\\.?\\s*)([\\d.,Il|!i\\]\\[/Oo]+)"
        )
        private val STANDALONE_OCR_LEADING_ONE_REGEX = Regex(
            "(?<=^|[\\s:=-])[Il|!](\\d{1,2}(?:[.,]\\d{3})+)(?=$|[\\s,;:).\\-])"
        )
        private val PURE_MOBILE_PHONE_REGEX = Regex(
            "^\\s*(?:\\+?62[\\s-]?|0)8\\d(?:[\\s-]?\\d){5,12}\\s*$"
        )
        private val TOKEN_GROUPED_REGEX = Regex("\\b(\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}[\\s-]\\d{4})\\b")
        private val TOKEN_16_GROUPED_REGEX = Regex("\\b(\\d{4}[\\s-]\\d{4}[\\s-]\\d{4}[\\s-]\\d{4})\\b")
        private val TOKEN_CONT_4_REGEX = Regex("^\\s*(\\d{4})(?!\\d)")
        private val DANA_TOKEN_SUMMARY_REGEX = Regex(
            "(?:TOKEN\\s+LISTRIK|PLN\\s+TOKEN|LISTRIK\\s+PRABAYAR|TOKEN\\s+PLN)\\s+(?:\\d+(?:[.,]\\d+)?\\s*(?:RB|K|JT|RIBU|JUTA|000)?\\s+)?(\\d{11,12})(?:\\s+([A-Za-z][A-Za-z .'/-]{1,35}))?",
            RegexOption.IGNORE_CASE
        )
        private val KWH_OVERLAP_REGEX = Regex(
            "(?i)(?:KWH\\s*AMOUNT|KWH|AMOUNT|MOUNT)\\s*[:=]\\s*(\\d{1,4}[.,]\\d{1,2})(?!\\d)"
        )
        private val SEND_MONEY_TO_REGEX = Regex(
            "(?:send money|kirim uang)\\s+(?:rp|idr)?\\.?\\s*[\\d.,Il|!i\\]\\[/Oo]+\\s+(?:to|ke)\\s+([A-Za-z][A-Za-z .'-]{1,40}?)\\s*[-–—]\\s*([\\d*•xX]{6,})",
            RegexOption.IGNORE_CASE
        )
        private val SEND_MONEY_AMOUNT_REGEX = Regex(
            "(?:send money|kirim uang)\\s+((?:rp|idr)?\\.?\\s*[\\d.,Il|!i\\]\\[/Oo]+)",
            RegexOption.IGNORE_CASE
        )
        private val TARIF_DAYA_REGEX = Regex("\\b([A-Z]\\d[A-Z]?\\s*/\\s*\\d{3,6})\\b", RegexOption.IGNORE_CASE)
        private val KWH_NUMBER_REGEX = Regex("(\\d+(?:[.,]\\d+)?)")
        private val KWH_INLINE_REGEX = Regex("(\\d+(?:[.,]\\d+)?)\\s*KWH", RegexOption.IGNORE_CASE)
        private val NUMERIC_DATE_REGEX = Regex(
            "\\b(\\d{1,4})[/-](\\d{1,2})[/-](\\d{2,4})(?:[\\s,T]+(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?))?"
        )
        private val TEXT_DATE_REGEX = Regex(
            "\\b(\\d{1,2})\\s+(Jan(?:uari)?|Feb(?:ruari)?|Mar(?:et)?|Apr(?:il)?|Mei|May|Jun(?:i)?|Jul(?:i)?|Agu(?:stus)?|Aug(?:ust)?|Sep(?:tember)?|Okt(?:ober)?|Oct(?:ober)?|Nov(?:ember)?|Des(?:ember)?|Dec(?:ember)?)\\s+(\\d{2,4})(?:[\\s,•·-]+(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?))?",
            RegexOption.IGNORE_CASE
        )
        private val RUPIAH_VALUE_REGEX = Regex(
            "(?:RP|IDR)?\\.?\\s*(\\d{1,3}(?:[.,]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)",
            RegexOption.IGNORE_CASE
        )
        private val MASKED_ACCOUNT_REGEX = Regex("((?:[*•·xX][*•·xX\\sA-Za-z+._-]{0,14}?\\d{3,6})|(?:\\d{2,6}[*•·xX]{2,}[*•·xX\\s\\d]{2,}))")
        private val ACCOUNT_TOKEN_REGEX = Regex("([*•xX]{2,}[\\d*•xX -]{2,}|\\d[\\d -]{5,}\\d)")

        private val MONTH_MAP = mapOf(
            "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4,
            "mei" to 5, "may" to 5, "jun" to 6, "jul" to 7,
            "agu" to 8, "aug" to 8, "sep" to 9, "okt" to 10,
            "oct" to 10, "nov" to 11, "des" to 12, "dec" to 12
        )

        private val FROM_SECTION_LABELS = listOf("FROM", "DARI", "PENGIRIM", "SENDER DETAIL", "SENDER")
        private val TO_SECTION_LABELS = listOf(
            "RECEIVER DETAIL", "RECIPIENT DETAIL", "TO", "KEPADA", "PENERIMA", "RECEIVER", "RECIPIENT"
        )
        private val SECTION_STOP_LABELS = listOf(
            "TRANSFER AMOUNT", "PAYMENT AMOUNT", "NOMINAL", "JUMLAH", "AMOUNT",
            "TOTAL PAYMENT", "TOTAL BAYAR", "TOTAL", "BIAYA ADMIN", "ADMIN",
            "TRANSACTION NO.", "TRANSACTION NO", "TRANSACTION NUMBER",
            "TRANSACTION ID", "TRANSACTION DETAIL", "TRANSACTION TIME",
            "REFERENCE NO.", "REFERENCE NO", "NO. REF", "NO REF",
            "TRANSFER METHOD", "PAYMENT METHOD", "STATUS",
            "TANGGAL", "WAKTU", "CATATAN", "NOTE", "MERCHANT ORDER"
        )

        private val IGNORED_AMOUNT_KEYWORDS = listOf(
            "BIAYA ADMIN", "ADMIN FEE", "ADMIN", "BIAYA TRANSAKSI", "BIAYA LAYANAN",
            "BIAYA TRANSFER", "SALDO", "CASHBACK", "DISKON", "POTONGAN", "PROMO",
            "KODE UNIK", "MATERAI", "METERAI", "PPN", "PPJ", "DENDA"
        )

        private val IGNORED_NAME_WORDS = listOf(
            "BERHASIL", "SUKSES", "TRANSFER BERHASIL", "TRANSAKSI BERHASIL",
            "DETAIL TRANSAKSI", "BUKTI TRANSAKSI", "PEMBAYARAN BERHASIL", "SELESAI"
        )

        private val BANK_ALIASES: List<Pair<String, List<String>>> = listOf(
            "BCA DIGITAL" to listOf("BCA DIGITAL", "BLU"),
            "BCA SYARIAH" to listOf("BCA SYARIAH"),
            "BCA" to listOf("BCA", "BANK CENTRAL ASIA"),
            "BRI" to listOf("BRI", "BRIMO", "BANK RAKYAT INDONESIA"),
            "BNI" to listOf("BNI", "BANK NEGARA INDONESIA"),
            "MANDIRI" to listOf("MANDIRI", "LIVIN", "BANK MANDIRI"),
            "BSI" to listOf("BSI", "BANK SYARIAH INDONESIA"),
            "SEABANK" to listOf("SEABANK", "SEA BANK"),
            "BANK JAGO" to listOf("BANK JAGO", "JAGO"),
            "CIMB NIAGA" to listOf("CIMB NIAGA", "CIMB"),
            "PERMATA" to listOf("PERMATA", "BANK PERMATA"),
            "DANAMON" to listOf("DANAMON", "BANK DANAMON"),
            "BTN" to listOf("BTN", "BANK BTN"),
            "BTPN" to listOf("BTPN", "JENIUS"),
            "OCBC" to listOf("OCBC", "OCBC NISP"),
            "PANIN" to listOf("PANIN"),
            "MAYBANK" to listOf("MAYBANK"),
            "SINARMAS" to listOf("SINARMAS"),
            "MEGA" to listOf("BANK MEGA"),
            "NEO" to listOf("NEOBANK", "NEO COMMERCE", "BNC"),
            "ALLO BANK" to listOf("ALLO BANK"),
            "SHOPEEPAY" to listOf("SHOPEEPAY", "SHOPEE PAY"),
            "GOPAY" to listOf("GOPAY", "GO-PAY"),
            "LINKAJA" to listOf("LINKAJA", "LINK AJA"),
            "OVO" to listOf("OVO"),
            "DANA" to listOf("DANA")
        )

        private fun currentTimestampStr(): String {
            return SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        }
    }
}
