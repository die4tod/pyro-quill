package com.pyroquill.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pyroquill.app.data.AdminFeeCalculator
import com.pyroquill.app.data.AdminFeeType
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillDetailRow
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.printer.BitmapReceiptRenderer
import com.pyroquill.app.printer.PrinterStatus
import com.pyroquill.app.printer.ReceiptEngine
import com.pyroquill.app.printer.ReceiptSegment
import com.pyroquill.app.printer.ReceiptTemplates
import com.pyroquill.app.ui.components.formatNumberInputUi
import com.pyroquill.app.ui.components.parseDigitsLong
import com.pyroquill.app.ui.components.receiptTypeLabel
import com.pyroquill.app.ui.theme.PyroColors
import com.pyroquill.app.ui.theme.ReceiptMonoFamily

private data class InlineEditTarget(
    val key: String,
    val label: String,
    val isNumeric: Boolean,
    val currentValue: String
)

@Composable
fun PreviewScreen(
    record: ReceiptRecord,
    settings: AppSettings,
    printerStatus: PrinterStatus,
    isPrinting: Boolean,
    onBack: () -> Unit,
    onSelectTemplate: (Int) -> Unit,
    onUpdateField: (String, String) -> Unit,
    onSaveFullEdit: (ReceiptRecord) -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit
) {
    val lines = remember(record, settings) {
        ReceiptTemplates.build(record, settings).lines
    }
    val logoBitmap = remember(settings.logoBase64, settings.logoWidthPercent) {
        BitmapReceiptRenderer.decodeLogoBitmap(settings.logoBase64, settings.logoWidthPercent)
    }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val receiptWidthDp = remember(textMeasurer, density) {
        val normalSample = "M".repeat(ReceiptEngine.WIDTH)
        val doubleSample = "M".repeat(ReceiptEngine.WIDTH / 2)
        val normalW = textMeasurer.measure(
            text = normalSample,
            style = TextStyle(
                fontFamily = ReceiptMonoFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal
            ),
            softWrap = false,
            maxLines = 1
        ).size.width
        val boldW = textMeasurer.measure(
            text = normalSample,
            style = TextStyle(
                fontFamily = ReceiptMonoFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            ),
            softWrap = false,
            maxLines = 1
        ).size.width
        val doubleW = textMeasurer.measure(
            text = doubleSample,
            style = TextStyle(
                fontFamily = ReceiptMonoFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            ),
            softWrap = false,
            maxLines = 1
        ).size.width
        with(density) { maxOf(normalW, boldW, doubleW).toDp() }
    }

    var inlineTarget by remember { mutableStateOf<InlineEditTarget?>(null) }
    var showFullEditDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background)
    ) {
        Surface(color = PyroColors.Surface, shadowElevation = 2.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Preview ${receiptTypeLabel(record.type)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Ketuk teks pada struk untuk edit cepat",
                            fontSize = 11.sp,
                            color = PyroColors.TextMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..5).forEach { idx ->
                        FilterChip(
                            selected = record.templateIndex == idx,
                            onClick = { onSelectTemplate(idx) },
                            label = { Text("Template $idx", fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val warningMessage = when {
                record.type == ReceiptType.PLN && record.token.length < 20 -> {
                    if (record.token.isEmpty()) {
                        "Token 20 digit belum terbaca — ketuk baris token untuk mengisi."
                    } else {
                        "Token baru terbaca ${record.token.length}/20 digit (kemungkinan terpotong/tertumpuk di struk sumber) — ketuk token untuk melengkapi."
                    }
                }
                record.type == ReceiptType.TAGIHAN && BillProfiles.isMobilePrepaid(record.billCategory) -> {
                    val digits = record.customerNo.filter { it.isDigit() }
                    if (digits.length in 1..9 && !record.customerNo.contains('*')) {
                        "Nomor HP baru ${digits.length} digit (kemungkinan terpotong di struk sumber) — ketuk ${record.customerNo} untuk melengkapi."
                    } else {
                        null
                    }
                }
                else -> null
            }

            if (warningMessage != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(containerColor = PyroColors.WarningBg),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = PyroColors.Warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = warningMessage,
                            fontSize = 12.sp,
                            color = PyroColors.TextMain,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap.asImageBitmap(),
                            contentDescription = "Logo Toko",
                            modifier = Modifier
                                .padding(bottom = 10.dp)
                                .width((240 * settings.logoWidthPercent.coerceIn(30, 100) / 100).dp),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Column(
                        modifier = Modifier.width(receiptWidthDp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        lines.forEach { line ->
                            if (line.isFeed) {
                                Spacer(modifier = Modifier.height((16 * line.feedLines).dp))
                            } else {
                                val displaySegments = if (line.centered) {
                                    line.segments.dropWhile { it.editKey == null && it.text.isBlank() }
                                } else {
                                    line.segments
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (line.centered) Arrangement.Center else Arrangement.Start,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    displaySegments.forEach { seg ->
                                        val editKey = seg.editKey
                                        val isEditable = editKey != null
                                        Text(
                                            text = seg.text,
                                            fontFamily = ReceiptMonoFamily,
                                            fontSize = if (line.doubleSize) 21.sp else 12.5.sp,
                                            lineHeight = if (line.doubleSize) 25.sp else 17.sp,
                                            fontWeight = if (line.bold) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isEditable) Color(0xFF9A4528) else Color(0xFF141824),
                                            textDecoration = if (isEditable) TextDecoration.Underline else TextDecoration.None,
                                            softWrap = false,
                                            modifier = if (editKey != null) {
                                                Modifier.clickable {
                                                    inlineTarget = InlineEditTarget(
                                                        key = editKey,
                                                        label = seg.editLabel ?: editKey,
                                                        isNumeric = seg.isNumeric,
                                                        currentValue = valueForEditKey(record, editKey)
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(color = PyroColors.Surface, shadowElevation = 6.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showFullEditDialog = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit", fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onShare,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bagikan", fontSize = 13.sp)
                }

                Button(
                    onClick = onPrint,
                    enabled = !isPrinting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isPrinting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Mencetak...", fontSize = 13.sp)
                    } else {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                settings.printerMac.isBlank() -> "Pilih Printer"
                                printerStatus == PrinterStatus.CONNECTED -> "Cetak"
                                else -> "Sambung & Cetak"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    inlineTarget?.let { target ->
        var textValue by remember(target) { mutableStateOf(target.currentValue) }
        AlertDialog(
            onDismissRequest = { inlineTarget = null },
            title = { Text("Edit ${target.label}", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { next ->
                        textValue = if (target.isNumeric) {
                            formatNumberInputUi(parseDigitsLong(next))
                        } else if (target.key == "token") {
                            ReceiptEngine.formatToken(next.filter { it.isDigit() }.take(20))
                        } else {
                            next
                        }
                    },
                    singleLine = target.key != "note" && target.key != "info",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (target.isNumeric || target.key == "token") {
                            KeyboardType.Number
                        } else {
                            KeyboardType.Text
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val toSave = if (target.isNumeric) {
                        parseDigitsLong(textValue).toString()
                    } else {
                        textValue
                    }
                    onUpdateField(target.key, toSave)
                    inlineTarget = null
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { inlineTarget = null }) { Text("Batal") }
            }
        )
    }

    if (showFullEditDialog) {
        FullEditReceiptDialog(
            record = record,
            settings = settings,
            onDismiss = { showFullEditDialog = false },
            onSave = { updated ->
                showFullEditDialog = false
                onSaveFullEdit(updated)
            }
        )
    }
}

private fun valueForEditKey(record: ReceiptRecord, key: String): String = when {
    key == "storeName" -> record.storeName
    key == "storeAddress" -> record.storeAddress
    key == "footer" -> record.footer
    key == "date" -> record.date
    key == "ref" -> record.ref
    key == "note" -> record.note
    key == "recipientBank" -> record.recipientBank
    key == "recipientAccount" -> record.recipientAccount
    key == "recipientName" -> record.recipientName
    key == "senderBank" -> record.senderBank
    key == "senderAccount" -> record.senderAccount
    key == "senderName" -> record.senderName
    key == "idPel" -> record.idPel
    key == "meterNo" -> record.meterNo
    key == "customerName" -> record.customerName
    key == "tarifDaya" -> record.tarifDaya
    key == "kwh" -> record.kwh
    key == "token" -> ReceiptEngine.formatToken(record.token)
    key == "info" -> record.info
    key == "serviceName" -> record.serviceName
    key == "customerNo" -> record.customerNo
    key == "period" -> record.period
    key == "amount" -> formatNumberInputUi(record.amount)
    key == "adminFee" -> formatNumberInputUi(record.adminFee)
    key == "penalty" -> formatNumberInputUi(record.penalty)
    key == "materai" -> record.materai?.let(::formatNumberInputUi).orEmpty()
    key == "ppn" -> record.ppn?.let(::formatNumberInputUi).orEmpty()
    key == "ppj" -> record.ppj?.let(::formatNumberInputUi).orEmpty()
    key == "angsuran" -> record.angsuran?.let(::formatNumberInputUi).orEmpty()
    key == "rpStroom" -> record.rpStroom?.let(::formatNumberInputUi).orEmpty()
    key.startsWith("detail.") -> {
        val idx = key.removePrefix("detail.").toIntOrNull()
        if (idx != null && idx in record.details.indices) record.details[idx].value else ""
    }
    else -> ""
}

@Composable
private fun FullEditReceiptDialog(
    record: ReceiptRecord,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (ReceiptRecord) -> Unit
) {
    var storeName by remember { mutableStateOf(record.storeName) }
    var date by remember { mutableStateOf(record.date) }
    var ref by remember { mutableStateOf(record.ref) }
    var amountText by remember { mutableStateOf(formatNumberInputUi(record.amount)) }
    var adminText by remember { mutableStateOf(formatNumberInputUi(record.adminFee)) }
    var note by remember { mutableStateOf(record.note) }

    // TRF
    var rName by remember { mutableStateOf(record.recipientName) }
    var rBank by remember { mutableStateOf(record.recipientBank) }
    var rNum by remember { mutableStateOf(record.recipientAccount) }
    var sName by remember { mutableStateOf(record.senderName) }
    var sBank by remember { mutableStateOf(record.senderBank) }
    var sNum by remember { mutableStateOf(record.senderAccount) }

    // PLN
    var idPel by remember { mutableStateOf(record.idPel) }
    var meterNo by remember { mutableStateOf(record.meterNo) }
    var customerName by remember { mutableStateOf(record.customerName) }
    var tarifDaya by remember { mutableStateOf(record.tarifDaya) }
    var kwh by remember { mutableStateOf(record.kwh) }
    var tokenText by remember { mutableStateOf(ReceiptEngine.formatToken(record.token)) }
    var info by remember { mutableStateOf(record.info) }

    // TAGIHAN
    var serviceName by remember { mutableStateOf(record.serviceName) }
    var customerNo by remember { mutableStateOf(record.customerNo) }
    var period by remember { mutableStateOf(record.period) }
    var penaltyText by remember { mutableStateOf(formatNumberInputUi(record.penalty)) }
    val detailRows = remember { mutableStateListOf<BillDetailRow>().apply { addAll(record.details) } }

    var showSenderPicker by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(20.dp),
            color = PyroColors.Surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Edit Data Struk", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onDismiss) { Text("Tutup") }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("Nama Toko") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Tanggal & Waktu") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ref,
                        onValueChange = { ref = it },
                        label = { Text("No. Referensi / SN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    when (record.type) {
                        ReceiptType.TRF -> {
                            OutlinedTextField(
                                value = rName,
                                onValueChange = { rName = it },
                                label = { Text("Nama Penerima") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = rBank,
                                onValueChange = { rBank = it },
                                label = { Text("Bank / E-Wallet Tujuan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = rNum,
                                onValueChange = { rNum = it },
                                label = { Text("Nomor Rekening / Tujuan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (settings.showSender) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Data Pengirim", style = MaterialTheme.typography.labelMedium)
                                    if (settings.savedSenders.isNotEmpty()) {
                                        TextButton(onClick = { showSenderPicker = true }) {
                                            Text("Pilih Profil Pengirim")
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = sName,
                                    onValueChange = { sName = it },
                                    label = { Text("Nama Pengirim") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = sBank,
                                    onValueChange = { sBank = it },
                                    label = { Text("Bank Pengirim") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = sNum,
                                    onValueChange = { sNum = it },
                                    label = { Text("Rekening Pengirim") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        ReceiptType.PLN -> {
                            OutlinedTextField(
                                value = tokenText,
                                onValueChange = {
                                    tokenText = ReceiptEngine.formatToken(it.filter { c -> c.isDigit() }.take(20))
                                },
                                label = { Text("Token (20 Digit)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customerName,
                                onValueChange = { customerName = it },
                                label = { Text("Nama Pelanggan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = meterNo,
                                onValueChange = { meterNo = it },
                                label = { Text("No. Meter") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = idPel,
                                onValueChange = { idPel = it },
                                label = { Text("IDPEL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = tarifDaya,
                                    onValueChange = { tarifDaya = it },
                                    label = { Text("Tarif / Daya") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = kwh,
                                    onValueChange = { kwh = it },
                                    label = { Text("Jml kWh") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = info,
                                onValueChange = { info = it },
                                label = { Text("Info PLN (Opsional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ReceiptType.TAGIHAN -> {
                            val isMobilePrepaid = BillProfiles.isMobilePrepaid(record.billCategory)
                            OutlinedTextField(
                                value = serviceName,
                                onValueChange = { serviceName = it },
                                label = {
                                    Text(
                                        if (isMobilePrepaid) "Provider / Operator (Telkomsel, Indosat, XL, dll)"
                                        else "Jenis Layanan (PDAM, BPJS, dll)"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customerNo,
                                onValueChange = { customerNo = it },
                                label = { Text(if (isMobilePrepaid) "Nomor HP Tujuan" else "Nomor Pelanggan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customerName,
                                onValueChange = { customerName = it },
                                label = { Text(if (isMobilePrepaid) "Nama Pelanggan (Opsional)" else "Nama Pelanggan") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = period,
                                onValueChange = { period = it },
                                label = { Text(if (isMobilePrepaid) "Masa Aktif (Opsional)" else "Periode") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = penaltyText,
                                onValueChange = { penaltyText = formatNumberInputUi(parseDigitsLong(it)) },
                                label = { Text("Denda (Rp)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Detail Tambahan", style = MaterialTheme.typography.labelMedium)
                                if (detailRows.size < 12) {
                                    TextButton(onClick = { detailRows.add(BillDetailRow("INFO", "")) }) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Tambah Baris")
                                    }
                                }
                            }
                            detailRows.forEachIndexed { idx, row ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = row.label,
                                        onValueChange = { detailRows[idx] = row.copy(label = it) },
                                        label = { Text("Label") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.42f)
                                    )
                                    OutlinedTextField(
                                        value = row.value,
                                        onValueChange = { detailRows[idx] = row.copy(value = it) },
                                        label = { Text("Nilai") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.58f)
                                    )
                                    IconButton(onClick = { detailRows.removeAt(idx) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = PyroColors.Danger)
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { next ->
                            val amt = parseDigitsLong(next)
                            amountText = formatNumberInputUi(amt)
                            if (settings.adminFeeType == AdminFeeType.TIERED) {
                                adminText = formatNumberInputUi(AdminFeeCalculator.calculate(amt, settings))
                            }
                        },
                        label = { Text("Nominal (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (settings.showAdminFee) {
                        OutlinedTextField(
                            value = adminText,
                            onValueChange = { adminText = formatNumberInputUi(parseDigitsLong(it)) },
                            enabled = settings.adminFeeType != AdminFeeType.TIERED,
                            label = {
                                Text(
                                    if (settings.adminFeeType == AdminFeeType.TIERED) "Biaya Admin (Otomatis Bertingkat)"
                                    else "Biaya Admin (Rp)"
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Catatan (Opsional)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))
                }

                Button(
                    onClick = {
                        val amt = parseDigitsLong(amountText)
                        val adm = if (settings.adminFeeType == AdminFeeType.TIERED) {
                            AdminFeeCalculator.calculate(amt, settings)
                        } else {
                            parseDigitsLong(adminText)
                        }
                        val updated = when (record.type) {
                            ReceiptType.TRF -> record.copy(
                                storeName = storeName.uppercase(),
                                date = date.uppercase(),
                                ref = ref.uppercase(),
                                recipientName = rName.uppercase(),
                                recipientBank = rBank.uppercase(),
                                recipientAccount = rNum.uppercase(),
                                senderName = sName.uppercase(),
                                senderBank = sBank.uppercase(),
                                senderAccount = sNum.uppercase(),
                                amount = amt,
                                adminFee = adm,
                                note = note.uppercase()
                            )
                            ReceiptType.PLN -> record.copy(
                                storeName = storeName.uppercase(),
                                date = date.uppercase(),
                                ref = ref.uppercase(),
                                token = tokenText.filter { it.isDigit() }.take(20),
                                customerName = customerName.uppercase(),
                                meterNo = meterNo.uppercase(),
                                idPel = idPel.uppercase(),
                                tarifDaya = tarifDaya.uppercase(),
                                kwh = kwh.uppercase(),
                                info = info.uppercase(),
                                amount = amt,
                                adminFee = adm,
                                note = note.uppercase()
                            )
                            ReceiptType.TAGIHAN -> record.copy(
                                storeName = storeName.uppercase(),
                                date = date.uppercase(),
                                ref = ref.uppercase(),
                                serviceName = serviceName.uppercase(),
                                billCategory = BillProfiles.inferCategory(serviceName, record.billCategory),
                                customerNo = customerNo.uppercase(),
                                customerName = customerName.uppercase(),
                                period = period.uppercase(),
                                penalty = parseDigitsLong(penaltyText),
                                details = detailRows
                                    .filter { it.label.isNotBlank() && it.value.isNotBlank() }
                                    .map { BillDetailRow(it.label.trim().uppercase(), it.value.trim().uppercase()) },
                                amount = amt,
                                adminFee = adm,
                                note = note.uppercase()
                            )
                        }
                        onSave(updated)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Simpan Perubahan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showSenderPicker) {
        AlertDialog(
            onDismissRequest = { showSenderPicker = false },
            title = { Text("Pilih Pengirim", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                sName = ""; sBank = ""; sNum = ""
                                showSenderPicker = false
                            },
                        colors = CardDefaults.cardColors(containerColor = PyroColors.Background)
                    ) {
                        Text("-- Tanpa Pengirim --", modifier = Modifier.padding(12.dp))
                    }
                    settings.savedSenders.forEach { sender ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, PyroColors.Border, RoundedCornerShape(10.dp))
                                .clickable {
                                    sName = sender.name
                                    sBank = sender.bank
                                    sNum = sender.accountNumber
                                    showSenderPicker = false
                                },
                            colors = CardDefaults.cardColors(containerColor = PyroColors.Surface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(sender.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${sender.bank} - ${sender.accountNumber}", fontSize = 12.sp, color = PyroColors.TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSenderPicker = false }) { Text("Batal") }
            }
        )
    }
}
