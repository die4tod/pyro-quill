package com.pyroquill.app.printer

import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import java.text.Normalizer
import kotlin.math.abs

data class ReceiptSegment(
    val text: String,
    val editKey: String? = null,
    val editLabel: String? = null,
    val isNumeric: Boolean = false
)

data class ReceiptLine(
    val segments: List<ReceiptSegment> = emptyList(),
    val bold: Boolean = false,
    val doubleSize: Boolean = false,
    val feedLines: Int = 0,
    val centered: Boolean = false
) {
    val isFeed: Boolean get() = feedLines > 0
    fun plainText(): String = segments.joinToString("") { it.text }.trimEnd()
}

sealed interface PrintCommand {
    data class Feed(val lines: Int) : PrintCommand
    data class TextLine(
        val text: String,
        val bold: Boolean = false,
        val doubleSize: Boolean = false
    ) : PrintCommand
}

object ReceiptEngine {
    const val WIDTH = 32

    fun cleanAscii(value: String?, keepCase: Boolean = false): String {
        if (value.isNullOrEmpty()) return ""
        val normalized = Normalizer.normalize(value, Normalizer.Form.NFKD)
            .replace(Regex("[\\u0300-\\u036f]"), "")
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("[^\\x20-\\x7E]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (keepCase) normalized else normalized.uppercase()
    }

    fun formatRupiah(value: Long): String {
        val sign = if (value < 0) "-" else ""
        val digits = abs(value).toString()
        val grouped = buildString {
            for (i in digits.indices) {
                if (i > 0 && (digits.length - i) % 3 == 0) append('.')
                append(digits[i])
            }
        }
        return "${sign}RP $grouped"
    }

    fun formatToken(value: String?): String {
        val digits = value.orEmpty().filter { it.isDigit() }
        if (digits.isEmpty()) return "-"
        return digits.chunked(4).joinToString(" ")
    }

    fun wrapText(text: String, width: Int): List<String> {
        val safeWidth = width.coerceAtLeast(1)
        val words = text.split(' ').filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            var w = word
            while (w.length > safeWidth) {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    current = ""
                }
                lines.add(w.substring(0, safeWidth))
                w = w.substring(safeWidth)
            }
            if (w.isEmpty()) continue
            current = when {
                current.isEmpty() -> w
                current.length + 1 + w.length <= safeWidth -> "$current $w"
                else -> {
                    lines.add(current)
                    w
                }
            }
        }
        if (current.isNotEmpty() || lines.isEmpty()) {
            lines.add(current)
        }
        return lines
    }
}

class ReceiptBuilder(val width: Int = ReceiptEngine.WIDTH) {
    private val mutableLines = mutableListOf<ReceiptLine>()
    val lines: List<ReceiptLine> get() = mutableLines

    fun pushLine(
        segments: List<ReceiptSegment>,
        bold: Boolean = false,
        doubleSize: Boolean = false,
        centered: Boolean = false
    ): ReceiptBuilder {
        mutableLines.add(
            ReceiptLine(
                segments = segments,
                bold = bold,
                doubleSize = doubleSize,
                centered = centered
            )
        )
        return this
    }

    fun feed(count: Int = 1): ReceiptBuilder {
        if (count > 0) mutableLines.add(ReceiptLine(feedLines = count))
        return this
    }

    fun sep(ch: Char = '-'): ReceiptBuilder {
        return pushLine(listOf(ReceiptSegment(ch.toString().repeat(width))))
    }

    fun center(
        text: String?,
        bold: Boolean = false,
        doubleSize: Boolean = false,
        keepCase: Boolean = false,
        editKey: String? = null,
        editLabel: String? = null,
        isNumeric: Boolean = false
    ): ReceiptBuilder {
        val effectiveWidth = if (doubleSize) width / 2 else width
        val clean = ReceiptEngine.cleanAscii(text, keepCase)
        for (line in ReceiptEngine.wrapText(clean, effectiveWidth)) {
            val pad = ((effectiveWidth - line.length) / 2).coerceAtLeast(0)
            val segs = buildList {
                if (pad > 0) add(ReceiptSegment(" ".repeat(pad)))
                add(ReceiptSegment(line, editKey, editLabel, isNumeric))
            }
            pushLine(segs, bold = bold, doubleSize = doubleSize, centered = true)
        }
        return this
    }

    fun left(
        text: String?,
        bold: Boolean = false,
        keepCase: Boolean = false,
        editKey: String? = null,
        editLabel: String? = null,
        isNumeric: Boolean = false
    ): ReceiptBuilder {
        val clean = ReceiptEngine.cleanAscii(text, keepCase)
        for (line in ReceiptEngine.wrapText(clean, width)) {
            pushLine(listOf(ReceiptSegment(line, editKey, editLabel, isNumeric)), bold = bold)
        }
        return this
    }

