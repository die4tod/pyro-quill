package com.pyroquill.app

import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AdminFeeType
import com.pyroquill.app.data.AdminRule
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import org.junit.Assert.assertEquals
import org.junit.Test

class AdminFeeCalculatorTest {

    @Test
    fun fixedFeeCalculation() {
        val settings = AppSettings(
            adminFeeType = AdminFeeType.FIXED,
            fixedAdminFee = 5_000L
        )
        assertEquals(5_000L, AdminFeeCalculator.calculate(100_000L, settings))
    }

    @Test
    fun tieredFeeCalculationMatchesRangesAndOpenMax() {
        val settings = AppSettings(
            adminFeeType = AdminFeeType.TIERED,
            tieredRules = listOf(
                AdminRule(min = 1L, max = 500_000L, fee = 3_000L),
                AdminRule(min = 500_001L, max = 1_000_000L, fee = 5_000L),
                AdminRule(min = 1_000_001L, max = null, fee = 10_000L)
            )
        )
        assertEquals(0L, AdminFeeCalculator.calculate(0L, settings))
        assertEquals(3_000L, AdminFeeCalculator.calculate(250_000L, settings))
        assertEquals(5_000L, AdminFeeCalculator.calculate(750_000L, settings))
        assertEquals(10_000L, AdminFeeCalculator.calculate(5_000_000L, settings))
    }

    @Test
    fun displayTotalRespectsShowAdminAndPenalty() {
        val shown = AppSettings(showAdminFee = true)
        val hidden = AppSettings(showAdminFee = false)
        val bill = ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            amount = 100_000L,
            penalty = 5_000L,
            adminFee = 2_500L
        )
        assertEquals(107_500L, AdminFeeCalculator.calculateDisplayTotal(bill, shown))
        assertEquals(105_000L, AdminFeeCalculator.calculateDisplayTotal(bill, hidden))
    }
}
