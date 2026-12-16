package com.pyroquill.app.ui.components

import com.pyroquill.app.data.ReceiptType
import kotlin.math.abs

fun formatRupiahUi(amount: Long): String {
    val sign = if (amount < 0) "-" else ""
    val digits = abs(amount).toString()
    val grouped = buildString {
        for (i in digits.indices) {
            if (i > 0 && (digits.length - i) % 3 == 0) append('.')
            append(digits[i])
        }
    }
    return "${sign}Rp $grouped"
}

fun formatNumberInputUi(value: Long): String {
    if (value == 0L) return ""
    val digits = abs(value).toString()
    return buildString {
        for (i in digits.indices) {
            if (i > 0 && (digits.length - i) % 3 == 0) append('.')
            append(digits[i])
        }
    }
}

fun parseDigitsLong(text: String): Long {
    val digits = text.filter { it.isDigit() }
    return digits.toLongOrNull() ?: 0L
}

fun receiptTypeLabel(type: ReceiptType): String = when (type) {
    ReceiptType.TRF -> "Bukti Transfer"
    ReceiptType.PLN -> "Token Listrik"
    ReceiptType.TAGIHAN -> "Tagihan & PPOB"
}

fun receiptTypeDesc(type: ReceiptType): String = when (type) {
    ReceiptType.TRF -> "Transfer antar bank atau e-wallet"
    ReceiptType.PLN -> "Pembelian token PLN prabayar"
    ReceiptType.TAGIHAN -> "PDAM, BPJS, PLN pascabayar, cicilan, pulsa, dll"
}