    fun prefixedValue(
        prefix: String,
        value: String?,
        editKey: String,
        editLabel: String,
        bold: Boolean = false,
        doubleSize: Boolean = false,
        keepCase: Boolean = false,
        isNumeric: Boolean = false,
        centered: Boolean = false
    ): ReceiptBuilder {
        val effectiveWidth = if (doubleSize) width / 2 else width
        val cleanPrefix = ReceiptEngine.cleanAscii(prefix, keepCase)
        val cleanVal = ReceiptEngine.cleanAscii(value, keepCase).ifEmpty { "-" }
        val sep = if (prefix.endsWith(" ") && cleanPrefix.isNotEmpty()) " " else ""
        val fullPrefix = cleanPrefix + sep
        val fullText = fullPrefix + cleanVal
        ReceiptEngine.wrapText(fullText, effectiveWidth).forEachIndexed { idx, line ->
            val segs = buildList {
                if (centered) {
                    val pad = ((effectiveWidth - line.length) / 2).coerceAtLeast(0)
                    if (pad > 0) add(ReceiptSegment(" ".repeat(pad)))
                }
                if (idx == 0 && line.startsWith(fullPrefix) && line.length > fullPrefix.length) {
                    add(ReceiptSegment(fullPrefix))
                    add(ReceiptSegment(line.removePrefix(fullPrefix), editKey, editLabel, isNumeric))
                } else if (idx == 0 && line == cleanPrefix) {
                    add(ReceiptSegment(line))
                } else {
                    add(ReceiptSegment(line, editKey, editLabel, isNumeric))
                }
            }
            pushLine(segs, bold = bold, doubleSize = doubleSize, centered = centered)
        }
        return this
    }

    fun kv(
        label: String,
        value: String?,
        labelWidth: Int = 11,
        bold: Boolean = false,
        editKey: String? = null,
        editLabel: String? = null,
        isNumeric: Boolean = false
    ): ReceiptBuilder {
        val k = ReceiptEngine.cleanAscii(label)
        val v = ReceiptEngine.cleanAscii(value).ifEmpty { "-" }
        val baseLen = maxOf(labelWidth, k.length)
        if (baseLen + 2 > width - 8) {
            pushLine(listOf(ReceiptSegment("$k:")), bold = bold)
            for (line in ReceiptEngine.wrapText(v, width - 2)) {
                pushLine(
                    listOf(
                        ReceiptSegment("  "),
                        ReceiptSegment(line, editKey, editLabel, isNumeric)
                    ),
                    bold = bold
                )
            }
            return this
        }
        val prefix = k + " ".repeat((baseLen - k.length).coerceAtLeast(0)) + ": "
        val valueWidth = (width - prefix.length).coerceAtLeast(4)
        ReceiptEngine.wrapText(v, valueWidth).forEachIndexed { idx, line ->
            val leftPart = if (idx == 0) prefix else " ".repeat(prefix.length)
            pushLine(
                listOf(
                    ReceiptSegment(leftPart),
                    ReceiptSegment(line, editKey, editLabel, isNumeric)
                ),
                bold = bold
            )
        }
        return this
    }

    fun lr(
        label: String,
        value: String?,
        bold: Boolean = false,
        editKey: String? = null,
        editLabel: String? = null,
        isNumeric: Boolean = false
    ): ReceiptBuilder {
        val k = ReceiptEngine.cleanAscii(label)
        val v = ReceiptEngine.cleanAscii(value).ifEmpty { "-" }
        if (k.length + 1 + v.length <= width) {
            val spaces = width - k.length - v.length
            pushLine(
                listOf(
                    ReceiptSegment(k + " ".repeat(spaces)),
                    ReceiptSegment(v, editKey, editLabel, isNumeric)
                ),
                bold = bold
            )
            return this
        }
        pushLine(listOf(ReceiptSegment(k)), bold = bold)
        for (line in ReceiptEngine.wrapText(v, width)) {
            val pad = (width - line.length).coerceAtLeast(0)
            pushLine(
                listOf(
                    ReceiptSegment(" ".repeat(pad)),
                    ReceiptSegment(line, editKey, editLabel, isNumeric)
                ),
                bold = bold
            )
        }
        return this
    }

    fun money(
        label: String,
        amount: Long,
        bold: Boolean = false,
        editKey: String? = null,
        editLabel: String? = null
    ): ReceiptBuilder {
        return lr(
            label = label,
            value = ReceiptEngine.formatRupiah(amount),
            bold = bold,
            editKey = editKey,
            editLabel = editLabel,
            isNumeric = true
        )
    }

    fun header(storeName: String, storeAddress: String, bigStoreFont: Boolean): ReceiptBuilder {
        center(
            text = storeName.ifBlank { "PYRO QUILL CELL" },
            bold = true,
            doubleSize = bigStoreFont,
            editKey = "storeName",
            editLabel = "NAMA TOKO"
        )
        if (storeAddress.isNotBlank()) {
            center(
                text = storeAddress,
                editKey = "storeAddress",
                editLabel = "ALAMAT"
            )
        }
        return this
    }

