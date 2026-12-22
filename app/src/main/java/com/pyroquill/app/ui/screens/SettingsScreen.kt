package com.pyroquill.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pyroquill.app.data.AdminFeeType
import com.pyroquill.app.data.AdminRule
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.ParseMode
import com.pyroquill.app.data.SenderProfile
import com.pyroquill.app.data.ThemeMode
import com.pyroquill.app.printer.BitmapReceiptRenderer
import com.pyroquill.app.ui.components.formatNumberInputUi
import com.pyroquill.app.ui.components.formatRupiahUi
import com.pyroquill.app.ui.components.parseDigitsLong
import com.pyroquill.app.ui.theme.PyroColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    testingConnection: Boolean,
    testConnectionResult: String?,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectParseMode: (ParseMode) -> Unit,
    onSaveSettings: (AppSettings) -> Unit,
    onTestApiConnection: (AppSettings) -> Unit,
    onClearTestResult: () -> Unit,
    onPickLogo: () -> Unit,
    onRemoveLogo: () -> Unit
) {
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var apiBaseUrl by remember(settings.apiBaseUrl) { mutableStateOf(settings.apiBaseUrl) }
    var apiModel by remember(settings.apiModel) { mutableStateOf(settings.apiModel) }
    var showApiKey by remember { mutableStateOf(false) }

    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var storeAddress by remember(settings.storeAddress) { mutableStateOf(settings.storeAddress) }
    var storeFooter by remember(settings.storeFooter) { mutableStateOf(settings.storeFooter) }
    var storeFontLarge by remember(settings.storeFontLarge) { mutableStateOf(settings.storeFontLarge) }
    var logoWidthPercent by remember(settings.logoWidthPercent) { mutableIntStateOf(settings.logoWidthPercent) }

    var showAdminFee by remember(settings.showAdminFee) { mutableStateOf(settings.showAdminFee) }
    var adminFeeType by remember(settings.adminFeeType) { mutableStateOf(settings.adminFeeType) }
    var fixedAdminText by remember(settings.fixedAdminFee) { mutableStateOf(formatNumberInputUi(settings.fixedAdminFee)) }
    val tieredRules = remember(settings.tieredRules) {
        mutableStateListOf<AdminRule>().apply { addAll(settings.tieredRules) }
    }

    var showSender by remember(settings.showSender) { mutableStateOf(settings.showSender) }
    val savedSenders = remember(settings.savedSenders) {
        mutableStateListOf<SenderProfile>().apply { addAll(settings.savedSenders) }
    }
    var defaultSenderIndex by remember(settings.defaultSenderIndex) { mutableIntStateOf(settings.defaultSenderIndex) }
    var cutRefLast8 by remember(settings.cutRefLast8) { mutableStateOf(settings.cutRefLast8) }

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showAddSenderDialog by remember { mutableStateOf(false) }

    val logoBitmap = remember(settings.logoBase64) {
        BitmapReceiptRenderer.decodeLogoBitmap(settings.logoBase64, 100)
    }

    fun buildDraft(): AppSettings = settings.copy(
        apiKey = apiKey.trim(),
        apiBaseUrl = apiBaseUrl.trim().ifEmpty { "https://api.deepseek.com" },
        apiModel = apiModel.trim().ifEmpty { "deepseek-chat" },
        parseMode = settings.parseMode,
        storeName = storeName.trim().ifEmpty { "PYRO QUILL CELL" },
        storeAddress = storeAddress.trim(),
        storeFooter = storeFooter.trim().ifEmpty { "TERIMA KASIH" },
        storeFontLarge = storeFontLarge,
        logoWidthPercent = logoWidthPercent.coerceIn(30, 100),
        showAdminFee = showAdminFee,
        adminFeeType = adminFeeType,
        fixedAdminFee = parseDigitsLong(fixedAdminText),
        tieredRules = tieredRules.toList(),
        showSender = showSender,
        savedSenders = savedSenders.toList(),
        defaultSenderIndex = defaultSenderIndex,
        cutRefLast8 = cutRefLast8
    )

    LaunchedEffect(apiKey, apiBaseUrl, apiModel) {
        if (testConnectionResult != null) onClearTestResult()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Pengaturan", style = MaterialTheme.typography.titleLarge)
        }

        item {
            SettingsCard(title = "Tampilan (Tema)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                        label = { Text("Sistem", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                        label = { Text("Terang", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onSelectThemeMode(ThemeMode.DARK) },
                        label = { Text("Gelap", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Pilih mode Terang, Gelap, atau ikuti pengaturan sistem HP.",
                    fontSize = 11.sp,
                    color = PyroColors.TextMuted
                )
            }
        }

        // Section 1: Parse Mode & DeepSeek API
        item {
            SettingsCard(title = "Mode Parsing & AI") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = settings.parseMode == ParseMode.HYBRID,
                        onClick = { onSelectParseMode(ParseMode.HYBRID) },
                        label = { Text("Hybrid", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.parseMode == ParseMode.OFFLINE,
                        onClick = { onSelectParseMode(ParseMode.OFFLINE) },
                        label = { Text("Offline", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = settings.parseMode == ParseMode.AI_ONLY,
                        onClick = { onSelectParseMode(ParseMode.AI_ONLY) },
                        label = { Text("AI Saja", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = when (settings.parseMode) {
                        ParseMode.HYBRID -> "Pakai DeepSeek AI bila API Key terisi & online; otomatis beralih ke parser Offline bila offline atau API gagal."
                        ParseMode.OFFLINE -> "100% offline di perangkat (ML Kit + parser lokal). Instan, gratis, dan tanpa API Key."
                        ParseMode.AI_ONLY -> "Selalu menggunakan DeepSeek AI. Membutuhkan API Key dan koneksi internet."
                    },
                    fontSize = 11.sp,
                    color = PyroColors.TextMuted
                )

                if (settings.parseMode != ParseMode.OFFLINE) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("DeepSeek API Key") },
                        placeholder = { Text("sk-...") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Tampilkan/Sembunyikan"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiBaseUrl,
                        onValueChange = { apiBaseUrl = it },
                        label = { Text("Base URL API") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiModel,
                        onValueChange = { apiModel = it },
                        label = { Text("Model AI") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Teks dibaca di perangkat (ML Kit), lalu diparsing langsung ke DeepSeek menggunakan API Key Anda.",
                        fontSize = 11.sp,
                        color = PyroColors.TextMuted
                    )
                    OutlinedButton(
                        onClick = { onTestApiConnection(buildDraft()) },
                        enabled = !testingConnection,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (testingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Menguji Koneksi...")
                        } else {
                            Text("Test Koneksi API")
                        }
                    }
                    if (!testConnectionResult.isNullOrBlank()) {
                        val isOk = testConnectionResult.startsWith("Koneksi berhasil")
                        Text(
                            text = testConnectionResult,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOk) PyroColors.Success else PyroColors.Danger
                        )
                    }
                }
            }
        }

        // Section 2: Store & Logo
        item {
            SettingsCard(title = "Profil Toko & Logo Struk") {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Nama Toko") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Ukuran Font Nama Toko Besar", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Cetak nama toko dengan ukuran 2x", fontSize = 11.sp, color = PyroColors.TextMuted)
                    }
                    Switch(checked = storeFontLarge, onCheckedChange = { storeFontLarge = it })
                }
                OutlinedTextField(
                    value = storeAddress,
                    onValueChange = { storeAddress = it },
                    label = { Text("Alamat Toko (Opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = storeFooter,
                    onValueChange = { storeFooter = it },
                    label = { Text("Footer Struk") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .border(1.dp, PyroColors.Border, RoundedCornerShape(12.dp))
                            .background(PyroColors.Background, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap.asImageBitmap(),
                                contentDescription = "Logo",
                                modifier = Modifier.fillMaxSize().padding(4.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = PyroColors.TextMuted)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onPickLogo, shape = RoundedCornerShape(10.dp)) {
                                Text(if (logoBitmap == null) "Pilih Logo" else "Ganti", fontSize = 12.sp)
                            }
                            if (logoBitmap != null) {
                                TextButton(onClick = onRemoveLogo) {
                                    Text("Hapus", color = PyroColors.Danger, fontSize = 12.sp)
                                }
                            }
                        }
                        if (logoBitmap != null) {
                            Text("Lebar Logo: $logoWidthPercent%", fontSize = 12.sp, color = PyroColors.TextMuted)
                            Slider(
                                value = logoWidthPercent.toFloat(),
                                onValueChange = { logoWidthPercent = it.toInt() },
                                valueRange = 30f..100f
                            )
                        }
                    }
                }
            }
        }

        // Section 3: Admin Fee
        item {
            SettingsCard(title = "Biaya Admin") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tampilkan Biaya Admin di Struk", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Switch(checked = showAdminFee, onCheckedChange = { showAdminFee = it })
                }

                if (showAdminFee) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = adminFeeType == AdminFeeType.FIXED,
                            onClick = { adminFeeType = AdminFeeType.FIXED },
                            label = { Text("Tetap (Fixed)") }
                        )
                        FilterChip(
                            selected = adminFeeType == AdminFeeType.TIERED,
                            onClick = { adminFeeType = AdminFeeType.TIERED },
                            label = { Text("Bertingkat (Tiered)") }
                        )
                    }

                    if (adminFeeType == AdminFeeType.FIXED) {
                        OutlinedTextField(
                            value = fixedAdminText,
                            onValueChange = { fixedAdminText = formatNumberInputUi(parseDigitsLong(it)) },
                            label = { Text("Biaya Admin Tetap (Rp)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            tieredRules.forEachIndexed { idx, rule ->
                                val maxStr = rule.max?.let { formatRupiahUi(it) } ?: "Tak Terbatas"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(PyroColors.Background, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${formatRupiahUi(rule.min)} - $maxStr", fontSize = 12.sp, color = PyroColors.TextMuted)
                                        Text("Admin: ${formatRupiahUi(rule.fee)}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(onClick = { tieredRules.removeAt(idx) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = PyroColors.Danger)
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { showAddRuleDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tambah Rentang Biaya Admin")
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Sender & Ref
        item {
            SettingsCard(title = "Pengirim & Format Referensi") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Potong No. Referensi", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Hanya cetak 8 karakter terakhir referensi", fontSize = 11.sp, color = PyroColors.TextMuted)
                    }
                    Switch(checked = cutRefLast8, onCheckedChange = { cutRefLast8 = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tampilkan Data Pengirim", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Pada struk bukti transfer", fontSize = 11.sp, color = PyroColors.TextMuted)
                    }
                    Switch(checked = showSender, onCheckedChange = { showSender = it })
                }

                if (showSender) {
                    savedSenders.forEachIndexed { idx, sender ->
                        val isDef = idx == defaultSenderIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isDef) PyroColors.PrimaryContainer else PyroColors.Background,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { defaultSenderIndex = idx }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sender.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("${sender.bank} - ${sender.accountNumber}", fontSize = 12.sp, color = PyroColors.TextMuted)
                            }
                            if (isDef) {
                                Icon(Icons.Rounded.Star, contentDescription = "Default", tint = PyroColors.Primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                savedSenders.removeAt(idx)
                                if (defaultSenderIndex == idx) defaultSenderIndex = -1
                                else if (defaultSenderIndex > idx) defaultSenderIndex--
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = PyroColors.Danger)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { showAddSenderDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Profil Pengirim")
                    }
                }
            }
        }

        item {
            Button(
                onClick = { onSaveSettings(buildDraft()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Simpan Pengaturan", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }

    if (showAddRuleDialog) {
        var minStr by remember { mutableStateOf("") }
        var maxStr by remember { mutableStateOf("") }
        var feeStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Tambah Aturan Admin", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minStr,
                        onValueChange = { minStr = formatNumberInputUi(parseDigitsLong(it)) },
                        label = { Text("Nominal Minimal (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = maxStr,
                        onValueChange = { maxStr = formatNumberInputUi(parseDigitsLong(it)) },
                        label = { Text("Nominal Maksimal (Kosong = Unlimited)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = feeStr,
                        onValueChange = { feeStr = formatNumberInputUi(parseDigitsLong(it)) },
                        label = { Text("Biaya Admin (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val min = parseDigitsLong(minStr)
                    val max = if (maxStr.isBlank()) null else parseDigitsLong(maxStr)
                    val fee = parseDigitsLong(feeStr)
                    tieredRules.add(AdminRule(min, max, fee))
                    showAddRuleDialog = false
                }) {
                    Text("Tambah")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showAddSenderDialog) {
        var name by remember { mutableStateOf("") }
        var bank by remember { mutableStateOf("") }
        var acc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSenderDialog = false },
            title = { Text("Tambah Profil Pengirim", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Pengirim") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bank,
                        onValueChange = { bank = it },
                        label = { Text("Bank") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = acc,
                        onValueChange = { acc = it },
                        label = { Text("Nomor Rekening") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        savedSenders.add(SenderProfile(name.trim().uppercase(), bank.trim().uppercase(), acc.trim()))
                        if (defaultSenderIndex < 0) defaultSenderIndex = 0
                    }
                    showAddSenderDialog = false
                }) {
                    Text("Tambah")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSenderDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PyroColors.Surface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
