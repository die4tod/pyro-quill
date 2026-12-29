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

    @Test
    fun centeredFlagMatchesCenteredAndNonCenteredLines() {
        val settings = AppSettings(
            storeName = "TOKO TAJUL",
            storeAddress = "JL. KOLONEL RAHMAT. DS.",
            storeFooter = "TERIMA KASIH",
            storeFontLarge = true,
            showAdminFee = true
        )
        val trf = ReceiptRecord(
            type = ReceiptType.TRF,
            storeName = "TOKO TAJUL",
            date = "16-12-2026 08:15:00",
            ref = "2026121643501959844692116",
            recipientBank = "DANA",
            recipientAccount = "081234567890",
            recipientName = "BUDI SANTOSO",
            amount = 160_000L,
            adminFee = 2_000L
        )

        val t3Lines = ReceiptTemplates.build(trf.copy(templateIndex = 3), settings).lines
            .filterNot { it.isFeed }
        assertTrue(t3Lines.first { it.plainText().trim() == "TOKO TAJUL" }.centered)
        assertTrue(t3Lines.first { it.plainText().trim() == "JL. KOLONEL RAHMAT. DS." }.centered)
        assertTrue(t3Lines.first { it.plainText().trim() == "TOTAL BAYAR" }.centered)
        assertTrue(t3Lines.first { it.plainText().trim() == "RP 162.000" }.centered)
        assertTrue(t3Lines.first { it.plainText().trim() == "TRANSAKSI BERHASIL" }.centered)
        assertTrue(t3Lines.first { it.plainText().trim() == "TERIMA KASIH" }.centered)
        assertFalse(t3Lines.first { it.plainText().startsWith("===") }.centered)
        assertFalse(t3Lines.first { it.plainText().startsWith("TANGGAL") }.centered)
        assertFalse(t3Lines.first { it.plainText() == "KEPADA:" }.centered)

        val t4Lines = ReceiptTemplates.build(trf.copy(templateIndex = 4), settings).lines
            .filterNot { it.isFeed }
        assertTrue(t4Lines.first { it.plainText().trim() == "TOKO TAJUL" }.centered)
        assertTrue(t4Lines.first { it.plainText().trim() == "BUKTI TRANSAKSI" }.centered)
        assertTrue(t4Lines.first { it.plainText().trim() == "TERIMA KASIH" }.centered)
        assertFalse(t4Lines.first { it.plainText().startsWith("TRANSAKSI") }.centered)
    }

    @Test
    fun prefixedRefAndSnStyleOnlyValueSegment() {
        val settings = AppSettings(storeName = "TOKO TAJUL", cutRefLast8 = true)
        val trf = ReceiptRecord(
            type = ReceiptType.TRF,
            templateIndex = 5,
            date = "16-12-2026 08:15:00",
            ref = "TXN9876543210",
            recipientBank = "BCA",
            recipientAccount = "1234567890",
            recipientName = "BUDI",
            amount = 50_000L,
            adminFee = 2_000L
        )
        val pln = ReceiptRecord(
            type = ReceiptType.PLN,
            date = "16-12-2026 08:20:00",
            ref = "PLNREF123456789",
            meterNo = "14123456789",
            customerName = "SITI AMINAH",
            token = "12345678901234567890",
            amount = 100_000L,
            adminFee = 3_000L
        )
        val bill = ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            date = "16-12-2026 08:25:00",
            ref = "BILLREF999888777",
            serviceName = "PDAM TIRTA",
            billCategory = "PDAM",
            customerNo = "80012345",
            customerName = "RINA KUSUMA",
            amount = 85_000L,
            adminFee = 2_500L
        )

        fun assertSplit(
            record: ReceiptRecord,
            tmpl: Int,
            expectedPrefix: String,
            expectedValue: String,
            expectedCentered: Boolean
        ) {
            val line = ReceiptTemplates.build(record.copy(templateIndex = tmpl), settings).lines
                .first { it.plainText().trim().startsWith(expectedPrefix.trim()) && it.segments.any { s -> s.editKey == "ref" } }
            assertEquals("Centered mismatch for ${record.type} T$tmpl", expectedCentered, line.centered)
            assertEquals("Plain text mismatch for ${record.type} T$tmpl", "$expectedPrefix$expectedValue", line.plainText().trimStart())
            val labelSeg = line.segments.first { it.text == expectedPrefix }
            val valueSeg = line.segments.first { it.editKey == "ref" }
            assertEquals(null, labelSeg.editKey)
            assertEquals(expectedValue, valueSeg.text)
            assertEquals("ref", valueSeg.editKey)
        }

        assertSplit(trf, 5, "REF: ", "76543210", expectedCentered = false)
        assertSplit(pln, 2, "SN: ", "23456789", expectedCentered = false)
        assertSplit(pln, 4, "REF: ", "23456789", expectedCentered = false)
        assertSplit(pln, 5, "REF ", "23456789", expectedCentered = true)
        assertSplit(bill, 2, "SN: ", "99888777", expectedCentered = false)
        assertSplit(bill, 4, "REF: ", "99888777", expectedCentered = false)
        assertSplit(bill, 5, "REF ", "99888777", expectedCentered = true)
    }

    @Test
    fun trfTemplate4DistinguishesEwalletAndBank() {
        val settings = AppSettings(storeName = "TOKO TAJUL")
        val base = ReceiptRecord(
            type = ReceiptType.TRF,
            templateIndex = 4,
            date = "16-12-2026 08:15:00",
            ref = "1234567890",
            recipientAccount = "081234567890",
            recipientName = "BUDI SANTOSO",
            amount = 160_000L,
            adminFee = 2_000L
        )

        for (wallet in listOf("DANA", "dana", "OVO", "GOPAY", "SHOPEEPAY", "LINKAJA")) {
            val lines = ReceiptTemplates.build(base.copy(recipientBank = wallet), settings).lines
                .map { it.plainText() }
            assertTrue(
                "Expected TRANSFER E-WALLET for $wallet",
                lines.any { it == "TRANSAKSI   : TRANSFER E-WALLET" }
            )
        }

        val bankLines = ReceiptTemplates.build(base.copy(recipientBank = "BCA"), settings).lines
            .map { it.plainText() }
        assertTrue(
            "Expected TRANSFER BANK for BCA",
            bankLines.any { it == "TRANSAKSI   : TRANSFER BANK" }
        )
    }

    @Test
    fun widthBudgetPassesForLong37CharRefWithAndWithoutCutRefLast8() {
        val longRef = "2026121643501959844692116000012345678"
        assertEquals(37, longRef.length)

        val trf = ReceiptRecord(
            type = ReceiptType.TRF,
            date = "16-12-2026 08:15:00",
            ref = longRef,
            recipientBank = "DANA",
            recipientAccount = "081234567890",
            recipientName = "BUDI SANTOSO",
            amount = 160_000L,
            adminFee = 2_000L
        )
        val pln = ReceiptRecord(
            type = ReceiptType.PLN,
            date = "16-12-2026 08:20:00",
            ref = longRef,
            meterNo = "14123456789",
            customerName = "SITI AMINAH",
            token = "12345678901234567890",
            amount = 100_000L,
            adminFee = 3_000L
        )
        val bill = ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            date = "16-12-2026 08:25:00",
            ref = longRef,
            serviceName = "PDAM TIRTA",
            billCategory = "PDAM",
            customerNo = "80012345",
            customerName = "RINA KUSUMA",
            amount = 85_000L,
            adminFee = 2_500L
        )

        for (cutRef in listOf(true, false)) {
            val settings = AppSettings(storeName = "TOKO TAJUL", cutRefLast8 = cutRef)
            for (record in listOf(trf, pln, bill)) {
                for (tmpl in 1..5) {
                    val built = ReceiptTemplates.build(record.copy(templateIndex = tmpl), settings)
                    for (line in built.lines.filterNot { it.isFeed }) {
                        val maxLen = if (line.doubleSize) 16 else 32
                        assertTrue(
                            "Line too long (${line.plainText().length} > $maxLen) in ${record.type} T$tmpl (cutRef=$cutRef): '${line.plainText()}'",
                            line.plainText().length <= maxLen
                        )
                    }
                    if (!cutRef) {
                        val refLines = built.lines.filter { l -> l.segments.any { it.editKey == "ref" } }
                        if (!(record.type == ReceiptType.TRF && tmpl == 2)) {
                            assertTrue("Expected ref lines for ${record.type} T$tmpl", refLines.isNotEmpty())
                        }
                        assertFalse(
                            "Prefix label should not be styled as ref in ${record.type} T$tmpl",
                            refLines.any { l ->
                                l.segments.any { s ->
                                    s.editKey == "ref" && (s.text.startsWith("REF") || s.text.startsWith("SN"))
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    @Test
    fun paketDataTemplatesRenderProviderPackageAndStayWithinWidthBudget() {
        val settings = AppSettings(
            storeName = "TOKO TAJUL",
            showAdminFee = true,
            cutRefLast8 = true
        )
        val record = ReceiptRecord(
            type = ReceiptType.TAGIHAN,
            date = "27-12-2026 22:00:00",
            ref = "20261227111212800100166487458390000",
            serviceName = "INDOSAT",
            billCategory = "PAKET_DATA",
            customerNo = "08572110",
            customerName = "",
            period = "",
            amount = 27_900L,
            adminFee = 2_000L,
            details = listOf(
                BillDetailRow("PAKET", "FREEDOM INTERNET 13GB / 7 HARI")
            )
        )

        for (tmpl in 1..5) {
            val built = ReceiptTemplates.build(record.copy(templateIndex = tmpl), settings)
            val nonFeed = built.lines.filterNot { it.isFeed }
            val plain = nonFeed.map { it.plainText() }
            val joined = plain.joinToString(" ")

            for (line in nonFeed) {
                val maxLen = if (line.doubleSize) 16 else 32
                assertTrue(
                    "Line too long (${line.plainText().length} > $maxLen) in PAKET_DATA T$tmpl: '${line.plainText()}'",
                    line.plainText().length <= maxLen
                )
            }
            assertTrue("Expected INDOSAT in T$tmpl", joined.contains("INDOSAT"))
            assertTrue("Expected FREEDOM INTERNET in T$tmpl", joined.contains("FREEDOM INTERNET"))
            assertTrue("Expected 13GB / 7 HARI in T$tmpl", joined.contains("13GB / 7 HARI"))
            assertTrue("Expected 08572110 in T$tmpl", joined.contains("08572110"))
            assertTrue("Expected RP 29.900 in T$tmpl", joined.contains("RP 29.900"))
            assertFalse("Unexpected NAMA PELANGGAN in T$tmpl", joined.contains("NAMA PELANGGAN"))
            assertFalse("Unexpected empty PERIODE in T$tmpl", plain.any { it.startsWith("PERIODE") })
            assertTrue(
                "Expected editable package segment in T$tmpl",
                nonFeed.any { line -> line.segments.any { it.editKey == "detail.0" } }
            )
        }
    }
}