    fun note(text: String, sepChar: Char = '-'): ReceiptBuilder {
        val clean = ReceiptEngine.cleanAscii(text)
        if (clean.isEmpty()) return this
        val lastLine = mutableLines.lastOrNull()?.plainText().orEmpty()
        val alreadyHasSeparator = lastLine.length == width && lastLine.all { it == '=' || it == '-' }
        if (!alreadyHasSeparator) {
            sep(sepChar)
        }
        left("CATATAN:")
        left(clean, editKey = "note", editLabel = "CATATAN")
        return this
    }

    fun footer(footerText: String, status: String = "TRANSAKSI BERHASIL"): ReceiptBuilder {
        feed(1)
        center(status, bold = true)
        center(
            text = footerText.ifBlank { "TERIMA KASIH" },
            bold = true,
            editKey = "footer",
            editLabel = "FOOTER"
        )
        return this
    }

    fun toPrintCommands(): List<PrintCommand> {
        return mutableLines.map { line ->
            if (line.isFeed) {
                PrintCommand.Feed(line.feedLines)
            } else {
                PrintCommand.TextLine(
                    text = line.plainText(),
                    bold = line.bold,
                    doubleSize = line.doubleSize
                )
            }
        }
    }
}

object ReceiptTemplates {

    private val EWALLET_NAMES = setOf("DANA", "OVO", "GOPAY", "SHOPEEPAY", "LINKAJA")

    fun build(record: ReceiptRecord, settings: AppSettings): ReceiptBuilder {
        val builder = ReceiptBuilder(ReceiptEngine.WIDTH)
        val store = record.storeName.ifBlank { settings.storeName }.ifBlank { "PYRO QUILL CELL" }
        val addr = record.storeAddress.ifBlank { settings.storeAddress }
        val footerText = record.footer.ifBlank { settings.storeFooter }.ifBlank { "TERIMA KASIH" }

        builder.header(store, addr, settings.storeFontLarge)

        when (record.type) {
            ReceiptType.TRF -> buildTrf(record, settings, builder, footerText)
            ReceiptType.PLN -> buildPln(record, settings, builder, footerText)
            ReceiptType.TAGIHAN -> buildTagihan(record, settings, builder, footerText)
        }
        return builder
    }

    private fun hasValue(v: String?): Boolean {
        val t = v?.trim().orEmpty()
        return t.isNotEmpty() && t != "-"
    }

    private fun displayRef(ref: String, settings: AppSettings): String {
        val raw = ref.trim().ifEmpty { "-" }
        return if (settings.cutRefLast8 && raw.length > 8) raw.takeLast(8) else raw
    }

    private fun splitDateTime(dateTime: String): Pair<String, String> {
        val parts = dateTime.trim().split(Regex("\\s+"), limit = 2)
        return parts.getOrElse(0) { "" } to parts.getOrElse(1) { "" }
    }

    private fun addPairLine(
        rb: ReceiptBuilder,
        first: String,
        firstKey: String,
        firstLabel: String,
        second: String,
        secondKey: String,
        secondLabel: String,
        joiner: String = " "
    ) {
        val a = ReceiptEngine.cleanAscii(first)
        val b = ReceiptEngine.cleanAscii(second)
        if (a.isEmpty() && b.isEmpty()) return
        if (a.isNotEmpty() && b.isNotEmpty() && a.length + joiner.length + b.length <= rb.width) {
            rb.pushLine(
                listOf(
                    ReceiptSegment(a, firstKey, firstLabel),
                    ReceiptSegment(joiner),
                    ReceiptSegment(b, secondKey, secondLabel)
                )
            )
            return
        }
        if (a.isNotEmpty()) rb.left(a, editKey = firstKey, editLabel = firstLabel)
        if (b.isNotEmpty()) rb.left(b, editKey = secondKey, editLabel = secondLabel)
    }

