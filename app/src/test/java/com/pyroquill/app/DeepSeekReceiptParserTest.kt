package com.pyroquill.app

import com.pyroquill.app.data.AdminFeeType
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.data.SenderProfile
import com.pyroquill.app.ocr.DeepSeekReceiptParser
import com.pyroquill.app.ocr.DeepSeekReceiptParser.Companion.asRupiahLong
import com.pyroquill.app.ocr.ScanMode
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekReceiptParserTest {

    @Test
    fun buildCompletionsUrl_handlesVariants() {
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            DeepSeekReceiptParser.buildCompletionsUrl("https://api.deepseek.com")
        )
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            DeepSeekReceiptParser.buildCompletionsUrl("https://api.deepseek.com/v1/")
        )
        assertEquals(
            "https://custom.endpoint/chat/completions",
            DeepSeekReceiptParser.buildCompletionsUrl("https://custom.endpoint/chat/completions")
        )
    }

    @Test
    fun parseJsonResponse_handlesMarkdownFencesAndTransferReceipt() {
        val raw = """
            ```json
            {
              "tipe_struk": "trf",
              "confident": true,
              "date": "16-12-2026 08:10:00",
              "ref": "202612160001",
              "amount": "Rp 150.000,00",
              "r_bank": "BCA",
              "r_num": "1234567890",
              "r_name": "BUDI",
              "s_name": "",
              "note": "Bayar barang"
            }
            ```
        """.trimIndent()

        val settings = AppSettings(
            adminFeeType = AdminFeeType.FIXED,
            fixedAdminFee = 5_000L,
            showSender = true,
            savedSenders = listOf(SenderProfile("TOKO ANDI", "MANDIRI", "99887766")),
            defaultSenderIndex = 0
        )

        val parsed = DeepSeekReceiptParser.parseJsonResponse(raw, ReceiptType.TRF, settings)
        assertEquals(ReceiptType.TRF, parsed.detectedType)
        assertTrue(parsed.confident)
        assertEquals(150_000L, parsed.record.amount)
        assertEquals(5_000L, parsed.record.adminFee)
        assertEquals(155_000L, parsed.record.total)
        assertEquals("BCA", parsed.record.recipientBank)
        assertEquals("BUDI", parsed.record.recipientName)
        assertEquals("TOKO ANDI", parsed.record.senderName)
    }

    @Test
    fun parseJsonResponse_handlesPlnTokenAndNormalizesDigits() {
        val raw = """
            {
              "tipe_struk": "pln",
              "confident": false,
              "date": "16-12-2026 09:00:00",
              "ref": "PLN123",
              "amount": 50000,
              "id_pel": "5123456789",
              "no_meter": "14123456789",
              "nama": "SITI",
              "tarif_daya": "R1/900VA",
              "kwh": "34.5",
              "token": "1234-5678-9012-3456-7890",
              "ppj": "1500"
            }
        """.trimIndent()

        val parsed = DeepSeekReceiptParser.parseJsonResponse(raw, ReceiptType.TRF)
        assertEquals(ReceiptType.PLN, parsed.detectedType)
        assertFalse(parsed.confident)
        assertEquals("12345678901234567890", parsed.record.token)
        assertEquals(1500L, parsed.record.ppj)
        assertEquals(null, parsed.record.materai)
    }

    @Test
    fun parseJsonResponse_handlesTagihanAndInfersCategory() {
        val raw = """
            {
              "tipe_struk": "tagihan",
              "confident": true,
              "date": "16-12-2026 10:00:00",
              "ref": "PDAM888",
              "layanan": "PDAM TIRTA RAHARJA",
              "kategori": "LAINNYA",
              "no_pel": "00112233",
              "nama": "DEWI",
              "periode": "202612",
              "amount": "Rp 75.000",
              "denda": "Rp 2.500",
              "details": [
                { "label": "STAND METER", "value": "100 - 120" },
                { "label": "KOSONG", "value": "-" }
              ]
            }
        """.trimIndent()

        val settings = AppSettings(fixedAdminFee = 2_500L)
        val parsed = DeepSeekReceiptParser.parseJsonResponse(raw, ReceiptType.TAGIHAN, settings)
        assertEquals(ReceiptType.TAGIHAN, parsed.detectedType)
        assertEquals("PDAM", parsed.record.billCategory)
        assertEquals(75_000L, parsed.record.amount)
        assertEquals(2_500L, parsed.record.penalty)
        assertEquals(80_000L, parsed.record.total)
        assertEquals(1, parsed.record.details.size)
        assertEquals("STAND METER", parsed.record.details[0].label)
    }

    @Test
    fun cleanMaskedAccount_removesStrayLettersAndNormalizesBullets() {
        assertEquals("********6018", DeepSeekReceiptParser.cleanMaskedAccount("****K****6018"))
        assertEquals("****8733", DeepSeekReceiptParser.cleanMaskedAccount("•••• 8733"))
        assertEquals("1234567890", DeepSeekReceiptParser.cleanMaskedAccount("1234567890"))

        val raw = """
            {
              "tipe_struk": "trf",
              "confident": true,
              "amount": 10000,
              "r_bank": "BANK JAGO",
              "r_num": "****K****6018",
              "r_name": "TAJUL ALAM ALAUDDIN",
              "s_bank": "SEABANK",
              "s_num": "•••• 8733",
              "s_name": "TAJUL ALAM ALAUDDIN"
            }
        """.trimIndent()
        val parsed = DeepSeekReceiptParser.parseJsonResponse(raw, ReceiptType.TRF)
        assertEquals("********6018", parsed.record.recipientAccount)
        assertEquals("****8733", parsed.record.senderAccount)
    }

    @Test
    fun parseJsonResponse_truncatedJsonThrowsFriendlyMessage() {
        val truncated = """{"tipe_struk":"trf","confident":true,"date":"21-12-2026 19:17:00","ref":"2026122110121420010100166483636482369","amount":100000,"note":"Send Money","r_bank"""
        var thrown: IllegalStateException? = null
        try {
            DeepSeekReceiptParser.parseJsonResponse(truncated, ReceiptType.TRF)
        } catch (e: IllegalStateException) {
            thrown = e
        }
        val msg = thrown?.message.orEmpty()
        assertTrue("Expected IllegalStateException to be thrown", thrown != null)
        assertFalse("Should not leak raw parser error: $msg", msg.contains("Unexpected JSON token"))
        assertTrue("Expected friendly Indonesian message: $msg", msg.contains("terpotong", ignoreCase = true))
    }

    @Test
    fun parseJsonResponse_extractsJsonWrappedInExtraProse() {
        val wrapped = """
            Berikut hasil ekstraksi struk Anda:
            {"tipe_struk":"trf","confident":true,"amount":50000,"r_bank":"DANA","r_name":"ANI"}
            Semoga membantu.
        """.trimIndent()

        val parsed = DeepSeekReceiptParser.parseJsonResponse(wrapped, ReceiptType.TRF)
        assertEquals(ReceiptType.TRF, parsed.detectedType)
        assertEquals(50_000L, parsed.record.amount)
        assertEquals("DANA", parsed.record.recipientBank)
        assertEquals("ANI", parsed.record.recipientName)
    }

    @Test
    fun extractAssistantCompletion_readsContentAndFinishReason() {
        val lengthBody = """
            {
              "choices": [
                {
                  "finish_reason": "length",
                  "message": { "content": "{\"tipe_struk\":\"trf\"" }
                }
              ]
            }
        """.trimIndent()
        val lengthCompletion = DeepSeekReceiptParser.extractAssistantCompletion(lengthBody)
        assertEquals("length", lengthCompletion?.finishReason)
        assertEquals("""{"tipe_struk":"trf"""", lengthCompletion?.content)

        val stopBody = """
            {
              "choices": [
                {
                  "finish_reason": "stop",
                  "message": { "content": "{\"tipe_struk\":\"trf\",\"amount\":10000}" }
                }
              ]
            }
        """.trimIndent()
        val stopCompletion = DeepSeekReceiptParser.extractAssistantCompletion(stopBody)
        assertEquals("stop", stopCompletion?.finishReason)
        assertEquals("""{"tipe_struk":"trf","amount":10000}""", stopCompletion?.content)
    }

    @Test
    fun parseJsonResponse_handlesSingleDecimalFloatAmounts() {
        val floatJson = """{"tipe_struk":"trf","confident":true,"amount":150000.0,"r_bank":"BCA","r_name":"BUDI"}"""
        val floatParsed = DeepSeekReceiptParser.parseJsonResponse(floatJson, ReceiptType.TRF)
        assertEquals(150_000L, floatParsed.record.amount)

        val strFloatJson = """{"tipe_struk":"trf","confident":true,"amount":"150000.0","r_bank":"BCA","r_name":"BUDI"}"""
        val strFloatParsed = DeepSeekReceiptParser.parseJsonResponse(strFloatJson, ReceiptType.TRF)
        assertEquals(150_000L, strFloatParsed.record.amount)
    }

    @Test
    fun asRupiahLong_normalizesOcrConfusablesAndPreservesNonNumericWords() {
        val confusableCases = listOf(
            "RpI60.000" to 160_000L,
            "Rpl60.000" to 160_000L,
            "Rp|60.000" to 160_000L,
            "Rp!60.000" to 160_000L,
            "Rp16O.000" to 160_000L,
            "Rp16o.000" to 160_000L,
            "RpI60.000,00" to 160_000L,
            "IDR |60.000" to 160_000L
        )
        for ((input, expected) in confusableCases) {
            assertEquals("Failed for '$input'", expected, JsonPrimitive(input).asRupiahLong())
        }
        assertNull(JsonPrimitive("RP INFO").asRupiahLong())
        assertEquals(0L, JsonPrimitive("Rp I0").asRupiahLong())

        val json = """{"tipe_struk":"trf","confident":true,"amount":"RpI60.000","r_bank":"DANA","r_name":"Ridwan","r_num":"083848646429"}"""
        val parsed = DeepSeekReceiptParser.parseJsonResponse(json, ReceiptType.TRF)
        assertEquals(160_000L, parsed.record.amount)
    }

    @Test
    fun buildSystemPrompt_warnsAboutOcrConfusablesAndCrossCheck() {
        val prompt = DeepSeekReceiptParser.buildSystemPrompt(ScanMode.AUTO)
        assertTrue(prompt.contains("RpI60.000"))
        assertTrue(prompt.contains("Send Money"))
        assertTrue(prompt.contains("Total Payment"))
        assertTrue(prompt.contains("PAKET_DATA"))
        assertTrue(prompt.contains("Freedom Internet"))
        assertTrue(prompt.contains("Token Listrik"))
        assertTrue(prompt.contains("kWh Amount"))
    }

    @Test
    fun parseJsonResponse_normalizesMobileDataCategoryServiceAndPackage() {
        val misclassifiedInternet = """
            {
              "tipe_struk": "tagihan",
              "confident": true,
              "layanan": "Freedom Internet 13GB / 7 Hari 0857 2110",
              "kategori": "INTERNET",
              "no_pel": "",
              "amount": 27900,
              "details": []
            }
        """.trimIndent()
        val parsed1 = DeepSeekReceiptParser.parseJsonResponse(misclassifiedInternet, ReceiptType.TAGIHAN)
        assertEquals("PAKET_DATA", parsed1.record.billCategory)
        assertEquals("INDOSAT", parsed1.record.serviceName)
        assertEquals("08572110", parsed1.record.customerNo)
        assertTrue(parsed1.record.details.any { it.label == "PAKET" && it.value == "FREEDOM INTERNET 13GB / 7 HARI" })

        val misclassifiedTelkom = """
            {
              "tipe_struk": "tagihan",
              "confident": true,
              "layanan": "DANA",
              "kategori": "TELKOM",
              "no_pel": "081234567890",
              "amount": 55000,
              "details": [
                { "label": "PAKET", "value": "Telkomsel Super Seru 20GB 0812 3456 7890" }
              ]
            }
        """.trimIndent()
        val parsed2 = DeepSeekReceiptParser.parseJsonResponse(misclassifiedTelkom, ReceiptType.TAGIHAN)
        assertEquals("PAKET_DATA", parsed2.record.billCategory)
        assertEquals("TELKOMSEL", parsed2.record.serviceName)
        assertEquals("081234567890", parsed2.record.customerNo)
        assertTrue(parsed2.record.details.any { it.label == "PAKET" && it.value == "TELKOMSEL SUPER SERU 20GB" })
    }
}
