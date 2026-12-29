package com.pyroquill.app.ocr

import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.MobileProductHelper
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class ScanMode {
    AUTO,
    TRF,
    PLN,
    TAGIHAN;

    fun toReceiptTypeOrNull(): ReceiptType? = when (this) {
        AUTO -> null
        TRF -> ReceiptType.TRF
        PLN -> ReceiptType.PLN
        TAGIHAN -> ReceiptType.TAGIHAN
    }

    companion object {
        fun fromReceiptType(type: ReceiptType): ScanMode = when (type) {
            ReceiptType.TRF -> TRF
            ReceiptType.PLN -> PLN
            ReceiptType.TAGIHAN -> TAGIHAN
        }
    }
}

data class ParsedReceiptResult(
    val detectedType: ReceiptType,
    val confident: Boolean,
    val record: ReceiptRecord
)

internal data class AiCompletionResult(
    val content: String,
    val finishReason: String?
)

internal class JsonParseFailureException(
    message: String,
    val isTruncated: Boolean,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

class DeepSeekReceiptParser(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun parseOcrText(
        ocrText: String,
        mode: ScanMode,
        settings: AppSettings
    ): Result<ParsedReceiptResult> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = settings.apiKey.trim()
            require(apiKey.isNotEmpty()) {
                "API Key DeepSeek belum diisi. Silakan masukkan di menu Pengaturan."
            }
            require(ocrText.isNotBlank()) {
                "Teks pada gambar tidak terbaca. Pastikan gambar jelas dan tidak terpotong."
            }

            val endpoint = buildCompletionsUrl(settings.apiBaseUrl)
            val model = settings.apiModel.trim().ifEmpty { "deepseek-chat" }
            val systemPrompt = buildSystemPrompt(mode)
            val userPrompt = "Berikut hasil teks OCR dari screenshot transaksi:\n\n$ocrText"
            val fallbackType = mode.toReceiptTypeOrNull() ?: ReceiptType.TRF

            var lastError: Throwable? = null
            var lastFinishReason: String? = null
            for (attempt in 0..1) {
                val completion = executeCompletionCall(
                    endpoint = endpoint,
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )
                lastFinishReason = completion.finishReason
                try {
                    return@runCatching parseJsonResponse(
                        jsonText = completion.content,
                        fallbackType = fallbackType,
                        settings = settings
                    )
                } catch (e: JsonParseFailureException) {
                    lastError = e
                    val shouldRetry = attempt == 0
                    if (!shouldRetry) break
                } catch (e: SerializationException) {
                    lastError = e
                    val shouldRetry = attempt == 0
                    if (!shouldRetry) break
                }
            }

            if (lastFinishReason.equals("length", ignoreCase = true)) {
                throw IllegalStateException(
                    "Respon AI terpotong (batas token habis). Coba pindai ulang atau ganti model AI di Pengaturan.",
                    lastError
                )
            }
            throw IllegalStateException(
                "Format respon AI tidak lengkap atau tidak valid. Silakan coba pindai ulang.",
                lastError
            )
        }
    }

    private fun executeCompletionCall(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String
    ): AiCompletionResult {
        val requestJson = buildJsonObject {
            put("model", model)
            put("temperature", 0.0)
            put("max_tokens", 4096)
            put("response_format", buildJsonObject { put("type", "json_object") })
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMsg = extractErrorMessage(bodyStr)
                error("API Error (${response.code}): ${apiMsg ?: response.message}")
            }
            extractAssistantCompletion(bodyStr)
                ?: error("Respon AI kosong atau format API tidak dikenali.")
        }
    }

    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = settings.apiKey.trim()
            require(apiKey.isNotEmpty()) { "API Key masih kosong." }
            val endpoint = buildCompletionsUrl(settings.apiBaseUrl)
            val model = settings.apiModel.trim().ifEmpty { "deepseek-chat" }

            val requestJson = buildJsonObject {
                put("model", model)
                put("temperature", 0.0)
                put("max_tokens", 16)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with OK only.")
                    })
                })
            }.toString()

            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val apiMsg = extractErrorMessage(bodyStr)
                    error("HTTP ${response.code}: ${apiMsg ?: response.message}")
                }
                val content = extractAssistantContent(bodyStr).orEmpty().trim()
                "Koneksi berhasil ($model): ${content.ifBlank { "OK" }}"
            }
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val jsonParser = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        internal fun buildCompletionsUrl(baseUrl: String): String {
            val clean = baseUrl.trim().ifEmpty { "https://api.deepseek.com" }.trimEnd('/')
            return if (clean.endsWith("/chat/completions")) clean else "$clean/chat/completions"
        }

        internal fun buildSystemPrompt(mode: ScanMode): String {
            val categories = BillProfiles.profiles.keys.joinToString(", ")
            val typeInstruction = when (mode) {
                ScanMode.AUTO -> """
                    Tentukan jenis transaksi ke salah satu dari: "trf", "pln", "tagihan".
                    - "trf": transfer antar bank/sesama bank/e-wallet/QRIS transfer (BCA, BRI, BNI, Mandiri, BSI, SeaBank, Jago, DANA, OVO, GoPay, ShopeePay, dll).
                    - "pln": pembelian TOKEN LISTRIK PRABAYAR (ada 20 digit angka token/stroom dan kWh).
                    - "tagihan": pembayaran tagihan/PPOB (PLN pascabayar, PDAM, BPJS, IndiHome/Telkom, pembelian pulsa/paket data/kuota seluler, topup ewallet, cicilan/multifinance, PBB, Samsat, pajak, voucher game, dll). Pembelian pulsa/paket data/kuota seluler (misal lewat DANA, Shopee, GoPay, OVO, m-Banking seperti "Freedom Internet 13GB / 7 Hari", "Combo Sakti", "Xtra Combo", "Bronet") WAJIB masuk "tipe_struk": "tagihan" (BUKAN "trf"), walaupun dibayar memakai DANA Balance.
                    Isi "confident": true jika sangat yakin, false jika meragukan.
                """.trimIndent()
                ScanMode.TRF -> """Ekstrak sebagai bukti transfer ("tipe_struk": "trf", "confident": true)."""
                ScanMode.PLN -> """Ekstrak sebagai token PLN prabayar ("tipe_struk": "pln", "confident": true)."""
                ScanMode.TAGIHAN -> """Ekstrak sebagai tagihan/PPOB ("tipe_struk": "tagihan", "confident": true)."""
            }

            return """
                Kamu adalah parser struk transaksi keuangan Indonesia yang sangat teliti.
                Kembalikan HANYA objek JSON valid (tanpa teks tambahan, tanpa markdown).
                $typeInstruction

                Aturan umum:
                - Nominal uang ("amount", "denda", "materai", "ppn", "ppj", "angsuran", "rp_stroom") harus berupa angka bulat integer Rupiah tanpa "Rp", tanpa titik ribuan, dan abaikan ",00" di belakang koma.
                - Waspadai salah baca OCR setelah "Rp"/"IDR": karakter mirip angka tepat setelah "Rp" seperti "I", "l", "|", "!", "i", "]", "[", "/" sering merupakan digit "1" (contoh: "RpI60.000"/"Rpl60.000"/"Rp|60.000" -> 160000), dan "O"/"o" adalah "0". Cross-check "Send Money"/"Kirim Uang" dengan "Total Payment"/"Total Bayar" jika salah satunya kehilangan digit "1" di depan (misal 60000 vs 160000 -> gunakan 160000).
                - Tanggal ("date") ubah sebisa mungkin ke format "DD-MM-YYYY HH:mm:ss" (jika jam tidak ada pakai "00:00:00", jika tanggal tidak ditemukan kosongkan "").
                - Nomor referensi / SN / No. Transaksi masukkan ke "ref".
                - Jika suatu field tidak ada pada teks OCR atau tidak relevan dengan "tipe_struk", JANGAN sertakan field tersebut (hemat token output). Jangan mengarang data.

                Skema referensi field JSON (sertakan hanya field yang relevan dan ada nilainya):
                {
                  "tipe_struk": "trf" | "pln" | "tagihan",
                  "confident": true | false,
                  "date": "",
                  "ref": "",
                  "amount": 0,
                  "note": "",
                  "r_bank": "",
                  "r_num": "",
                  "r_name": "",
                  "s_bank": "",
                  "s_num": "",
                  "s_name": "",
                  "id_pel": "",
                  "no_meter": "",
                  "nama": "",
                  "tarif_daya": "",
                  "kwh": "",
                  "token": "",
                  "materai": null,
                  "ppn": null,
                  "ppj": null,
                  "angsuran": null,
                  "rp_stroom": null,
                  "info": "",
                  "layanan": "",
                  "kategori": "",
                  "no_pel": "",
                  "periode": "",
                  "denda": 0,
                  "details": [
                    { "label": "LABEL SINGKAT", "value": "NILAI" }
                  ]
                }

                Panduan tambahan:
                - Untuk "trf": isi "r_bank" (bank/e-wallet tujuan), "r_num" (rekening/HP tujuan), "r_name" (nama penerima), serta "s_bank"/"s_num"/"s_name" bila ada data pengirim. Untuk nomor rekening bermasking ("r_num", "s_num"), hanya sisakan angka dan tanda "*" (ubah masking "•" atau "x" menjadi "*", dan buang huruf/karakter nyasar di antara "*" seperti "K").
                - Untuk "pln": "token" hanya 20 digit angka tanpa spasi/tanda hubung (atau digit yang terbaca jika terpotong/tertumpuk). "kwh" contohnya "68.9" atau "135,2". Struk DANA "Token Listrik 20Rb <no_meter> <NAMA>" dengan "Token Number" dan "kWh Amount" adalah "tipe_struk": "pln" (BUKAN "trf"), meskipun 4 digit terakhir token tertumpuk dengan "kWh Amount" — ekstrak "no_meter" (11-12 digit), "nama", "kwh" (misal "14.1"), dan "token".
                - Untuk "tagihan": pilih "kategori" dari daftar ini: [$categories]. Bedakan "PAKET_DATA" (kuota/paket internet seluler), "PULSA" (pulsa seluler), dan "INTERNET" (khusus broadband/WiFi rumah seperti Biznet/MyRepublic/First Media). Isi "layanan", "no_pel", "nama", "periode", "denda", dan masukkan informasi tambahan penting (maksimal 12 item, seperti STAND METER, LEMBAR, SN, PRODUK, PAKET, ANGSURAN KE, TENOR) ke array "details".
                - Khusus "PAKET_DATA" / "PULSA": isi "layanan" dengan nama provider seluler ("TELKOMSEL", "INDOSAT", "XL", "AXIS", "TRI", "SMARTFREN", "BY.U" dari teks atau prefix 08xx), isi "no_pel" dengan nomor HP tujuan (abaikan DANA ID pengirim), dan masukkan nama paket ke "details" sebagai { "label": "PAKET", "value": "<NAMA PAKET PERSIS DARI STRUK TANPA NO HP>" } (contoh: "Freedom Internet 13GB / 7 Hari").
            """.trimIndent()
        }

        internal fun extractAssistantCompletion(responseBody: String): AiCompletionResult? {
            return runCatching {
                val root = jsonParser.parseToJsonElement(responseBody).jsonObject
                val choices = root["choices"] as? JsonArray ?: return null
                val first = choices.firstOrNull()?.jsonObject ?: return null
                val finishReason = first["finish_reason"]?.asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                val message = first["message"] as? JsonObject ?: return null
                val content = message["content"]?.asStringOrNull() ?: return null
                AiCompletionResult(content = content, finishReason = finishReason)
            }.getOrNull()
        }

        internal fun extractAssistantContent(responseBody: String): String? {
            return extractAssistantCompletion(responseBody)?.content
        }

        internal fun extractErrorMessage(responseBody: String): String? {
            return runCatching {
                val root = jsonParser.parseToJsonElement(responseBody).jsonObject
                val err = root["error"] as? JsonObject
                err?.get("message")?.asStringOrNull() ?: root["message"]?.asStringOrNull()
            }.getOrNull()
        }

        fun parseJsonResponse(
            jsonText: String,
            fallbackType: ReceiptType,
            settings: AppSettings = AppSettings(),
            nowStr: String = currentTimestampStr()
        ): ParsedReceiptResult {
            val cleanedJson = extractJsonObjectString(stripMarkdownFences(jsonText))
            val obj = try {
                jsonParser.parseToJsonElement(cleanedJson).jsonObject
            } catch (e: SerializationException) {
                val rawMsg = e.message.orEmpty()
                val isTruncated = rawMsg.contains("EOF", ignoreCase = true) ||
                    rawMsg.contains("Unexpected end", ignoreCase = true) ||
                    rawMsg.contains("unterminated", ignoreCase = true)
                val friendlyMsg = if (isTruncated) {
                    "Respon AI terpotong sebelum JSON selesai. Silakan coba pindai ulang."
                } else {
                    "Format respon AI tidak valid. Silakan coba pindai ulang."
                }
                throw JsonParseFailureException(friendlyMsg, isTruncated = isTruncated, cause = e)
            } catch (e: IllegalArgumentException) {
                throw JsonParseFailureException(
                    "Format respon AI tidak valid. Silakan coba pindai ulang.",
                    isTruncated = false,
                    cause = e
                )
            }

            val rawType = (obj["tipe_struk"] ?: obj["detected_type"])?.asStringOrNull()?.lowercase()?.trim()
            val detectedType = when (rawType) {
                "trf", "transfer" -> ReceiptType.TRF
                "pln", "token" -> ReceiptType.PLN
                "tagihan", "bill", "ppob" -> ReceiptType.TAGIHAN
                else -> fallbackType
            }

            val confident = obj["confident"]?.asBooleanOrNull()
                ?: obj["auto_confident"]?.asBooleanOrNull()
                ?: true

            val amount = obj["amount"]?.asRupiahLong()
                ?: obj["nominal"]?.asRupiahLong()
                ?: 0L

            val dateStr = obj["date"]?.asStringOrNull()?.trim().orEmpty().ifEmpty { nowStr }
            val refStr = (obj["ref"] ?: obj["referensi"] ?: obj["sn"])?.asStringOrNull()?.trim().orEmpty()
            val noteStr = (obj["note"] ?: obj["catatan"])?.asStringOrNull()?.trim().orEmpty()

            val adminFee = AdminFeeCalculator.calculate(amount, settings)
            val defaultSender = if (settings.showSender && settings.defaultSenderIndex in settings.savedSenders.indices) {
                settings.savedSenders[settings.defaultSenderIndex]
            } else {
                null
            }

            val record = when (detectedType) {
                ReceiptType.TRF -> {
                    val sName = obj["s_name"]?.asStringOrNull()?.trim().orEmpty().ifEmpty { defaultSender?.name.orEmpty() }
                    val sBank = obj["s_bank"]?.asStringOrNull()?.trim().orEmpty().ifEmpty { defaultSender?.bank.orEmpty() }
                    val rawSNum = obj["s_num"]?.asStringOrNull()?.trim().orEmpty().ifEmpty { defaultSender?.accountNumber.orEmpty() }
                    val sNum = cleanMaskedAccount(rawSNum)
                    val rNum = cleanMaskedAccount((obj["r_num"] ?: obj["rek"])?.asStringOrNull().orEmpty())
                    ReceiptRecord(
                        type = ReceiptType.TRF,
                        date = dateStr,
                        ref = refStr,
                        storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
                        storeAddress = settings.storeAddress,
                        footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
                        amount = amount,
                        adminFee = adminFee,
                        note = noteStr,
                        templateIndex = settings.templateFor(ReceiptType.TRF),
                        recipientBank = (obj["r_bank"] ?: obj["bank"])?.asStringOrNull()?.trim().orEmpty(),
                        recipientAccount = rNum,
                        recipientName = (obj["r_name"] ?: obj["nama"])?.asStringOrNull()?.trim().orEmpty(),
                        senderName = sName,
                        senderBank = sBank,
                        senderAccount = sNum
                    )
                }
                ReceiptType.PLN -> {
                    val rawToken = obj["token"]?.asStringOrNull().orEmpty().filter { it.isDigit() }
                    ReceiptRecord(
                        type = ReceiptType.PLN,
                        date = dateStr,
                        ref = refStr,
                        storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
                        storeAddress = settings.storeAddress,
                        footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
                        amount = amount,
                        adminFee = adminFee,
                        note = noteStr,
                        templateIndex = settings.templateFor(ReceiptType.PLN),
                        idPel = obj["id_pel"]?.asStringOrNull()?.trim().orEmpty(),
                        meterNo = obj["no_meter"]?.asStringOrNull()?.trim().orEmpty(),
                        customerName = obj["nama"]?.asStringOrNull()?.trim().orEmpty(),
                        tarifDaya = obj["tarif_daya"]?.asStringOrNull()?.trim().orEmpty(),
                        kwh = obj["kwh"]?.asStringOrNull()?.trim().orEmpty(),
                        token = rawToken,
                        materai = obj["materai"]?.asOptionalRupiahLong(),
                        ppn = obj["ppn"]?.asOptionalRupiahLong(),
                        ppj = obj["ppj"]?.asOptionalRupiahLong(),
                        angsuran = obj["angsuran"]?.asOptionalRupiahLong(),
                        rpStroom = obj["rp_stroom"]?.asOptionalRupiahLong(),
                        info = obj["info"]?.asStringOrNull()?.trim().orEmpty()
                    )
                }
                ReceiptType.TAGIHAN -> {
                    val rawService = obj["layanan"]?.asStringOrNull()?.trim().orEmpty().ifEmpty { "TAGIHAN" }
                    val explicitCat = obj["kategori"]?.asStringOrNull()
                    val penalty = obj["denda"]?.asRupiahLong() ?: 0L
                    val rawDetails = (obj["details"] ?: obj["detail"]) as? JsonArray
                    val parsedDetails = rawDetails?.mapNotNull { elem ->
                        val rowObj = elem as? JsonObject ?: return@mapNotNull null
                        val label = (rowObj["label"] ?: rowObj["LABEL"])?.asStringOrNull()?.trim()?.uppercase().orEmpty()
                        val value = (rowObj["value"] ?: rowObj["VALUE"])?.asStringOrNull()?.trim()?.uppercase().orEmpty()
                        if (label.isEmpty() || value.isEmpty() || value == "-") null
                        else BillDetailRow(label.take(16), value.take(64))
                    }?.take(12).orEmpty().toMutableList()

                    var customerNo = (obj["no_pel"] ?: obj["id_pel"])?.asStringOrNull()?.trim().orEmpty()
                    val pkgRowIdx = parsedDetails.indexOfFirst { it.label == "PAKET" || it.label == "PRODUK" }
                    val pkgRowValue = parsedDetails.getOrNull(pkgRowIdx)?.value.orEmpty()
                    val categoryHaystack = listOf(pkgRowValue, rawService).filter { it.isNotBlank() }.joinToString(" ")
                    val category = BillProfiles.inferCategory(categoryHaystack, explicitCat)

                    var finalService = rawService
                    if (BillProfiles.isMobilePrepaid(category)) {
                        if (pkgRowIdx >= 0) {
                            val (cleanPkg, phoneFromPkg) = MobileProductHelper.extractPhoneAndCleanPackage(parsedDetails[pkgRowIdx].value)
                            if (phoneFromPkg.isNotEmpty() && customerNo.isBlank()) {
                                customerNo = phoneFromPkg
                            }
                            if (cleanPkg.isNotEmpty()) {
                                parsedDetails[pkgRowIdx] = parsedDetails[pkgRowIdx].copy(value = cleanPkg.uppercase().take(64))
                            }
                        } else {
                            val (cleanServicePkg, phoneFromService) = MobileProductHelper.extractPhoneAndCleanPackage(rawService)
                            val looksLikePackageName = MobileProductHelper.isLikelyMobileData(cleanServicePkg) ||
                                (cleanServicePkg.split(Regex("\\s+")).size >= 2 &&
                                    !MobileProductHelper.isGenericServiceLabel(cleanServicePkg))
                            if (looksLikePackageName) {
                                if (phoneFromService.isNotEmpty() && customerNo.isBlank()) {
                                    customerNo = phoneFromService
                                }
                                val provider = MobileProductHelper.detectProvider(cleanServicePkg, customerNo)
                                finalService = provider.ifEmpty { BillProfiles.get(category).shortName }
                                val pkgLabel = if (category == "PAKET_DATA") "PAKET" else "PRODUK"
                                if (parsedDetails.size < 12) {
                                    parsedDetails.add(0, BillDetailRow(pkgLabel, cleanServicePkg.uppercase().take(64)))
                                }
                            }
                        }

                        if (MobileProductHelper.isGenericServiceLabel(finalService)) {
                            val pkgText = parsedDetails.firstOrNull { it.label == "PAKET" || it.label == "PRODUK" }?.value.orEmpty()
                            val provider = MobileProductHelper.detectProvider(pkgText, customerNo)
                            if (provider.isNotEmpty()) {
                                finalService = provider
                            }
                        }
                    }

                    ReceiptRecord(
                        type = ReceiptType.TAGIHAN,
                        date = dateStr,
                        ref = refStr,
                        storeName = settings.storeName.ifBlank { "PYRO QUILL CELL" },
                        storeAddress = settings.storeAddress,
                        footer = settings.storeFooter.ifBlank { "TERIMA KASIH" },
                        amount = amount,
                        adminFee = adminFee,
                        note = noteStr,
                        templateIndex = settings.templateFor(ReceiptType.TAGIHAN),
                        serviceName = finalService,
                        billCategory = category,
                        customerNo = customerNo,
                        customerName = obj["nama"]?.asStringOrNull()?.trim().orEmpty(),
                        period = obj["periode"]?.asStringOrNull()?.trim().orEmpty(),
                        penalty = penalty,
                        details = parsedDetails
                    )
                }
            }.withRecalculatedTotal()

            return ParsedReceiptResult(
                detectedType = detectedType,
                confident = confident,
                record = record
            )
        }

        internal fun cleanMaskedAccount(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            if (!trimmed.contains('*') && !trimmed.contains('•')) return trimmed
            return trimmed
                .replace('•', '*')
                .filter { it.isDigit() || it == '*' }
        }

        private fun stripMarkdownFences(raw: String): String {
            var trimmed = raw.trim()
            if (trimmed.startsWith("```")) {
                val firstNewline = trimmed.indexOf('\n')
                if (firstNewline != -1) {
                    trimmed = trimmed.substring(firstNewline + 1)
                }
                if (trimmed.endsWith("```")) {
                    trimmed = trimmed.dropLast(3)
                }
            }
            return trimmed.trim()
        }

        private fun extractJsonObjectString(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
            val firstBrace = trimmed.indexOf('{')
            val lastBrace = trimmed.lastIndexOf('}')
            return if (firstBrace != -1 && lastBrace > firstBrace) {
                trimmed.substring(firstBrace, lastBrace + 1)
            } else {
                trimmed
            }
        }

        private fun currentTimestampStr(): String {
            val fmt = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
            return fmt.format(Date())
        }

        private fun JsonElement.asStringOrNull(): String? {
            if (this is JsonNull) return null
            return (this as? JsonPrimitive)?.content
        }

        private fun JsonElement.asBooleanOrNull(): Boolean? {
            val str = asStringOrNull()?.lowercase()?.trim() ?: return null
            return when (str) {
                "true", "1", "yes" -> true
                "false", "0", "no" -> false
                else -> null
            }
        }

        internal fun JsonElement.asRupiahLong(): Long? {
            if (this is JsonNull) return null
            val primitive = this as? JsonPrimitive ?: return null
            val raw = primitive.content.trim()
            if (raw.isEmpty()) return null
            if (!primitive.isString) {
                raw.toLongOrNull()?.let { return it }
                raw.toBigDecimalOrNull()?.let { return it.toLong() }
            }
            // Strip currency prefix and decimal fraction such as .0, .00, or ,00
            val stripped = raw
                .replace(Regex("(?i)(?:rp|idr)\\.?\\s*"), "")
                .replace(Regex("[.,]\\d{1,2}$"), "")
                .trim()
            val normalized = if (stripped.count { it.isDigit() } >= 2) {
                stripped
                    .replace(Regex("[Il|!i\\]\\[]"), "1")
                    .replace(Regex("/(?=\\d|[.,])"), "1")
                    .replace(Regex("[Oo]"), "0")
            } else {
                stripped
            }
            val digits = normalized.filter { it.isDigit() }
            return digits.toLongOrNull()
        }

        private fun JsonElement.asOptionalRupiahLong(): Long? {
            if (this is JsonNull) return null
            val raw = (this as? JsonPrimitive)?.content?.trim() ?: return null
            if (raw.isEmpty() || raw.equals("null", ignoreCase = true) || raw == "-") return null
            return asRupiahLong()
        }
    }
}