    private fun buildTrf(
        d: ReceiptRecord,
        s: AppSettings,
        rb: ReceiptBuilder,
        footerText: String
    ) {
        val (dateOnly, timeOnly) = splitDateTime(d.date)
        val dispRef = displayRef(d.ref, s)
        val totalStr = ReceiptEngine.formatRupiah(AdminFeeCalculator.calculateDisplayTotal(d, s))
        val showSender = s.showSender && (hasValue(d.senderName) || hasValue(d.senderBank))
        val template = d.templateIndex.coerceIn(1, 5)

        when (template) {
            1 -> {
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.center("KODE REFERENSI")
                rb.center(dispRef, bold = true, editKey = "ref", editLabel = "REFERENSI")
                rb.sep('-')
                if (showSender) {
                    rb.center("DATA PENGIRIM", bold = true)
                    if (hasValue(d.senderName)) rb.lr("NAMA", d.senderName, editKey = "senderName", editLabel = "NAMA PENGIRIM")
                    if (hasValue(d.senderBank)) rb.lr("BANK", d.senderBank, editKey = "senderBank", editLabel = "BANK PENGIRIM")
                    if (hasValue(d.senderAccount)) rb.lr("NO REKENING", d.senderAccount, editKey = "senderAccount", editLabel = "REKENING PENGIRIM")
                    rb.sep('-')
                }
                rb.center("DATA PENERIMA", bold = true)
                rb.lr("BANK TUJUAN", d.recipientBank, editKey = "recipientBank", editLabel = "BANK TUJUAN")
                rb.lr("NO REKENING", d.recipientAccount, editKey = "recipientAccount", editLabel = "NO REKENING")
                rb.lr("PENERIMA", d.recipientName, editKey = "recipientName", editLabel = "NAMA PENERIMA")
                rb.sep('-')
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('=')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.sep('=')
            }
            2 -> {
                rb.feed(1)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.feed(1)
                if (showSender) {
                    rb.left("PENGIRIM:")
                    if (hasValue(d.senderName)) rb.left(d.senderName, bold = true, editKey = "senderName", editLabel = "NAMA PENGIRIM")
                    addPairLine(rb, d.senderBank, "senderBank", "BANK PENGIRIM", d.senderAccount, "senderAccount", "REKENING PENGIRIM")
                    rb.feed(1)
                }
                rb.left("PENERIMA:")
                rb.left(if (hasValue(d.recipientName)) d.recipientName else "-", bold = true, editKey = "recipientName", editLabel = "NAMA PENERIMA")
                addPairLine(rb, d.recipientBank, "recipientBank", "BANK", d.recipientAccount, "recipientAccount", "NO REKENING")
                rb.feed(1)
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('-')
                rb.lr("TOTAL", totalStr, bold = true)
            }
            3 -> {
                rb.feed(1)
                rb.sep('=')
                rb.center("BUKTI TRANSFER", bold = true)
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.lr("REF", dispRef, editKey = "ref", editLabel = "REF")
                rb.feed(1)
                if (showSender) {
                    rb.left("DARI:")
                    if (hasValue(d.senderName)) rb.lr("NAMA", d.senderName, bold = true, editKey = "senderName", editLabel = "NAMA PENGIRIM")
                    if (hasValue(d.senderBank)) rb.lr("BANK", d.senderBank, editKey = "senderBank", editLabel = "BANK PENGIRIM")
                    rb.sep('-')
                }
                rb.left("KEPADA:")
                rb.lr("PENERIMA", d.recipientName, editKey = "recipientName", editLabel = "NAMA PENERIMA")
                rb.lr("BANK", d.recipientBank, editKey = "recipientBank", editLabel = "BANK")
                rb.lr("NO REKENING", d.recipientAccount, editKey = "recipientAccount", editLabel = "NO REKENING")
                rb.feed(1)
                rb.center("TOTAL BAYAR", bold = true)
                rb.center(totalStr, bold = true, doubleSize = true)
            }
            4 -> {
                rb.feed(1)
                rb.center("BUKTI TRANSAKSI", bold = true)
                rb.left(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.kv("NO REF", dispRef, labelWidth = 12, editKey = "ref", editLabel = "NO REF")
                rb.feed(1)
                val transactionLabel = if (ReceiptEngine.cleanAscii(d.recipientBank) in EWALLET_NAMES) {
                    "TRANSFER E-WALLET"
                } else {
                    "TRANSFER BANK"
                }
                rb.kv("TRANSAKSI", transactionLabel, labelWidth = 12)
                rb.kv("BANK TUJUAN", d.recipientBank, labelWidth = 12, editKey = "recipientBank", editLabel = "BANK TUJUAN")
                rb.kv("NO REKENING", d.recipientAccount, labelWidth = 12, editKey = "recipientAccount", editLabel = "NO REKENING")
                rb.kv("PENERIMA", d.recipientName, labelWidth = 12, editKey = "recipientName", editLabel = "NAMA PENERIMA")
                if (showSender && hasValue(d.senderName)) {
                    rb.kv("PENGIRIM", d.senderName, labelWidth = 12, editKey = "senderName", editLabel = "NAMA PENGIRIM")
                }
                rb.kv("JUMLAH", ReceiptEngine.formatRupiah(d.amount), labelWidth = 12, editKey = "amount", editLabel = "JUMLAH", isNumeric = true)
                if (s.showAdminFee) {
                    rb.kv("BIAYA ADMIN", ReceiptEngine.formatRupiah(d.adminFee), labelWidth = 12, editKey = "adminFee", editLabel = "BIAYA ADMIN", isNumeric = true)
                }
                rb.kv("TOTAL", totalStr, labelWidth = 12, bold = true)
                rb.kv("STATUS", "SUKSES", labelWidth = 12)
                rb.feed(1)
                rb.center(footerText, bold = true, editKey = "footer", editLabel = "FOOTER")
            }
            else -> {
                rb.sep('-')
                rb.lr("TGL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                val bank = ReceiptEngine.cleanAscii(d.recipientBank)
                val num = ReceiptEngine.cleanAscii(d.recipientAccount)
                if (("TUJUAN  : $bank - $num").length <= rb.width) {
                    rb.pushLine(
                        listOf(
                            ReceiptSegment("TUJUAN  : "),
                            ReceiptSegment(bank.ifEmpty { "-" }, "recipientBank", "BANK"),
                            ReceiptSegment(" - "),
                            ReceiptSegment(num.ifEmpty { "-" }, "recipientAccount", "NO REKENING")
                        )
                    )
                } else {
                    rb.kv("TUJUAN", d.recipientBank, labelWidth = 8, editKey = "recipientBank", editLabel = "BANK")
                    rb.kv("NO REK", d.recipientAccount, labelWidth = 8, editKey = "recipientAccount", editLabel = "NO REKENING")
                }
                rb.kv("PENERIMA", d.recipientName, labelWidth = 8, editKey = "recipientName", editLabel = "NAMA PENERIMA")
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('-')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.prefixedValue("REF: ", dispRef, editKey = "ref", editLabel = "REF")
                rb.sep('-')
            }
        }

        if (template != 4) {
            if (template != 5) {
                rb.feed(1)
                rb.sep('-')
            }
            rb.footer(footerText)
        }
    }

    private fun addTokenBlock(rb: ReceiptBuilder, token: String, withLabel: Boolean) {
        if (withLabel) rb.center("STROOM / TOKEN", bold = true)
        rb.center(
            text = ReceiptEngine.formatToken(token),
            bold = true,
            doubleSize = true,
            editKey = "token",
            editLabel = "TOKEN"
        )
    }

    private fun buildPln(
        d: ReceiptRecord,
        s: AppSettings,
        rb: ReceiptBuilder,
        footerText: String
    ) {
        val (dateOnly, timeOnly) = splitDateTime(d.date)
        val dispRef = displayRef(d.ref, s)
        val totalStr = ReceiptEngine.formatRupiah(AdminFeeCalculator.calculateDisplayTotal(d, s))
        val template = d.templateIndex.coerceIn(1, 5)

        when (template) {
            1 -> {
                rb.sep('=')
                rb.center("STRUK PEMBELIAN TOKEN LISTRIK", bold = true)
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv("ID PEL", d.idPel, labelWidth = 11, editKey = "idPel", editLabel = "ID PEL")
                rb.kv("NO METER", d.meterNo, labelWidth = 11, editKey = "meterNo", editLabel = "NO METER")
                rb.kv("NAMA", d.customerName, labelWidth = 11, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("TARIF/DAYA", d.tarifDaya, labelWidth = 11, editKey = "tarifDaya", editLabel = "TARIF/DAYA")
                rb.kv("JML KWH", d.kwh, labelWidth = 11, editKey = "kwh", editLabel = "JML KWH")
                rb.sep('-')
                addTokenBlock(rb, d.token, withLabel = true)
                rb.sep('-')
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('=')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.sep('=')
                rb.kv("REF", dispRef, labelWidth = 11, editKey = "ref", editLabel = "REF")
            }
            2 -> {
                rb.feed(1)
                rb.center("PEMBELIAN TOKEN PLN", bold = true)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv("METER", d.meterNo, labelWidth = 6, editKey = "meterNo", editLabel = "NO METER")
                rb.kv("NAMA", d.customerName, labelWidth = 6, bold = true, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("TRF/DY", d.tarifDaya, labelWidth = 6, editKey = "tarifDaya", editLabel = "TARIF/DAYA")
                rb.kv("KWH", d.kwh, labelWidth = 6, editKey = "kwh", editLabel = "JML KWH")
                rb.sep('-')
                addTokenBlock(rb, d.token, withLabel = false)
                rb.sep('-')
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('-')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.prefixedValue("SN: ", dispRef, editKey = "ref", editLabel = "SN")
            }
            3 -> {
                rb.sep('=')
                rb.center("STRUK PEMBELIAN LISTRIK PRABAYAR", bold = true)
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv("NO METER", d.meterNo, labelWidth = 11, editKey = "meterNo", editLabel = "NO METER")
                rb.kv("IDPEL", d.idPel, labelWidth = 11, editKey = "idPel", editLabel = "IDPEL")
                rb.kv("NAMA", d.customerName, labelWidth = 11, bold = true, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("TARIF/DAYA", d.tarifDaya, labelWidth = 11, editKey = "tarifDaya", editLabel = "TARIF/DAYA")
                rb.kv("NO REF", dispRef, labelWidth = 11, editKey = "ref", editLabel = "NO REF")
                rb.sep('-')
                rb.left("RINCIAN PEMBELIAN", bold = true)
                rb.money("NOMINAL", d.amount, editKey = "amount", editLabel = "NOMINAL")
                d.materai?.let { rb.money("METERAI", it, editKey = "materai", editLabel = "METERAI") }
                d.ppn?.let { rb.money("PPN", it, editKey = "ppn", editLabel = "PPN") }
                d.ppj?.let { rb.money("PPJ", it, editKey = "ppj", editLabel = "PPJ") }
                d.angsuran?.let { rb.money("ANGSURAN", it, editKey = "angsuran", editLabel = "ANGSURAN") }
                d.rpStroom?.let { rb.money("RP STROOM/TOKEN", it, editKey = "rpStroom", editLabel = "RP STROOM/TOKEN") }
                rb.lr("JML KWH", d.kwh, editKey = "kwh", editLabel = "JML KWH")
                rb.sep('-')
                addTokenBlock(rb, d.token, withLabel = true)
                rb.sep('-')
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.sep('=')
                rb.lr("TOTAL BAYAR", totalStr, bold = true)
                rb.sep('=')
                if (hasValue(d.info)) rb.center(d.info, editKey = "info", editLabel = "INFO")
            }
            4 -> {
                rb.sep('-')
                rb.center("TOKEN LISTRIK PRABAYAR", bold = true)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.feed(1)
                addTokenBlock(rb, d.token, withLabel = false)
                rb.feed(1)
                rb.center("MASUKKAN 20 ANGKA DI METERAN")
                rb.sep('-')
                rb.kv("NO METER", d.meterNo, labelWidth = 9, editKey = "meterNo", editLabel = "NO METER")
                rb.kv("NAMA", d.customerName, labelWidth = 9, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("KWH", d.kwh, labelWidth = 9, editKey = "kwh", editLabel = "JML KWH")
                rb.sep('-')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.prefixedValue("REF: ", dispRef, editKey = "ref", editLabel = "REF")
            }
            else -> {
                rb.feed(1)
                rb.center("TOKEN PLN", bold = true)
                rb.center(d.customerName, bold = true, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.center(d.meterNo, editKey = "meterNo", editLabel = "NO METER")
                rb.feed(1)
                addTokenBlock(rb, d.token, withLabel = false)
                rb.feed(1)
                if (hasValue(d.kwh)) rb.center("${d.kwh} KWH", editKey = "kwh", editLabel = "JML KWH")
                rb.center(totalStr, bold = true)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.prefixedValue("REF ", dispRef, editKey = "ref", editLabel = "REF", centered = true)
            }
        }
        rb.footer(footerText)
    }

    private fun buildTagihan(
        d: ReceiptRecord,
        s: AppSettings,
        rb: ReceiptBuilder,
        footerText: String
    ) {
        val profile = BillProfiles.get(d.billCategory)
        val (dateOnly, timeOnly) = splitDateTime(d.date)
        val dispRef = displayRef(d.ref, s)
        val totalStr = ReceiptEngine.formatRupiah(AdminFeeCalculator.calculateDisplayTotal(d, s))
        val template = d.templateIndex.coerceIn(1, 5)
        val orderedDetails = BillProfiles.orderedDetails(d.billCategory, d.details)
        val isMobilePrepaid = BillProfiles.isMobilePrepaid(d.billCategory)
        val primaryPackageRow = orderedDetails.firstOrNull { it.label == "PAKET" || it.label == "PRODUK" }

        fun addCostLines(amountLabel: String) {
            rb.money(amountLabel, d.amount, editKey = "amount", editLabel = amountLabel)
            if (d.penalty > 0) rb.money("DENDA", d.penalty, editKey = "penalty", editLabel = "DENDA")
            if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
        }

        fun addDetailLines(labelWidth: Int, limit: Int? = null) {
            val rows = if (limit != null) orderedDetails.take(limit) else orderedDetails
            rows.forEach { row ->
                val origIndex = d.details.indexOf(row)
                val key = if (origIndex >= 0) "detail.$origIndex" else null
                rb.kv(row.label, row.value, labelWidth = labelWidth, editKey = key, editLabel = row.label)
            }
        }

        if (isMobilePrepaid) {
            when (template) {
                1 -> {
                    rb.sep('=')
                    rb.center(profile.title, bold = true)
                    rb.sep('=')
                    rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    rb.sep('-')
                    rb.kv("PROVIDER", d.serviceName, labelWidth = 11, editKey = "serviceName", editLabel = "PROVIDER")
                    rb.kv(profile.idLabel, d.customerNo, labelWidth = 11, editKey = "customerNo", editLabel = profile.idLabel)
                    if (hasValue(d.customerName)) rb.kv("NAMA", d.customerName, labelWidth = 11, editKey = "customerName", editLabel = "NAMA")
                    if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 11, editKey = "period", editLabel = profile.periodLabel)
                    addDetailLines(11)
                    rb.sep('-')
                    addCostLines(profile.amountLabel)
                    rb.sep('=')
                    rb.lr("TOTAL", totalStr, bold = true)
                    rb.sep('=')
                    rb.kv("REF", dispRef, labelWidth = 11, editKey = "ref", editLabel = "REF")
                }
                2 -> {
                    rb.feed(1)
                    rb.center("STRUK LUNAS", bold = true)
                    rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    rb.sep('-')
                    rb.kv("PROVIDER", d.serviceName, labelWidth = 11, bold = true, editKey = "serviceName", editLabel = "PROVIDER")
                    rb.kv(profile.idLabel, d.customerNo, labelWidth = 11, editKey = "customerNo", editLabel = profile.idLabel)
                    if (hasValue(d.customerName)) rb.kv("NAMA", d.customerName, labelWidth = 11, bold = true, editKey = "customerName", editLabel = "NAMA")
                    if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 11, editKey = "period", editLabel = profile.periodLabel)
                    addDetailLines(11)
                    rb.sep('-')
                    addCostLines(profile.amountLabel)
                    rb.sep('-')
                    rb.lr("TOTAL", totalStr, bold = true)
                    rb.prefixedValue("SN: ", dispRef, editKey = "ref", editLabel = "SN")
                }
                3 -> {
                    rb.sep('=')
                    rb.center(profile.title, bold = true)
                    rb.sep('=')
                    rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    rb.kv("NO REF", dispRef, labelWidth = 11, editKey = "ref", editLabel = "NO REF")
                    rb.sep('-')
                    rb.kv("PROVIDER", d.serviceName, labelWidth = 11, bold = true, editKey = "serviceName", editLabel = "PROVIDER")
                    rb.kv(profile.idLabel, d.customerNo, labelWidth = 11, editKey = "customerNo", editLabel = profile.idLabel)
                    if (hasValue(d.customerName)) rb.kv("NAMA", d.customerName, labelWidth = 11, bold = true, editKey = "customerName", editLabel = "NAMA")
                    if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 11, editKey = "period", editLabel = profile.periodLabel)
                    addDetailLines(11)
                    rb.sep('-')
                    rb.left("RINCIAN BIAYA", bold = true)
                    addCostLines(profile.amountLabel)
                    rb.sep('=')
                    rb.lr("TOTAL BAYAR", totalStr, bold = true)
                    rb.sep('=')
                    rb.feed(1)
                    rb.center("SIMPAN STRUK INI SEBAGAI BUKTI PEMBELIAN")
                }
                4 -> {
                    rb.sep('-')
                    rb.center(profile.shortName, bold = true)
                    rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    rb.sep('-')
                    rb.kv("PROVIDER", d.serviceName, labelWidth = 11, editKey = "serviceName", editLabel = "PROVIDER")
                    rb.kv(profile.idLabel, d.customerNo, labelWidth = 11, editKey = "customerNo", editLabel = profile.idLabel)
                    if (hasValue(d.customerName)) rb.kv("NAMA", d.customerName, labelWidth = 11, editKey = "customerName", editLabel = "NAMA")
                    if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 11, editKey = "period", editLabel = profile.periodLabel)
                    addDetailLines(11, limit = 4)
                    rb.sep('-')
                    addCostLines(profile.amountLabel)
                    rb.lr("TOTAL", totalStr, bold = true)
                    rb.prefixedValue("REF: ", dispRef, editKey = "ref", editLabel = "REF")
                }
                else -> {
                    rb.feed(1)
                    rb.center(profile.shortName, bold = true)
                    if (hasValue(d.serviceName) && ReceiptEngine.cleanAscii(d.serviceName) != ReceiptEngine.cleanAscii(profile.shortName)) {
                        rb.center(d.serviceName, editKey = "serviceName", editLabel = "PROVIDER")
                    }
                    rb.feed(1)
                    if (primaryPackageRow != null) {
                        val origIndex = d.details.indexOf(primaryPackageRow)
                        val key = if (origIndex >= 0) "detail.$origIndex" else null
                        rb.center(primaryPackageRow.value, bold = true, editKey = key, editLabel = primaryPackageRow.label)
                    }
                    if (hasValue(d.customerName)) rb.center(d.customerName, bold = true, editKey = "customerName", editLabel = "NAMA")
                    rb.center(d.customerNo, editKey = "customerNo", editLabel = profile.idLabel)
                    if (hasValue(d.period)) rb.center(d.period, editKey = "period", editLabel = profile.periodLabel)
                    rb.feed(1)
                    rb.center(totalStr, bold = true, doubleSize = true)
                    rb.feed(1)
                    rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                    rb.prefixedValue("REF ", dispRef, editKey = "ref", editLabel = "REF", centered = true)
                }
            }
            rb.footer(footerText)
            return
        }

        when (template) {
            1 -> {
                rb.sep('=')
                rb.center("STRUK PEMBAYARAN TAGIHAN", bold = true)
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv("JENIS LAYANAN", d.serviceName, labelWidth = 15, editKey = "serviceName", editLabel = "JENIS LAYANAN")
                rb.kv("NOMOR PELANGGAN", d.customerNo, labelWidth = 15, editKey = "customerNo", editLabel = "NOMOR PELANGGAN")
                rb.kv("NAMA PELANGGAN", d.customerName, labelWidth = 15, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("PERIODE", d.period, labelWidth = 15, editKey = "period", editLabel = "PERIODE")
                rb.sep('-')
                addCostLines("TAGIHAN")
                rb.sep('=')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.sep('=')
                rb.kv("REF", dispRef, labelWidth = 15, editKey = "ref", editLabel = "REF")
            }
            2 -> {
                rb.feed(1)
                rb.center("STRUK LUNAS", bold = true)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv("JENIS LAYANAN", d.serviceName, labelWidth = 15, bold = true, editKey = "serviceName", editLabel = "JENIS LAYANAN")
                rb.kv("NOMOR PELANGGAN", d.customerNo, labelWidth = 15, editKey = "customerNo", editLabel = "NOMOR PELANGGAN")
                rb.kv("NAMA PELANGGAN", d.customerName, labelWidth = 15, bold = true, editKey = "customerName", editLabel = "NAMA PELANGGAN")
                rb.kv("PERIODE", d.period, labelWidth = 15, editKey = "period", editLabel = "PERIODE")
                addDetailLines(15)
                rb.sep('-')
                addCostLines("TAGIHAN")
                rb.sep('-')
                rb.lr("TOTAL", totalStr, bold = true)
                rb.prefixedValue("SN: ", dispRef, editKey = "ref", editLabel = "SN")
            }
            3 -> {
                rb.sep('=')
                rb.center(profile.title, bold = true)
                rb.sep('=')
                rb.lr("TANGGAL", dateOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                if (timeOnly.isNotEmpty()) rb.lr("WAKTU", timeOnly, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.kv("NO REF", dispRef, labelWidth = 13, editKey = "ref", editLabel = "NO REF")
                rb.sep('-')
                rb.kv("LAYANAN", d.serviceName, labelWidth = 13, bold = true, editKey = "serviceName", editLabel = "LAYANAN")
                rb.kv(profile.idLabel, d.customerNo, labelWidth = 13, editKey = "customerNo", editLabel = profile.idLabel)
                rb.kv("NAMA", d.customerName, labelWidth = 13, bold = true, editKey = "customerName", editLabel = "NAMA")
                if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 13, editKey = "period", editLabel = profile.periodLabel)
                addDetailLines(13)
                rb.sep('-')
                rb.left("RINCIAN BIAYA", bold = true)
                addCostLines(profile.amountLabel)
                rb.sep('=')
                rb.lr("TOTAL BAYAR", totalStr, bold = true)
                rb.sep('=')
                rb.feed(1)
                rb.center("SIMPAN STRUK INI SEBAGAI BUKTI PEMBAYARAN")
            }
            4 -> {
                rb.sep('-')
                rb.center(profile.shortName, bold = true)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.sep('-')
                rb.kv(profile.idLabel, d.customerNo, labelWidth = 11, editKey = "customerNo", editLabel = profile.idLabel)
                rb.kv("NAMA", d.customerName, labelWidth = 11, editKey = "customerName", editLabel = "NAMA")
                if (hasValue(d.period)) rb.kv(profile.periodLabel, d.period, labelWidth = 11, editKey = "period", editLabel = profile.periodLabel)
                addDetailLines(11, limit = 4)
                rb.sep('-')
                if (s.showAdminFee) rb.money("ADMIN", d.adminFee, editKey = "adminFee", editLabel = "ADMIN")
                rb.lr("TOTAL", totalStr, bold = true)
                rb.prefixedValue("REF: ", dispRef, editKey = "ref", editLabel = "REF")
            }
            else -> {
                rb.feed(1)
                rb.center(profile.shortName, bold = true)
                if (hasValue(d.serviceName) && ReceiptEngine.cleanAscii(d.serviceName) != ReceiptEngine.cleanAscii(profile.shortName)) {
                    rb.center(d.serviceName, editKey = "serviceName", editLabel = "LAYANAN")
                }
                rb.feed(1)
                rb.center(d.customerName, bold = true, editKey = "customerName", editLabel = "NAMA")
                rb.center(d.customerNo, editKey = "customerNo", editLabel = profile.idLabel)
                if (hasValue(d.period)) rb.center(d.period, editKey = "period", editLabel = profile.periodLabel)
                rb.feed(1)
                rb.center(totalStr, bold = true, doubleSize = true)
                rb.feed(1)
                rb.center(d.date, editKey = "date", editLabel = "TANGGAL & WAKTU")
                rb.prefixedValue("REF ", dispRef, editKey = "ref", editLabel = "REF", centered = true)
            }
        }
        rb.footer(footerText)
    }
}
