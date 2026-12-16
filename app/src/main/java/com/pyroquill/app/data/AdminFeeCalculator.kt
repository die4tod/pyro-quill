package com.pyroquill.app.data

object AdminFeeCalculator {

    fun calculate(amount: Long, settings: AppSettings): Long {
        if (settings.adminFeeType == AdminFeeType.TIERED) {
            var matchedFee = 0L
            for (rule in settings.tieredRules) {
                val maxOk = rule.max == null || amount <= rule.max
                if (amount >= rule.min && maxOk) {
                    matchedFee = rule.fee
                }
            }
            return matchedFee.coerceAtLeast(0L)
        }
        return settings.fixedAdminFee.coerceAtLeast(0L)
    }

    fun calculateDisplayTotal(record: ReceiptRecord, settings: AppSettings): Long {
        val base = when (record.type) {
            ReceiptType.TAGIHAN -> record.amount + record.penalty
            ReceiptType.TRF, ReceiptType.PLN -> record.amount
        }
        return if (settings.showAdminFee) base + record.adminFee else base
    }
}
