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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pyroquill.app.data.AppSettings
import com.pyroquill.app.printer.PairedPrinterDevice
import com.pyroquill.app.printer.PrinterStatus
import com.pyroquill.app.ui.theme.PyroColors

@Composable
fun PrinterScreen(
    settings: AppSettings,
    printerStatus: PrinterStatus,
    pairedDevices: List<PairedPrinterDevice>,
    hasBtPermissions: Boolean,
    isBtEnabled: Boolean,
    onRequestPermissions: () -> Unit,
    onRefreshDevices: () -> Unit,
    onConnectDevice: (PairedPrinterDevice) -> Unit,
    onReconnectSaved: () -> Unit,
    onTestPrint: () -> Unit,
    onForgetPrinter: () -> Unit
) {
    var showForgetModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Koneksi Printer", style = MaterialTheme.typography.titleLarge)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = PyroColors.Surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val isConnected = printerStatus == PrinterStatus.CONNECTED
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .background(
                                    if (isConnected) PyroColors.Primary else PyroColors.Background,
                                    RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (printerStatus == PrinterStatus.CONNECTING) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            } else {
                                Icon(
                                    Icons.Rounded.Print,
                                    contentDescription = null,
                                    tint = if (isConnected) Color.White else PyroColors.TextMuted
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.printerName.ifBlank { "Belum Dipilih" },
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            if (settings.printerMac.isNotBlank()) {
                                Text(
                                    text = settings.printerMac,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = PyroColors.TextMuted
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val statusColor = when (printerStatus) {
                                    PrinterStatus.CONNECTED -> PyroColors.Success
                                    PrinterStatus.CONNECTING -> PyroColors.Warning
                                    PrinterStatus.DISCONNECTED -> PyroColors.Danger
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(statusColor, CircleShape)
                                )
                                Text(
                                    text = when (printerStatus) {
                                        PrinterStatus.CONNECTED -> "Terhubung"
                                        PrinterStatus.CONNECTING -> "Menyambungkan..."
                                        PrinterStatus.DISCONNECTED -> "Terputus"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusColor
                                )
                            }
                        }
                    }

                    if (settings.printerMac.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showForgetModal = true },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PyroColors.Danger),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Hapus")
                            }
                            if (printerStatus == PrinterStatus.CONNECTED) {
                                Button(
                                    onClick = onTestPrint,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Test Print")
                                }
                            } else {
                                Button(
                                    onClick = onReconnectSaved,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Hubungkan")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!hasBtPermissions) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = PyroColors.WarningBg),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Izin Bluetooth Diperlukan", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Izinkan akses Bluetooth agar aplikasi dapat melihat daftar printer yang sudah di-pairing dan mencetak struk.",
                            fontSize = 13.sp,
                            color = PyroColors.TextMuted
                        )
                        Button(onClick = onRequestPermissions, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Izinkan Bluetooth")
                        }
                    }
                }
            }
        } else if (!isBtEnabled) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = PyroColors.DangerBg),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Bluetooth Nonaktif", fontWeight = FontWeight.Bold, color = PyroColors.Danger)
                        Text(
                            text = "Aktifkan Bluetooth di pengaturan HP Anda, lalu tekan Cari Ulang.",
                            fontSize = 13.sp,
                            color = PyroColors.TextMuted
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("PERANGKAT TERPASANG (PAIRED)", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onRefreshDevices) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cari Ulang", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (pairedDevices.isEmpty()) {
            item {
                Card(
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
                            text = "Tidak ada perangkat Bluetooth terpasang. Pastikan printer sudah di-pair di Pengaturan Bluetooth HP.",
                            fontSize = 13.sp,
                            color = PyroColors.TextMuted
                        )
                    }
                }
            }
        } else {
            items(pairedDevices, key = { it.mac }) { dev ->
                val isSelected = dev.mac == settings.printerMac
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) PyroColors.Primary else PyroColors.Border,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onConnectDevice(dev) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) PyroColors.PrimaryContainer else PyroColors.Surface
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                text = dev.mac,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = PyroColors.TextMuted
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = PyroColors.Primary)
                        }
                    }
                }
            }
        }
    }

    if (showForgetModal) {
        AlertDialog(
            onDismissRequest = { showForgetModal = false },
            title = { Text("Hapus Printer?", fontWeight = FontWeight.Bold) },
            text = { Text("Anda perlu memilih ulang printer saat ingin mencetak lagi.") },
            confirmButton = {
                TextButton(onClick = {
                    showForgetModal = false
                    onForgetPrinter()
                }) {
                    Text("Ya, Hapus", color = PyroColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgetModal = false }) { Text("Batal") }
            }
        )
    }
}
