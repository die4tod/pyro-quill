package com.pyroquill.app

import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.printer.ReceiptEngine
import com.pyroquill.app.printer.ReceiptTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptEngineTest {

    @Test
    fun cleanAscii_stripsAccentsAndControlChars() {
        assertEquals("CAFE CREME 123", ReceiptEngine.cleanAscii("Café\nCrème\t123 €"))
        assertEquals("Cafe Creme", ReceiptEngine.cleanAscii("Café\nCrème", keepCase = true))
    }

    @Test
    fun formatRupiah_and_formatToken_workCorrectly() {
        assertEquals("RP 150.000", ReceiptEngine.formatRupiah(150_000L))
        assertEquals("RP 0", ReceiptEngine.formatRupiah(0L))
        assertEquals("1234 5678 9012 3456 7890", ReceiptEngine.formatToken("1234-5678-9012-3456-7890"))
        assertEquals("-", ReceiptEngine.formatToken(""))
    }

    @Test
    fun wrapText_respectsWidthAndSplitsLongWords() {
        val wrapped = ReceiptEngine.wrapText("PEMBAYARAN TAGIHAN LISTRIK PASCABAYAR BULAN JANUARI", 32)
        assertTrue(wrapped.all { it.length <= 32 })

        val longWord = ReceiptEngine.wrapText("ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890", 16)
        assertEquals(listOf("ABCDEFGHIJKLMNOP", "QRSTUVWXYZ123456", "7890"), longWord)
    }

    @Test
    fun allTemplatesForAllTypesStayWithinWidthBudget() {
        val settings = AppSettings(
            storeName = "TOKO MAKMUR",
            storeAddress = "JL MERDEKA NO 12 BANDUNG",
            showAdminFee = true,
            showSender = true,
            cutRefLast8 = true
        )

        val trf = ReceiptRecord(
            type = ReceiptType.TRF,
            date = "16-12-2026 08:15:00",
            ref = "TXN9876543210",
            recipientBank = "BCA",
            recipientAccount = "1234567890",
            recipientName = "BUDI SANTOSO",
            senderName = "ANDI WIJAYA",
            senderBank = "BRI",
            senderAccount = "0011223344",
            amount = 250_000L,
            adminFee = 5_000L,
            note = "TRANSFER LUNAS"
        )

        val pln = ReceiptRecord(
            type = ReceiptType.PLN,
            date = "16-12-2026 08:20:00",
            ref = "PLNREF123456789",
            idPel = "512345678901",
            meterNo = "14123456789",
            customerName = "SITI AMINAH",
            tarifDaya = "R1M / 900VA",
            kwh = "68.9",
            token = "12345678901234567890",
            materai = 0L,
            ppn = 0L,
            ppj = 4000L,
            rpStroom = 96000L,
            amount = 100_000L,
            adminFee = 3_000L,
            info = "HUBUNGI 123"
        )

        val bill = ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            date = "16-12-2026 08:25:00",
            ref = "BILLREF999888777",
            serviceName = "PDAM TIRTA",
            billCategory = "PDAM",
            customerNo = "80012345",
            customerName = "RINA KUSUMA",
            period = "202612",
            amount = 85_000L,
            penalty = 5_000L,
            adminFee = 2_500L,
            details = listOf(
                BillDetailRow("STAND METER", "0120-0145"),
                BillDetailRow("PEMAKAIAN", "25 M3")
            )
        )

        for (record in listOf(trf, pln, bill)) {
            for (tmpl in 1..5) {
                val built = ReceiptTemplates.build(record.copy(templateIndex = tmpl), settings)
                assertTrue("Expected lines for ${record.type} template $tmpl", built.lines.isNotEmpty())
                for (line in built.lines.filterNot { it.isFeed }) {
                    val maxLen = if (line.doubleSize) 16 else 32
                    assertTrue(
                        "Line too long (${line.plainText().length} > $maxLen) in ${record.type} T$tmpl: '${line.plainText()}'",
                        line.plainText().length <= maxLen
                    )
                }
            }
        }
    }

    @Test
    fun receiptsOmitCatatanAndAsterisksInFooter() {
        val settings = AppSettings(storeName = "TOKO TAJUL")
        val records = listOf(
            ReceiptRecord(
                type = ReceiptType.TRF,
                date = "16-12-2026 04:47:00",
                ref = "2026121643501959844692116",
                recipientBank = "BANK JAGO",
                recipientAccount = "********6018",
                recipientName = "TAJUL ALAM ALAUDDIN",
                amount = 10_000L,
                adminFee = 3_000L,
                note = "BI-FAST"
            ),
            ReceiptRecord(
                type = ReceiptType.PLN,
                date = "16-12-2026 08:54:30",
                meterNo = "32020721620",
                customerName = "AGUN GUNAWAN",
                token = "31413293172465678581",
                amount = 100_000L,
                adminFee = 3_000L,
                note = "PEMBAYARAN VIA SHOPEEPAY BALANCE"
            ),
            ReceiptRecord(
                type = ReceiptType.TAGIHAN,
                date = "16-12-2026 09:00:00",
                serviceName = "PDAM",
                customerNo = "123456",
                customerName = "BUDI",
                amount = 50_000L,
                adminFee = 2_500L,
                note = "BI-FAST"
            )
        )

        for (record in records) {
            for (tmpl in 1..5) {
                val lines = ReceiptTemplates.build(record.copy(templateIndex = tmpl), settings)
                    .lines
                    .map { it.plainText() }
                assertFalse("Unexpected CATATAN in ${record.type} T$tmpl", lines.any { it.contains("CATATAN") })
                assertFalse("Unexpected note text in ${record.type} T$tmpl", lines.any { it.contains("BI-FAST") || it.contains("SHOPEEPAY") })
                assertFalse(
                    "Unexpected status asterisks in ${record.type} T$tmpl",
                    lines.any { it.contains('*') && !it.contains("6018") }
                )
                if (!(record.type == ReceiptType.TRF && tmpl == 4)) {
                    assertTrue(
                        "Expected TRANSAKSI BERHASIL in ${record.type} T$tmpl",
                        lines.any { it.trim() == "TRANSAKSI BERHASIL" }
                    )
                }
            }
        }
    }
}
