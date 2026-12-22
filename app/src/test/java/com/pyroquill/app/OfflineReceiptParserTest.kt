package com.pyroquill.app

import com.pyroquill.app.data.AdminFeeType
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.ocr.OfflineReceiptParser
import com.pyroquill.app.ocr.ScanMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineReceiptParserTest {

    private val parser = OfflineReceiptParser()
    private val defaultSettings = AppSettings(
        storeName = "TOKO TEST",
        showAdminFee = true,
        adminFeeType = AdminFeeType.FIXED,
        fixedAdminFee = 2500L
    )

    @Test
    fun parseDanaTransfer_autoDetectsAndExtractsFields() {
        val ocr = """
            Kirim Uang Berhasil
            22 Des 2026 • 14:35
            ID DANA 202612221435001234
            Kirim ke
            BUDI SANTOSO
            BCA •••• 1234
            Nominal
            Rp150.000
            Biaya Admin
            Rp0
            Total Bayar
            Rp150.000
            Sumber Dana
            Saldo DANA
            Catatan: Bayar belanja
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertTrue(result.confident)
        assertEquals("22-12-2026 14:35:00", result.record.date)
        assertEquals("202612221435001234", result.record.ref)
        assertEquals("BUDI SANTOSO", result.record.recipientName)
        assertEquals("BCA", result.record.recipientBank)
        assertEquals("****1234", result.record.recipientAccount)
        assertEquals(150_000L, result.record.amount)
        assertEquals(2_500L, result.record.adminFee)
        assertEquals(152_500L, result.record.total)
        assertEquals("DANA", result.record.senderBank)
        assertEquals("Bayar belanja", result.record.note)
    }

    @Test
    fun parseBrimoTransfer_doesNotConfuseAdminFeeWithAmount() {
        val ocr = """
            Transfer Berhasil
            18/12/2026 09:12:44 WIB
            No. Referensi: 998877665544
            Bank Tujuan: MANDIRI
            No. Rekening: 1370009988776
            Nama Penerima: SITI AMINAH
            Biaya Admin: Rp2.500,00
            Nominal: Rp500.000,00
            Total: Rp502.500,00
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertTrue(result.confident)
        assertEquals("18-12-2026 09:12:44", result.record.date)
        assertEquals("998877665544", result.record.ref)
        assertEquals("MANDIRI", result.record.recipientBank)
        assertEquals("1370009988776", result.record.recipientAccount)
        assertEquals("SITI AMINAH", result.record.recipientName)
        assertEquals(500_000L, result.record.amount)
    }

    @Test
    fun parsePlnToken_extractsToken20AndKwh() {
        val ocr = """
            STRUK PEMBELIAN LISTRIK PRABAYAR
            20-12-2026 19:05:10
            No. Ref: PLN202612201905
            No. Meter: 14235678901
            IDPEL: 531234567890
            Nama: AHMAD FAUZI
            Tarif/Daya: R1M / 900VA
            Nominal: Rp100.000
            RP Stroom/Token: Rp95.238
            PPJ: Rp4.762
            Jml kWh: 68,9 kWh
            STROOM/TOKEN: 1234 5678 9012 3456 7890
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.PLN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("12345678901234567890", result.record.token)
        assertEquals("14235678901", result.record.meterNo)
        assertEquals("531234567890", result.record.idPel)
        assertEquals("AHMAD FAUZI", result.record.customerName)
        assertEquals("R1M / 900VA", result.record.tarifDaya)
        assertEquals("68.9", result.record.kwh)
        assertEquals(100_000L, result.record.amount)
        assertEquals(95_238L, result.record.rpStroom)
        assertEquals(4_762L, result.record.ppj)
    }

    @Test
    fun parsePdamBill_extractsCategoryAndDetails() {
        val ocr = """
            Pembayaran PDAM TIRTA
            15-12-2026 08:20:00
            No. Transaksi: TRXPDAM8811
            No. Pel: 0800123456
            Nama: RINA WATI
            Periode: DES 2026
            Stand Meter: 00120 - 00145
            Pemakaian: 25 M3
            Denda: Rp5.000
            Tagihan: Rp75.000
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("PDAM", result.record.billCategory)
        assertTrue(result.record.serviceName.contains("PDAM"))
        assertEquals("0800123456", result.record.customerNo)
        assertEquals("RINA WATI", result.record.customerName)
        assertEquals("DES 2026", result.record.period)
        assertEquals(5_000L, result.record.penalty)
        assertEquals(75_000L, result.record.amount)
        assertEquals(82_500L, result.record.total)
        assertTrue(result.record.details.any { it.label == "STAND METER" && it.value == "00120 - 00145" })
    }

    @Test
    fun parseDanaEnglishSendMoney_extractsNameAccountBankAndWrappedRef() {
        val ocr = """
            DANA
            21 Dec 2026 · 19:17
            DANA ID 0857••••7870
            Transaction success!
            Send Money Rp100.000 to Rahmat -
            0895405596275
            Total Payment Rp100.000
            Payment Method DANA Balance
            (SmartPay)
            Receiver Detail
            Name Rahmat
            DANA Account 0895405596275
            Transaction Detail
            Transaction ID 202612211012142001010
            0166483636482369
            Merchant Order ID f749445a-f7dd-406d-b6
            0f-926b90cd67eb
            Secured by DANA PROTECTION
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertTrue(result.confident)
        assertEquals("21-12-2026 19:17:00", result.record.date)
        assertEquals("2026122110121420010100166483636482369", result.record.ref)
        assertEquals("Rahmat", result.record.recipientName)
        assertEquals("DANA", result.record.recipientBank)
        assertEquals("0895405596275", result.record.recipientAccount)
        assertEquals(100_000L, result.record.amount)
        assertEquals("DANA", result.record.senderBank)
    }

    @Test
    fun parseSeaBankToBankJago_extractsToRecipientAccountAndRef() {
        val ocr = """
            SeaBank
            Transaction Receipt
            Rp 10.000
            Transaction Completed
            From Tajul Alam Alauddin
            SeaBank: ********8733
            To Tajul Alam Alauddin
            BANK JAGO: ********6018
            Transfer Amount Rp 10.000
            Transaction No. 2026121643501959844692116
            Transfer Method BI-FAST
            Transaction Time 16 Dec 2026, 04:47
            Need Help?
            This receipt is legitimate proof of transaction.
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertTrue(result.confident)
        assertEquals("16-12-2026 04:47:00", result.record.date)
        assertEquals("2026121643501959844692116", result.record.ref)
        assertEquals("Tajul Alam Alauddin", result.record.recipientName)
        assertEquals("BANK JAGO", result.record.recipientBank)
        assertEquals("********6018", result.record.recipientAccount)
        assertEquals("SEABANK", result.record.senderBank)
        assertEquals("********8733", result.record.senderAccount)
        assertEquals(10_000L, result.record.amount)
    }

    @Test
    fun parseSeaBankNoisyMaskedAccount_doesNotPickTransactionNo() {
        val ocr = """
            SeaBank
            Transaction Receipt
            Rp 10.000
            Transaction Completed
            From Tajul Alam Alauddin
            SeaBank: ****K***8733
            To Tajul Alam Alauddin
            BANK JAGO: ****K***6018
            Transfer Amount Rp 10.000
            Transaction No. 2026121643501959844692116
            Transfer Method BI-FAST
            Transaction Time 16 Dec 2026, 04:47
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertEquals("2026121643501959844692116", result.record.ref)
        assertEquals("Tajul Alam Alauddin", result.record.recipientName)
        assertEquals("BANK JAGO", result.record.recipientBank)
        assertEquals("*******6018", result.record.recipientAccount)
        assertEquals("SEABANK", result.record.senderBank)
        assertEquals("*******8733", result.record.senderAccount)
    }

    @Test
    fun parseShopeeEnglishPlnPasca_autoDetectsTagihanPlnPasca() {
        val ocr = """
            Order Details
            Customer Number 534442542251
            Customer Name W A N D I
            Total Bill Statement 1
            Bill Period DEC26
            Unpaid Electricity Bills Rp389.131
            Total Bill Amount Rp390.131
            Bill Details (1 Month)
            Bill Amount: Rp389.131
            Admin Fee: Rp1.000
            Period: DEC26
            Payment Info
            Payment Method SeaBank Bayar Instan - *8733
            Subtotal Rp389.131
            Admin Fee Rp1.000
            Total Payment Rp390.131
            Order Received
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "23-12-2026 02:22:25").getOrThrow()

        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("PLN_PASCA", result.record.billCategory)
        assertEquals("PLN PASCABAYAR", result.record.serviceName)
        assertEquals("534442542251", result.record.customerNo)
        assertEquals("W A N D I", result.record.customerName)
        assertEquals("DEC26", result.record.period)
        assertEquals(389_131L, result.record.amount)
        assertTrue(result.record.details.any { it.label == "LEMBAR" && it.value == "1" })
    }

    @Test
    fun parseShopeeEnglishPlnToken_extractsIdPelMeterNameTariffAndToken() {
        val ocr = """
            Order Details
            Token Number
            Ensure your KRN Prepaid kWh Electricity has been updated.
            4728 3538 0992 9195 3942
            COPY
            Customer Number 534444028299
            Meter Number 50007051563
            Customer Name ARDHYA SETIAWAN
            Power Tariff B1 / 1300 VA
            Nominal Amount Token PLN 100.000
            Payment Info
            Payment Method ShopeePay Balance
            Subtotal Rp100.000
            Admin Fee Rp1.000
            ShopeePay Subsidy - Rp200
            Total Payment Rp100.800
            Order ID 2797778820436831802
            Order Received
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "23-12-2026 02:34:29").getOrThrow()

        assertEquals(ReceiptType.PLN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("47283538099291953942", result.record.token)
        assertEquals("534444028299", result.record.idPel)
        assertEquals("50007051563", result.record.meterNo)
        assertEquals("ARDHYA SETIAWAN", result.record.customerName)
        assertEquals("B1 / 1300 VA", result.record.tarifDaya)
        assertEquals(100_000L, result.record.amount)
        assertEquals("2797778820436831802", result.record.ref)
    }

    @Test
    fun parseUnformattedAndFormattedRupiahAmounts_areNotTruncated() {
        val cases = listOf(
            "Nominal: Rp150000" to 150_000L,
            "Nominal: Rp 1500000" to 1_500_000L,
            "Nominal: Rp150000,00" to 150_000L,
            "Nominal: Rp 1.500.000" to 1_500_000L
        )
        for ((amountLine, expected) in cases) {
            val ocr = """
                Transfer Berhasil
                Bank Tujuan: BCA
                $amountLine
            """.trimIndent()
            val result = parser.parseOcrText(ocr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
            assertEquals("Failed for '$amountLine'", expected, result.record.amount)
        }
    }

    @Test
    fun parseAmbiguousText_returnsNotConfidentAndSupportsForcedMode() {
        val ocr = """
            Pembayaran Sukses
            Rp50.000
            Terima kasih
        """.trimIndent()

        val autoResult = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertFalse(autoResult.confident)

        val forcedBill = parser.parseOcrText(ocr, ScanMode.TAGIHAN, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, forcedBill.detectedType)
        assertTrue(forcedBill.confident)
        assertEquals(50_000L, forcedBill.record.amount)
    }
}
