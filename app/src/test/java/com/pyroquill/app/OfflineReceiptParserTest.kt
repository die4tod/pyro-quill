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

    @Test
    fun parseDanaRidwan160k_extractsNominalRefRecipientAndTotals() {
        val danaSettings = AppSettings(
            storeName = "TOKO TAJUL",
            showAdminFee = true,
            adminFeeType = AdminFeeType.FIXED,
            fixedAdminFee = 2_000L
        )
        val ocr = """
            DANA
            27 Dec 2026 · 10:12
            Transaction success!
            Send Money Rp160.000 to Ridwan - 083848646429
            Total Payment Rp160.000
            Payment Method DANA Balance
            Receiver Detail
            Name Ridwan
            DANA Account 083848646429
            Transaction Detail
            Transaction ID 2026122710121420010100166483639772299
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, danaSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TRF, result.detectedType)
        assertTrue(result.confident)
        assertEquals("2026122710121420010100166483639772299", result.record.ref)
        assertEquals("Ridwan", result.record.recipientName)
        assertEquals("DANA", result.record.recipientBank)
        assertEquals("083848646429", result.record.recipientAccount)
        assertEquals(160_000L, result.record.amount)
        assertEquals(2_000L, result.record.adminFee)
        assertEquals(162_000L, result.record.total)
    }

    @Test
    fun parseDanaRidwan160k_normalizesOcrConfusablesAfterRp() {
        val danaSettings = AppSettings(
            storeName = "TOKO TAJUL",
            showAdminFee = true,
            adminFeeType = AdminFeeType.FIXED,
            fixedAdminFee = 2_000L
        )
        val variants = listOf(
            "RpI60.000",
            "Rpl60.000",
            "Rp|60.000",
            "Rp!60.000",
            "Rpi60.000",
            "Rp]60.000",
            "Rp[60.000",
            "Rp/60.000",
            "Rp16O.000"
        )
        for (token in variants) {
            val ocr = """
                DANA
                27 Dec 2026 · 10:12
                Transaction success!
                Send Money $token to Ridwan - 083848646429
                Total Payment $token
                Payment Method DANA Balance
                Transaction ID 2026122710121420010100166483639772299
            """.trimIndent()

            val result = parser.parseOcrText(ocr, ScanMode.AUTO, danaSettings, "01-01-2026 00:00:00").getOrThrow()
            assertEquals("Amount failed for $token", 160_000L, result.record.amount)
            assertEquals("Admin failed for $token", 2_000L, result.record.adminFee)
            assertEquals("Total failed for $token", 162_000L, result.record.total)
            assertEquals("Recipient name failed for $token", "Ridwan", result.record.recipientName)
            assertEquals("Recipient account failed for $token", "083848646429", result.record.recipientAccount)
        }
    }

    @Test
    fun parseDanaDroppedLeadingOne_reconcilesBothDirections() {
        val totalDroppedOcr = """
            DANA
            Transaction success!
            Send Money Rp160.000 to Ridwan - 083848646429
            Total Payment Rp60.000
            Transaction ID 2026122710121420010100166483639772299
        """.trimIndent()
        val totalDroppedResult = parser.parseOcrText(totalDroppedOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(160_000L, totalDroppedResult.record.amount)

        val sendMoneyDroppedOcr = """
            DANA
            Transaction success!
            Send Money Rp60.000 to Ridwan - 083848646429
            Total Payment Rp160.000
            Transaction ID 2026122710121420010100166483639772299
        """.trimIndent()
        val sendMoneyDroppedResult = parser.parseOcrText(sendMoneyDroppedOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(160_000L, sendMoneyDroppedResult.record.amount)

        val baseDroppedOcr = """
            Transfer Berhasil
            Bank Tujuan: DANA
            Nominal: Rp60.000
            Total Bayar: Rp160.000
        """.trimIndent()
        val baseDroppedResult = parser.parseOcrText(baseDroppedOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(160_000L, baseDroppedResult.record.amount)
    }

    @Test
    fun normalizeRupiahOcr_handlesStandaloneLeadingConfusableAndPreservesWords() {
        assertEquals("160.000", OfflineReceiptParser.normalizeRupiahOcr("I60.000"))
        assertEquals("Nominal: 160.000", OfflineReceiptParser.normalizeRupiahOcr("Nominal: l60.000"))
        assertEquals("RP INFO", OfflineReceiptParser.normalizeRupiahOcr("RP INFO"))
        assertEquals("RP I0", OfflineReceiptParser.normalizeRupiahOcr("RP I0"))
        assertEquals("Rp160.000/bulan", OfflineReceiptParser.normalizeRupiahOcr("Rp160.000/bulan"))

        val standaloneOcr = """
            Transfer Berhasil
            Bank Tujuan: DANA
            Nominal: I60.000
            Info: RP INFO
        """.trimIndent()
        val result = parser.parseOcrText(standaloneOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(160_000L, result.record.amount)
    }

    @Test
    fun parseFeeBearingTransfers_areNotAlteredByLeadingOneReconciliation() {
        val fee500kOcr = """
            Transfer Berhasil
            Bank Tujuan: MANDIRI
            Nominal: Rp500.000,00
            Biaya Admin: Rp2.500,00
            Total: Rp502.500,00
        """.trimIndent()
        val fee500kResult = parser.parseOcrText(fee500kOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(500_000L, fee500kResult.record.amount)

        val fee100kOcr = """
            Transfer Berhasil
            Bank Tujuan: BCA
            Nominal: Rp100.000
            Biaya Admin: Rp800
            Total Payment: Rp100.800
        """.trimIndent()
        val fee100kResult = parser.parseOcrText(fee100kOcr, ScanMode.TRF, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(100_000L, fee100kResult.record.amount)
    }

    @Test
    fun parseDanaFreedomInternet_autoDetectsPaketDataAndExtractsAllFields() {
        val danaSettings = AppSettings(
            storeName = "TOKO TAJUL",
            showAdminFee = true,
            adminFeeType = AdminFeeType.FIXED,
            fixedAdminFee = 2_000L
        )
        val ocr = """
            DANA
            27 Dec 2026 · 22:00
            DANA ID 0857····7870
            Transaction success!
            Freedom Internet 13GB / 7 Hari 0857 2110
            Total Payment Rp27.900
            Payment Method DANA Balance
            (SmartPay)
            Order Detail Success
            Transaction Detail
            Group Transaction ID ··· 9999
            Transaction ID 202612271112128001001
            66487458390000
            Merchant Order ID 202612271113000002001
            66000367478268
            Secured by DANA PROTECTION
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, danaSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("PAKET_DATA", result.record.billCategory)
        assertEquals("INDOSAT", result.record.serviceName)
        assertEquals("08572110", result.record.customerNo)
        assertEquals("27-12-2026 22:00:00", result.record.date)
        assertEquals("20261227111212800100166487458390000", result.record.ref)
        assertEquals(27_900L, result.record.amount)
        assertEquals(2_000L, result.record.adminFee)
        assertEquals(29_900L, result.record.total)
        assertTrue(result.record.details.any { it.label == "PAKET" && it.value == "FREEDOM INTERNET 13GB / 7 HARI" })
        assertEquals("", result.record.customerName)
    }

    @Test
    fun parseUnknownFutureDataPackages_detectsProviderAcrossAllMajorCarriers() {
        val cases = listOf(
            Triple("Paket Misteri Alpha 25GB / 30 Hari 0812 3456 7890", "TELKOMSEL", "081234567890"),
            Triple("Super Paket Baru 10GB 0857 1122 3344", "INDOSAT", "085711223344"),
            Triple("Promo Xtra Future 50GB 0878 5566 7788", "XL", "087855667788"),
            Triple("Kuota Hebat 8GB 0838 9988 7766", "AXIS", "083899887766"),
            Triple("Data Spesial 15GB 0895 4433 2211", "TRI", "089544332211"),
            Triple("Kuota Mantap 30GB 0882 1234 5678", "SMARTFREN", "088212345678"),
            Triple("by.U Kaget 12GB 0851 5678 9012", "BY.U", "085156789012")
        )
        for ((productLine, expectedProvider, expectedPhone) in cases) {
            val ocr = """
                DANA
                27 Dec 2026 · 22:00
                DANA ID 0857····7870
                Transaction success!
                $productLine
                Total Payment Rp35.000
                Payment Method DANA Balance
                Order Detail Success
            """.trimIndent()
            val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
            assertEquals("Type failed for $productLine", ReceiptType.TAGIHAN, result.detectedType)
            assertEquals("Category failed for $productLine", "PAKET_DATA", result.record.billCategory)
            assertEquals("Provider failed for $productLine", expectedProvider, result.record.serviceName)
            assertEquals("Phone failed for $productLine", expectedPhone, result.record.customerNo)
            assertTrue(
                "Expected PAKET detail without phone for $productLine",
                result.record.details.any { it.label == "PAKET" && !it.value.contains(expectedPhone) }
            )
        }
    }

    @Test
    fun parseDanaDataPackage_handlesWrappedPhoneOnNextLine() {
        val ocr = """
            DANA
            27 Dec 2026 · 22:00
            Transaction success!
            Freedom Internet 13GB / 7 Hari
            0857 2110 1234
            Total Payment Rp27.900
            Payment Method DANA Balance
            Order Detail Success
        """.trimIndent()
        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertEquals("PAKET_DATA", result.record.billCategory)
        assertEquals("INDOSAT", result.record.serviceName)
        assertEquals("085721101234", result.record.customerNo)
        assertTrue(result.record.details.any { it.label == "PAKET" && it.value == "FREEDOM INTERNET 13GB / 7 HARI" })
    }

    @Test
    fun parseLabeledShopeeAndPpobDataPackage_doesNotPolluteCustomerName() {
        val ocr = """
            Order Details
            Nama Paket: Telkomsel Combo Sakti 15GB
            No. Tujuan: 0812-3456-7890
            Total Bayar: Rp52.000
        """.trimIndent()
        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertEquals("PAKET_DATA", result.record.billCategory)
        assertEquals("TELKOMSEL", result.record.serviceName)
        assertEquals("081234567890", result.record.customerNo)
        assertEquals("", result.record.customerName)
        assertTrue(result.record.details.any { it.label == "PAKET" && it.value == "TELKOMSEL COMBO SAKTI 15GB" })
    }

    @Test
    fun parsePulsaReguler_detectsPulsaAndProviderFromPrefix() {
        val ocr = """
            DANA
            27 Dec 2026 · 22:00
            Transaction success!
            Pulsa 25.000 0895 1234 5678
            Total Payment Rp26.000
            Order Detail Success
        """.trimIndent()
        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, result.detectedType)
        assertEquals("PULSA", result.record.billCategory)
        assertEquals("TRI", result.record.serviceName)
        assertEquals("089512345678", result.record.customerNo)
        assertEquals(26_000L, result.record.amount)
        assertTrue(result.record.details.any { it.label == "PRODUK" && it.value == "PULSA 25.000" })
    }

    @Test
    fun parseTransferWithQuotaNote_andFixedBroadband_doNotRegress() {
        val trfNoteOcr = """
            DANA
            27 Dec 2026 · 10:12
            Transaction success!
            Send Money Rp100.000 to Ridwan - 083848646429
            Total Payment Rp100.000
            Receiver Detail
            Name Ridwan
            DANA Account 083848646429
            Catatan: bayar kuota 10GB
        """.trimIndent()
        val trfResult = parser.parseOcrText(trfNoteOcr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TRF, trfResult.detectedType)
        assertEquals(100_000L, trfResult.record.amount)

        val biznetOcr = """
            Pembayaran Tagihan BIZNET
            No. Pelanggan: 90012345
            Nama: ANDI
            Periode: DES 2026
            Tagihan: Rp250.000
        """.trimIndent()
        val biznetResult = parser.parseOcrText(biznetOcr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, biznetResult.detectedType)
        assertEquals("INTERNET", biznetResult.record.billCategory)

        val indihomeOcr = """
            Pembayaran INDIHOME
            No. Pelanggan: 122334455667
            Nama: BUDI
            Periode: DES 2026
            Tagihan: Rp350.000
        """.trimIndent()
        val indihomeResult = parser.parseOcrText(indihomeOcr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, indihomeResult.detectedType)
        assertEquals("TELKOM", indihomeResult.record.billCategory)

        val telkomselOcr = """
            Pembayaran TELKOMSEL
            No. HP: 081234567890
            Total Bayar: Rp50.000
        """.trimIndent()
        val tselResult = parser.parseOcrText(telkomselOcr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()
        assertEquals(ReceiptType.TAGIHAN, tselResult.detectedType)
        assertEquals("PULSA", tselResult.record.billCategory)
        assertEquals("TELKOMSEL", tselResult.record.serviceName)
    }

    @Test
    fun parseDanaTokenListrik_extractsTokenMeterNameKwhAndRef() {
        val ocr = """
            DANA
            14 Oct 2026 · 21:32
            DANA ID 0857····7870
            Transaction success!
            Token Listrik 20Rb 45027294680 PARNO
            Token Number
            7300 0118 9068 2227
            1558
            kWh Amount : 14,1
            Input the numbers to the electric meter.
            Total Payment Rp21.500
            Payment Method DANA Balance
            (SmartPay)
            Order Detail Success
            Transaction Detail
            Group Transaction ID ··· 6327
            Token Listrik 20Rb
            Transaction ID 202610141112128001001
            66482958616328
            Merchant Order ID 202610141113000002001
            66003131455749
            Secured by DANA PROTECTION
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.PLN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("73000118906822271558", result.record.token)
        assertEquals("45027294680", result.record.meterNo)
        assertEquals("PARNO", result.record.customerName)
        assertEquals("14.1", result.record.kwh)
        assertEquals(21_500L, result.record.amount)
        assertEquals("20261014111212800100166482958616328", result.record.ref)
    }

    @Test
    fun parseDanaTokenListrik_handlesOverlappedTokenAndKwhLine() {
        val ocr = """
            DANA
            14 Oct 2026 · 21:32
            DANA ID 0857····7870
            Transaction success!
            Token Listrik 20Rb 45027294680 PARNO
            Token Number
            7300 0118 9068 2227
            1558mount : 14,1
            Input the numbers to the electric meter.
            Total Payment Rp21.500
            Payment Method DANA Balance
            Order Detail Success
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.PLN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("73000118906822271558", result.record.token)
        assertEquals("14.1", result.record.kwh)
        assertEquals("45027294680", result.record.meterNo)
        assertEquals("PARNO", result.record.customerName)
    }

    @Test
    fun parseDanaTokenListrik_handlesOccludedLast4DigitsWithoutMisclassifyingAsTransfer() {
        val ocr = """
            DANA
            14 Oct 2026 · 21:32
            DANA ID 0857····7870
            Transaction success!
            Token Listrik 20Rb 45027294680 PARNO
            Token Number
            7300 0118 9068 2227
            mount : 14,1
            Input the numbers to the electric meter.
            Total Payment Rp21.500
            Payment Method DANA Balance
            Order Detail Success
        """.trimIndent()

        val result = parser.parseOcrText(ocr, ScanMode.AUTO, defaultSettings, "01-01-2026 00:00:00").getOrThrow()

        assertEquals(ReceiptType.PLN, result.detectedType)
        assertTrue(result.confident)
        assertEquals("7300011890682227", result.record.token)
        assertEquals("14.1", result.record.kwh)
        assertEquals("45027294680", result.record.meterNo)
        assertEquals("PARNO", result.record.customerName)
        assertEquals(21_500L, result.record.amount)
    }
}
