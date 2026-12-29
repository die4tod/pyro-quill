package com.pyroquill.app.data

import kotlinx.serialization.Serializable

@Serializable
enum class ReceiptType {
    TRF,
    PLN,
    TAGIHAN
}

@Serializable
enum class AdminFeeType {
    FIXED,
    TIERED
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class ParseMode {
    HYBRID,
    OFFLINE,
    AI_ONLY
}

@Serializable
data class AdminRule(
    val min: Long = 0L,
    val max: Long? = null,
    val fee: Long = 0L
)

@Serializable
data class SenderProfile(
    val name: String = "",
    val bank: String = "",
    val accountNumber: String = ""
)

@Serializable
data class BillDetailRow(
    val label: String = "",
    val value: String = ""
)

@Serializable
data class ReceiptRecord(
    val id: String = System.currentTimeMillis().toString(),
    val type: ReceiptType = ReceiptType.TRF,
    val date: String = "",
    val ref: String = "",
    val storeName: String = "PYRO QUILL CELL",
    val storeAddress: String = "",
    val footer: String = "TERIMA KASIH",
    val amount: Long = 0L,
    val adminFee: Long = 0L,
    val total: Long = 0L,
    val note: String = "",
    val templateIndex: Int = 1,
    val createdAtMillis: Long = System.currentTimeMillis(),
    // Transfer fields
    val recipientBank: String = "",
    val recipientAccount: String = "",
    val recipientName: String = "",
    val senderName: String = "",
    val senderBank: String = "",
    val senderAccount: String = "",
    // PLN prepaid fields
    val idPel: String = "",
    val meterNo: String = "",
    val customerName: String = "",
    val tarifDaya: String = "",
    val kwh: String = "",
    val token: String = "",
    val materai: Long? = null,
    val ppn: Long? = null,
    val ppj: Long? = null,
    val angsuran: Long? = null,
    val rpStroom: Long? = null,
    val info: String = "",
    // PPOB / Bill fields
    val serviceName: String = "",
    val billCategory: String = "LAINNYA",
    val customerNo: String = "",
    val period: String = "",
    val penalty: Long = 0L,
    val details: List<BillDetailRow> = emptyList()
) {
    fun primaryTitle(): String = when (type) {
        ReceiptType.TRF -> recipientName.ifBlank { recipientBank.ifBlank { "Transfer Bank" } }
        ReceiptType.PLN -> customerName.ifBlank { meterNo.ifBlank { "Token PLN" } }
        ReceiptType.TAGIHAN -> if (BillProfiles.isMobilePrepaid(billCategory)) {
            val pkg = details.firstOrNull { it.label.equals("PAKET", true) || it.label.equals("PRODUK", true) }?.value.orEmpty()
            pkg.ifBlank { serviceName.ifBlank { "Pulsa / Paket Data" } }
        } else {
            customerName.ifBlank { serviceName.ifBlank { "Tagihan PPOB" } }
        }
    }

    fun primarySubtitle(): String = when (type) {
        ReceiptType.TRF -> listOf(recipientBank, recipientAccount).filter { it.isNotBlank() }.joinToString(" - ")
        ReceiptType.PLN -> listOf("Meter $meterNo".takeIf { meterNo.isNotBlank() }, kwh.takeIf { it.isNotBlank() }?.let { "$it kWh" })
            .filterNotNull()
            .joinToString(" • ")
        ReceiptType.TAGIHAN -> listOf(serviceName.takeIf { it.isNotBlank() }, customerNo.takeIf { it.isNotBlank() })
            .filterNotNull()
            .joinToString(" • ")
    }

    fun withRecalculatedTotal(): ReceiptRecord {
        val calcTotal = when (type) {
            ReceiptType.TAGIHAN -> amount + penalty + adminFee
            ReceiptType.TRF, ReceiptType.PLN -> amount + adminFee
        }
        return copy(total = calcTotal)
    }
}

@Serializable
data class AppSettings(
    val apiKey: String = "",
    val apiBaseUrl: String = "https://api.deepseek.com",
    val apiModel: String = "deepseek-chat",
    val parseMode: ParseMode = ParseMode.HYBRID,
    val storeName: String = "PYRO QUILL CELL",
    val storeAddress: String = "",
    val storeFooter: String = "TERIMA KASIH",
    val storeFontLarge: Boolean = false,
    val logoBase64: String? = null,
    val logoWidthPercent: Int = 80,
    val showAdminFee: Boolean = true,
    val adminFeeType: AdminFeeType = AdminFeeType.FIXED,
    val fixedAdminFee: Long = 0L,
    val tieredRules: List<AdminRule> = emptyList(),
    val showSender: Boolean = true,
    val savedSenders: List<SenderProfile> = emptyList(),
    val defaultSenderIndex: Int = -1,
    val cutRefLast8: Boolean = false,
    val printerMac: String = "",
    val printerName: String = "",
    val lastTemplateTrf: Int = 1,
    val lastTemplatePln: Int = 1,
    val lastTemplateBill: Int = 1,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
) {
    fun templateFor(type: ReceiptType): Int = when (type) {
        ReceiptType.TRF -> lastTemplateTrf.coerceIn(1, 5)
        ReceiptType.PLN -> lastTemplatePln.coerceIn(1, 5)
        ReceiptType.TAGIHAN -> lastTemplateBill.coerceIn(1, 5)
    }

    fun withTemplate(type: ReceiptType, index: Int): AppSettings {
        val clamped = index.coerceIn(1, 5)
        return when (type) {
            ReceiptType.TRF -> copy(lastTemplateTrf = clamped)
            ReceiptType.PLN -> copy(lastTemplatePln = clamped)
            ReceiptType.TAGIHAN -> copy(lastTemplateBill = clamped)
        }
    }
}
