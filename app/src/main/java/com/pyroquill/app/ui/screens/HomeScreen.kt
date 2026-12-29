package com.pyroquill.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.data.BillProfiles
import com.pyroquill.app.data.ParseMode
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.ocr.ScanMode
import com.pyroquill.app.printer.PrinterStatus
import com.pyroquill.app.ui.AutoConfirmDialogState
import com.pyroquill.app.ui.ScanLoadingState
import com.pyroquill.app.ui.components.formatRupiahUi
import com.pyroquill.app.ui.components.receiptTypeDesc
import com.pyroquill.app.ui.components.receiptTypeLabel
import com.pyroquill.app.ui.theme.PyroColors

@Composable
fun HomeScreen(
    settings: AppSettings,
    history: List<ReceiptRecord>,
    printerStatus: PrinterStatus,
    loadingState: ScanLoadingState,
    autoConfirmState: AutoConfirmDialogState?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onScanClick: (ScanMode) -> Unit,
    onCreateManual: (ReceiptType) -> Unit,
    onOpenReceipt: (ReceiptRecord) -> Unit,
    onGoHistory: () -> Unit,
    onGoPrinter: () -> Unit,
    onGoSettings: () -> Unit,
    onConfirmAuto: () -> Unit,
    onSwitchToTypePicker: () -> Unit,
    onBackToAutoConfirm: () -> Unit,
    onChooseAutoType: (ReceiptType) -> Unit,
    onDismissAuto: () -> Unit
) {
    var showManualTypeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Pyro Quill",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = settings.storeName.ifBlank { "PYRO QUILL CELL" },
                            style = MaterialTheme.typography.labelMedium,
                            color = PyroColors.TextMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkTheme) "Mode Terang" else "Mode Gelap",
                                tint = PyroColors.TextMain
                            )
                        }
                        StatusPill(
                            label = when (printerStatus) {
                                PrinterStatus.CONNECTED -> "Printer Siap"
                                PrinterStatus.CONNECTING -> "Menyambung..."
                                PrinterStatus.DISCONNECTED -> if (settings.printerMac.isBlank()) "Atur Printer" else "Terputus"
                            },
                            color = when (printerStatus) {
                                PrinterStatus.CONNECTED -> PyroColors.Success
                                PrinterStatus.CONNECTING -> PyroColors.Warning
                                PrinterStatus.DISCONNECTED -> PyroColors.TextMuted
                            },
                            bgColor = when (printerStatus) {
                                PrinterStatus.CONNECTED -> PyroColors.SuccessBg
                                PrinterStatus.CONNECTING -> PyroColors.WarningBg
                                PrinterStatus.DISCONNECTED -> PyroColors.Surface
                            },
                            icon = Icons.Rounded.Print,
                            onClick = onGoPrinter
                        )
                    }
                }

                if (settings.parseMode == ParseMode.AI_ONLY && settings.apiKey.isBlank()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onGoSettings),
                        colors = CardDefaults.cardColors(containerColor = PyroColors.WarningBg),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = PyroColors.Warning)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "API Key DeepSeek Belum Diatur",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = PyroColors.TextMain
                                )
                                Text(
                                    text = "Ketuk untuk memasukkan API Key pribadi Anda sebelum memindai.",
                                    fontSize = 12.sp,
                                    color = PyroColors.TextMuted
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PyroColors.TextMuted)
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "PINDAI BUKTI TRANSAKSI",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScanActionCard(
                    title = "Pindai Bukti Transfer",
                    subtitle = "Transfer antar bank atau e-wallet (BCA, BRI, DANA, dll)",
                    icon = Icons.Rounded.SwapHoriz,
                    containerColor = PyroColors.Midnight,
                    badgeColor = PyroColors.Primary,
                    onClick = { onScanClick(ScanMode.TRF) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactScanCard(
                        modifier = Modifier.weight(1f),
                        title = "Token Listrik",
                        subtitle = "PLN Prabayar",
                        icon = Icons.Rounded.Bolt,
                        accent = PyroColors.Primary,
                        onClick = { onScanClick(ScanMode.PLN) }
                    )
                    CompactScanCard(
                        modifier = Modifier.weight(1f),
                        title = "Tagihan & PPOB",
                        subtitle = "PDAM, BPJS, Pulsa",
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        accent = PyroColors.MidnightSurface,
                        onClick = { onScanClick(ScanMode.TAGIHAN) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onScanClick(ScanMode.AUTO) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Deteksi Otomatis", fontSize = 13.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showManualTypeDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Input Manual", fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = PyroColors.PrimaryContainer),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = PyroColors.Primary)
                    Text(
                        text = "Tip: Anda bisa langsung klik Bagikan (Share) screenshot dari WhatsApp atau m-Banking ke Pyro Quill!",
                        fontSize = 12.sp,
                        color = PyroColors.PrimaryDark,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "AKTIVITAS TERAKHIR", style = MaterialTheme.typography.labelMedium)
                if (history.isNotEmpty()) {
                    Text(
                        text = "Lihat Semua",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = PyroColors.Primary,
                        modifier = Modifier.clickable(onClick = onGoHistory)
                    )
                }
            }
        }

        if (history.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PyroColors.Surface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Belum ada riwayat struk. Mulai pindai atau input manual.",
                            fontSize = 13.sp,
                            color = PyroColors.TextMuted
                        )
                    }
                }
            }
        } else {
            items(history.take(5), key = { it.id }) { item ->
                RecentReceiptRow(item = item, onClick = { onOpenReceipt(item) })
            }
        }
    }

    if (showManualTypeDialog) {
        AlertDialog(
            onDismissRequest = { showManualTypeDialog = false },
            title = { Text("Pilih Jenis Struk Manual", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReceiptType.entries.forEach { t ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showManualTypeDialog = false
                                    onCreateManual(t)
                                },
                            colors = CardDefaults.cardColors(containerColor = PyroColors.Background),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(receiptTypeLabel(t), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(receiptTypeDesc(t), fontSize = 12.sp, color = PyroColors.TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManualTypeDialog = false }) { Text("Batal") }
            }
        )
    }

    if (loadingState.active) {
        Dialog(onDismissRequest = {}) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = PyroColors.Surface)) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = PyroColors.Primary)
                    Text(loadingState.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(loadingState.description, fontSize = 13.sp, color = PyroColors.TextMuted)
                }
            }
        }
    }

    if (autoConfirmState != null) {
        AutoDetectionDialog(
            state = autoConfirmState,
            onConfirm = onConfirmAuto,
            onSwitchToTypePicker = onSwitchToTypePicker,
            onBackToAutoConfirm = onBackToAutoConfirm,
            onChooseType = onChooseAutoType,
            onDismiss = onDismissAuto
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    color: Color,
    bgColor: Color,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, PyroColors.Border, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        color = bgColor,
        shape = RoundedCornerShape(50)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
private fun ScanActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    badgeColor: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(badgeColor, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color.White)
                Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
private fun CompactScanCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .border(1.dp, PyroColors.Border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = PyroColors.Surface),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.sp, color = PyroColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RecentReceiptRow(
    item: ReceiptRecord,
    onClick: () -> Unit
) {
    val icon = when (item.type) {
        ReceiptType.TRF -> Icons.Rounded.SwapHoriz
        ReceiptType.PLN -> Icons.Rounded.Bolt
        ReceiptType.TAGIHAN -> Icons.AutoMirrored.Rounded.ReceiptLong
    }
    val tint = when (item.type) {
        ReceiptType.TRF -> PyroColors.Primary
        ReceiptType.PLN -> Color(0xFFD97706)
        ReceiptType.TAGIHAN -> PyroColors.MidnightSurface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = PyroColors.Surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(tint.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.primaryTitle(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = item.primarySubtitle().ifBlank { item.date }
                Text(
                    text = sub,
                    fontSize = 12.sp,
                    color = PyroColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatRupiahUi(item.amount),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = PyroColors.TextMain
                )
                Text(
                    text = item.date.take(10),
                    fontSize = 11.sp,
                    color = PyroColors.TextMuted
                )
            }
        }
    }
}

@Composable
private fun AutoDetectionDialog(
    state: AutoConfirmDialogState,
    onConfirm: () -> Unit,
    onSwitchToTypePicker: () -> Unit,
    onBackToAutoConfirm: () -> Unit,
    onChooseType: (ReceiptType) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.showTypePicker && state.result != null) {
        val r = state.result.record
        val summaryRows = when (r.type) {
            ReceiptType.TRF -> listOf("Penerima" to r.recipientName, "Bank" to r.recipientBank, "Nominal" to formatRupiahUi(r.amount))
            ReceiptType.PLN -> listOf("Nama" to r.customerName, "No. Meter" to r.meterNo, "Nominal" to formatRupiahUi(r.amount))
            ReceiptType.TAGIHAN -> if (BillProfiles.isMobilePrepaid(r.billCategory)) {
                val pkg = r.details.firstOrNull { it.label.equals("PAKET", true) || it.label.equals("PRODUK", true) }?.value.orEmpty()
                listOf("Provider" to r.serviceName, "Paket" to pkg, "No. HP" to r.customerNo, "Harga" to formatRupiahUi(r.amount))
            } else {
                listOf("Layanan" to r.serviceName, "Nama" to r.customerName, "Nominal" to formatRupiahUi(r.amount))
            }
        }.filter { it.second.isNotBlank() && it.second != "-" }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Terdeteksi: ${receiptTypeLabel(r.type)}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(receiptTypeDesc(r.type), fontSize = 12.sp, color = PyroColors.TextMuted)
                    if (summaryRows.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PyroColors.Background),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                summaryRows.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(k, fontSize = 12.sp, color = PyroColors.TextMuted)
                                        Text(v, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = onConfirm) { Text("Lanjut ke Struk") }
            },
            dismissButton = {
                TextButton(onClick = onSwitchToTypePicker) { Text("Ubah Jenis") }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Pilih Jenis Struk", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (state.result != null) {
                            "Pilih jenis yang sesuai dengan gambar yang Anda bagikan."
                        } else {
                            "Sistem belum yakin dengan jenis struk ini. Silakan pilih jenis yang sesuai."
                        },
                        fontSize = 12.sp,
                        color = PyroColors.TextMuted
                    )
                    ReceiptType.entries.forEach { t ->
                        val isSuggested = state.result?.detectedType == t
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChooseType(t) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSuggested) PyroColors.PrimaryContainer else PyroColors.Background
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = receiptTypeLabel(t) + if (isSuggested) " (Disarankan)" else "",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(receiptTypeDesc(t), fontSize = 12.sp, color = PyroColors.TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (state.result != null) {
                    TextButton(onClick = onBackToAutoConfirm) { Text("Kembali") }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        )
    }
}
