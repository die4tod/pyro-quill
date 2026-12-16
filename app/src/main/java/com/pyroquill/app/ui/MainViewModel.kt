package com.pyroquill.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AppRepository
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.data.ThemeMode
import com.pyroquill.app.ocr.DeepSeekReceiptParser
import com.pyroquill.app.ocr.MlKitOcrEngine
import com.pyroquill.app.ocr.ParsedReceiptResult
import com.pyroquill.app.ocr.ScanMode
import com.pyroquill.app.printer.BitmapReceiptRenderer
import com.pyroquill.app.printer.BluetoothPrinterManager
import com.pyroquill.app.printer.PairedPrinterDevice
import com.pyroquill.app.printer.PrinterStatus
import com.pyroquill.app.printer.ReceiptTemplates
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab {
    HOME,
    HISTORY,
    PRINTER,
    SETTINGS
}

data class ScanLoadingState(
    val active: Boolean = false,
    val title: String = "",
    val description: String = ""
)

data class AutoConfirmDialogState(
    val ocrText: String,
    val result: ParsedReceiptResult? = null,
    val showTypePicker: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppRepository(application)
    private val ocrEngine = MlKitOcrEngine(application)
    private val aiParser = DeepSeekReceiptParser()
    val printerManager = BluetoothPrinterManager(application)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<ReceiptRecord>>(emptyList())
    val history: StateFlow<List<ReceiptRecord>> = _history.asStateFlow()

    private val _currentTab = MutableStateFlow(AppTab.HOME)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _editingReceipt = MutableStateFlow<ReceiptRecord?>(null)
    val editingReceipt: StateFlow<ReceiptRecord?> = _editingReceipt.asStateFlow()

    private val _isInitialLoading = MutableStateFlow(true)
    val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

    private val _loadingState = MutableStateFlow(ScanLoadingState())
    val loadingState: StateFlow<ScanLoadingState> = _loadingState.asStateFlow()

    private val _autoConfirmState = MutableStateFlow<AutoConfirmDialogState?>(null)
    val autoConfirmState: StateFlow<AutoConfirmDialogState?> = _autoConfirmState.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<PairedPrinterDevice>>(emptyList())
    val pairedDevices: StateFlow<List<PairedPrinterDevice>> = _pairedDevices.asStateFlow()

    val printerStatus: StateFlow<PrinterStatus> = printerManager.status

    private val _isPrinting = MutableStateFlow(false)
    val isPrinting: StateFlow<Boolean> = _isPrinting.asStateFlow()

    private val _testingConnection = MutableStateFlow(false)
    val testingConnection: StateFlow<Boolean> = _testingConnection.asStateFlow()

    private val _testConnectionResult = MutableStateFlow<String?>(null)
    val testConnectionResult: StateFlow<String?> = _testConnectionResult.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val loadedSettings = repository.loadSettings()
            val loadedHistory = repository.loadHistory()
            _settings.value = loadedSettings
            _history.value = loadedHistory
            val remaining = 450L - (System.currentTimeMillis() - startMs)
            if (remaining > 0) delay(remaining)
            _isInitialLoading.value = false

            if (loadedSettings.printerMac.isNotBlank() &&
                printerManager.hasRequiredPermissions() &&
                printerManager.isBluetoothEnabled()
            ) {
                printerManager.connect(loadedSettings.printerMac)
            }
            if (printerManager.hasRequiredPermissions() && printerManager.isBluetoothEnabled()) {
                refreshPairedDevices(silent = true)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _editingReceipt.value = null
        _currentTab.value = tab
        if (tab == AppTab.PRINTER) {
            refreshPairedDevices(silent = true)
        }
    }

    fun closePreview() {
        _editingReceipt.value = null
    }

    fun openReceiptInPreview(record: ReceiptRecord) {
        val currentSettings = _settings.value
        val applied = applyStoreDefaults(record, currentSettings)
        _editingReceipt.value = applied
    }

    fun createManualReceipt(type: ReceiptType) {
        val s = _settings.value
        val now = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val defaultSender = if (s.showSender && s.defaultSenderIndex in s.savedSenders.indices) {
            s.savedSenders[s.defaultSenderIndex]
        } else null

        val blank = ReceiptRecord(
            type = type,
            date = now,
            ref = "REF${System.currentTimeMillis().toString().takeLast(6)}",
            storeName = s.storeName.ifBlank { "PYRO QUILL CELL" },
            storeAddress = s.storeAddress,
            footer = s.storeFooter.ifBlank { "TERIMA KASIH" },
            adminFee = AdminFeeCalculator.calculate(0L, s),
            templateIndex = s.templateFor(type),
            recipientBank = if (type == ReceiptType.TRF) "BCA" else "",
            senderName = defaultSender?.name.orEmpty(),
            senderBank = defaultSender?.bank.orEmpty(),
            senderAccount = defaultSender?.accountNumber.orEmpty(),
            serviceName = if (type == ReceiptType.TAGIHAN) "PDAM" else "",
            billCategory = if (type == ReceiptType.TAGIHAN) "PDAM" else "LAINNYA"
        ).withRecalculatedTotal()

        _editingReceipt.value = blank
    }

    fun processImageUri(uri: Uri, mode: ScanMode) {
        val currentSettings = _settings.value
        if (currentSettings.apiKey.isBlank()) {
            emitMessage("API Key DeepSeek belum diisi. Masukkan API Key di Pengaturan.")
            selectTab(AppTab.SETTINGS)
            return
        }

        viewModelScope.launch {
            _loadingState.value = ScanLoadingState(
                active = true,
                title = "Membaca Gambar...",
                description = "Mengekstrak teks struk dengan OCR lokal"
            )

            val ocrRes = ocrEngine.extractText(uri)
            val ocrText = ocrRes.getOrElse { err ->
                _loadingState.value = ScanLoadingState()
                emitMessage("Gagal membaca gambar: ${err.message ?: "Error tidak diketahui"}")
                return@launch
            }

            if (ocrText.isBlank()) {
                _loadingState.value = ScanLoadingState()
                emitMessage("Tidak ada teks yang terbaca pada gambar.")
                return@launch
            }

            _loadingState.value = ScanLoadingState(
                active = true,
                title = if (mode == ScanMode.AUTO) "Mendeteksi Jenis Struk..." else "Menganalisa Struk...",
                description = "Memproses data transaksi dengan DeepSeek AI"
            )

            val aiRes = aiParser.parseOcrText(ocrText, mode, currentSettings)
            _loadingState.value = ScanLoadingState()

            aiRes.onSuccess { parsed ->
                if (mode == ScanMode.AUTO) {
                    _autoConfirmState.value = AutoConfirmDialogState(
                        ocrText = ocrText,
                        result = parsed,
                        showTypePicker = !parsed.confident
                    )
                } else {
                    saveAndOpenPreview(parsed.record)
                }
            }.onFailure { err ->
                if (mode == ScanMode.AUTO) {
                    _autoConfirmState.value = AutoConfirmDialogState(
                        ocrText = ocrText,
                        result = null,
                        showTypePicker = true
                    )
                    emitMessage(err.message ?: "AI ragu mendeteksi struk, pilih jenis manual.")
                } else {
                    emitMessage(err.message ?: "Gagal menganalisa struk dengan AI.")
                }
            }
        }
    }

    fun showAutoTypePicker() {
        val current = _autoConfirmState.value ?: return
        _autoConfirmState.value = current.copy(showTypePicker = true)
    }

    fun showAutoConfirmCard() {
        val current = _autoConfirmState.value ?: return
        if (current.result != null) {
            _autoConfirmState.value = current.copy(showTypePicker = false)
        } else {
            _autoConfirmState.value = null
        }
    }

    fun dismissAutoDialog() {
        _autoConfirmState.value = null
    }

    fun confirmAutoResult() {
        val current = _autoConfirmState.value ?: return
        val result = current.result ?: return
        _autoConfirmState.value = null
        viewModelScope.launch {
            saveAndOpenPreview(result.record)
        }
    }

    fun chooseAutoType(type: ReceiptType) {
        val current = _autoConfirmState.value ?: return
        val existing = current.result
        if (existing != null && existing.detectedType == type) {
            _autoConfirmState.value = null
            viewModelScope.launch {
                saveAndOpenPreview(existing.record)
            }
            return
        }

        val currentSettings = _settings.value
        _autoConfirmState.value = null
        viewModelScope.launch {
            _loadingState.value = ScanLoadingState(
                active = true,
                title = "Memproses Ulang...",
                description = "Membaca ulang sebagai ${com.pyroquill.app.ui.components.receiptTypeLabel(type)}"
            )
            val res = aiParser.parseOcrText(
                ocrText = current.ocrText,
                mode = ScanMode.fromReceiptType(type),
                settings = currentSettings
            )
            _loadingState.value = ScanLoadingState()
            res.onSuccess { parsed ->
                saveAndOpenPreview(parsed.record)
            }.onFailure { err ->
                emitMessage(err.message ?: "Gagal memproses ulang struk.")
            }
        }
    }

    private suspend fun saveAndOpenPreview(record: ReceiptRecord) {
        val withDefaults = applyStoreDefaults(record, _settings.value)
        val updated = repository.upsertHistory(withDefaults)
        _history.value = updated
        _editingReceipt.value = withDefaults
    }

    private fun applyStoreDefaults(record: ReceiptRecord, s: AppSettings): ReceiptRecord {
        return record.copy(
            storeName = record.storeName.ifBlank { s.storeName.ifBlank { "PYRO QUILL CELL" } },
            storeAddress = record.storeAddress.ifBlank { s.storeAddress },
            footer = record.footer.ifBlank { s.storeFooter.ifBlank { "TERIMA KASIH" } },
            templateIndex = record.templateIndex.coerceIn(1, 5)
        ).withRecalculatedTotal()
    }

    fun selectTemplate(index: Int) {
        val current = _editingReceipt.value ?: return
        val clamped = index.coerceIn(1, 5)
        val updatedRecord = current.copy(templateIndex = clamped)
        _editingReceipt.value = updatedRecord
        viewModelScope.launch {
            val updatedSettings = _settings.value.withTemplate(current.type, clamped)
            _settings.value = updatedSettings
            repository.saveSettings(updatedSettings)
            _history.value = repository.upsertHistory(updatedRecord)
        }
    }

    fun updateSingleField(key: String, value: String) {
        val current = _editingReceipt.value ?: return
        val s = _settings.value
        val cleanUpper = value.uppercase()

        val updated = when {
            key == "storeName" -> current.copy(storeName = cleanUpper)
            key == "storeAddress" -> current.copy(storeAddress = cleanUpper)
            key == "footer" -> current.copy(footer = cleanUpper)
            key == "date" -> current.copy(date = cleanUpper)
            key == "ref" -> current.copy(ref = cleanUpper)
            key == "note" -> current.copy(note = cleanUpper)
            key == "recipientBank" -> current.copy(recipientBank = cleanUpper)
            key == "recipientAccount" -> current.copy(recipientAccount = cleanUpper)
            key == "recipientName" -> current.copy(recipientName = cleanUpper)
            key == "senderBank" -> current.copy(senderBank = cleanUpper)
            key == "senderAccount" -> current.copy(senderAccount = cleanUpper)
            key == "senderName" -> current.copy(senderName = cleanUpper)
            key == "idPel" -> current.copy(idPel = cleanUpper)
            key == "meterNo" -> current.copy(meterNo = cleanUpper)
            key == "customerName" -> current.copy(customerName = cleanUpper)
            key == "tarifDaya" -> current.copy(tarifDaya = cleanUpper)
            key == "kwh" -> current.copy(kwh = cleanUpper)
            key == "token" -> current.copy(token = value.filter { it.isDigit() }.take(20))
            key == "info" -> current.copy(info = cleanUpper)
            key == "serviceName" -> current.copy(
                serviceName = cleanUpper,
                billCategory = BillProfiles.inferCategory(cleanUpper, current.billCategory)
            )
            key == "customerNo" -> current.copy(customerNo = cleanUpper)
            key == "period" -> current.copy(period = cleanUpper)
            key == "amount" -> {
                val amt = value.filter { it.isDigit() }.toLongOrNull() ?: 0L
                val newAdm = if (s.adminFeeType == com.pyroquill.app.data.AdminFeeType.TIERED) {
                    AdminFeeCalculator.calculate(amt, s)
                } else {
                    current.adminFee
                }
                current.copy(amount = amt, adminFee = newAdm)
            }
            key == "adminFee" -> {
                val adm = value.filter { it.isDigit() }.toLongOrNull() ?: 0L
                current.copy(adminFee = adm)
            }
            key == "penalty" -> {
                val pen = value.filter { it.isDigit() }.toLongOrNull() ?: 0L
                current.copy(penalty = pen)
            }
            key == "materai" -> current.copy(materai = value.filter { it.isDigit() }.toLongOrNull())
            key == "ppn" -> current.copy(ppn = value.filter { it.isDigit() }.toLongOrNull())
            key == "ppj" -> current.copy(ppj = value.filter { it.isDigit() }.toLongOrNull())
            key == "angsuran" -> current.copy(angsuran = value.filter { it.isDigit() }.toLongOrNull())
            key == "rpStroom" -> current.copy(rpStroom = value.filter { it.isDigit() }.toLongOrNull())
            key.startsWith("detail.") -> {
                val idx = key.removePrefix("detail.").toIntOrNull()
                if (idx != null && idx in current.details.indices) {
                    val mutable = current.details.toMutableList()
                    mutable[idx] = mutable[idx].copy(value = cleanUpper.take(48))
                    current.copy(details = mutable)
                } else current
            }
            else -> current
        }.withRecalculatedTotal()

        saveEditedReceipt(updated)
    }

    fun saveEditedReceipt(updated: ReceiptRecord) {
        val recalculated = updated.withRecalculatedTotal()
        _editingReceipt.value = recalculated
        viewModelScope.launch {
            _history.value = repository.upsertHistory(recalculated)
        }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            _history.value = repository.deleteHistory(id)
            emitMessage("Riwayat dihapus")
        }
    }

    fun shareCurrentReceipt() {
        val record = _editingReceipt.value ?: return
        val s = _settings.value
        val app = getApplication<Application>()
        viewModelScope.launch {
            val lines = ReceiptTemplates.build(record, s).lines
            val uri = BitmapReceiptRenderer.renderReceiptToFileUri(
                context = app,
                receiptId = record.id,
                lines = lines,
                logoBase64 = s.logoBase64,
                logoWidthPercent = s.logoWidthPercent
            )
            if (uri == null) {
                emitMessage("Gagal membuat gambar struk")
                return@launch
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan Struk").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(chooser)
        }
    }

    fun printCurrentReceipt() {
        val record = _editingReceipt.value ?: return
        val s = _settings.value
        if (s.printerMac.isBlank()) {
            emitMessage("Pilih printer Bluetooth terlebih dahulu")
            selectTab(AppTab.PRINTER)
            return
        }
        if (!printerManager.hasRequiredPermissions()) {
            emitMessage("Izin Bluetooth diperlukan. Silakan izinkan di menu Printer.")
            selectTab(AppTab.PRINTER)
            return
        }
        if (!printerManager.isBluetoothEnabled()) {
            emitMessage("Bluetooth mati. Silakan aktifkan Bluetooth terlebih dahulu.")
            return
        }

        viewModelScope.launch {
            _isPrinting.value = true
            val commands = ReceiptTemplates.build(record, s).toPrintCommands()
            val logoBmp = BitmapReceiptRenderer.decodeLogoBitmap(s.logoBase64, s.logoWidthPercent)
            val result = printerManager.printCommands(
                commands = commands,
                logoBitmap = logoBmp,
                macToReconnect = s.printerMac
            )
            logoBmp?.recycle()
            _isPrinting.value = false

            result.onSuccess {
                _history.value = repository.upsertHistory(record.withRecalculatedTotal())
                emitMessage("Struk berhasil dicetak!")
            }.onFailure { err ->
                emitMessage("Gagal mencetak: ${err.message ?: "Periksa koneksi printer"}")
            }
        }
    }

    fun refreshPairedDevices(silent: Boolean = false) {
        val res = printerManager.getPairedDevices()
        res.onSuccess { list ->
            _pairedDevices.value = list
        }.onFailure { err ->
            _pairedDevices.value = emptyList()
            if (!silent) emitMessage(err.message ?: "Gagal membaca daftar printer")
        }
    }

    fun connectPrinter(device: PairedPrinterDevice) {
        viewModelScope.launch {
            val updatedSettings = _settings.value.copy(
                printerMac = device.mac,
                printerName = device.name
            )
            _settings.value = updatedSettings
            repository.saveSettings(updatedSettings)

            val res = printerManager.connect(device.mac)
            res.onSuccess {
                emitMessage("Terhubung ke ${device.name}")
            }.onFailure { err ->
                emitMessage("Gagal terhubung: ${err.message ?: "Pastikan printer menyala"}")
            }
        }
    }

    fun reconnectSavedPrinter() {
        val mac = _settings.value.printerMac
        if (mac.isBlank()) {
            selectTab(AppTab.PRINTER)
            return
        }
        viewModelScope.launch {
            printerManager.connect(mac).onSuccess {
                emitMessage("Printer terhubung")
            }.onFailure { err ->
                emitMessage("Gagal menyambung: ${err.message ?: "Pastikan printer menyala"}")
            }
        }
    }

    fun forgetPrinter() {
        viewModelScope.launch {
            printerManager.disconnect()
            val updated = _settings.value.copy(printerMac = "", printerName = "")
            _settings.value = updated
            repository.saveSettings(updated)
            emitMessage("Printer dihapus")
        }
    }

    fun testPrint() {
        val mac = _settings.value.printerMac
        viewModelScope.launch {
            if (mac.isNotBlank() && !printerManager.isConnectedTo(mac)) {
                val conn = printerManager.connect(mac)
                if (conn.isFailure) {
                    emitMessage("Gagal terhubung ke printer: ${conn.exceptionOrNull()?.message}")
                    return@launch
                }
            }
            printerManager.testPrint().onSuccess {
                emitMessage("Test print dikirim ke printer")
            }.onFailure { err ->
                emitMessage("Test print gagal: ${err.message}")
            }
        }
    }

    fun saveSettings(updated: AppSettings) {
        viewModelScope.launch {
            _settings.value = updated
            repository.saveSettings(updated)
            emitMessage("Pengaturan disimpan")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        val updated = _settings.value.copy(themeMode = mode)
        _settings.value = updated
        viewModelScope.launch {
            repository.saveSettings(updated)
        }
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun testApiConnection(candidate: AppSettings) {
        viewModelScope.launch {
            _testingConnection.value = true
            _testConnectionResult.value = null
            val res = aiParser.testConnection(candidate)
            _testingConnection.value = false
            _testConnectionResult.value = res.fold(
                onSuccess = { it },
                onFailure = { "Gagal: ${it.message ?: "Tidak dapat terhubung"}" }
            )
        }
    }

    fun clearTestConnectionResult() {
        _testConnectionResult.value = null
    }

    fun updateLogoFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val base64 = BitmapReceiptRenderer.encodeImageUriToLogoBase64(app, uri)
            if (base64 == null) {
                emitMessage("Gagal memuat gambar logo")
                return@launch
            }
            val updated = _settings.value.copy(logoBase64 = base64)
            _settings.value = updated
            repository.saveSettings(updated)
            emitMessage("Logo toko diperbarui")
        }
    }

    fun removeLogo() {
        viewModelScope.launch {
            val updated = _settings.value.copy(logoBase64 = null)
            _settings.value = updated
            repository.saveSettings(updated)
            emitMessage("Logo dihapus")
        }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }
}
