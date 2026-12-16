package com.pyroquill.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import com.pyroquill.app.ui.theme.PyroColors

@Composable
fun HistoryScreen(
    history: List<ReceiptRecord>,
    onOpenReceipt: (ReceiptRecord) -> Unit,
    onDeleteReceipt: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<ReceiptType?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(history, query, selectedFilter) {
        val q = query.trim().lowercase()
        history.filter { item ->
            val typeMatches = selectedFilter == null || item.type == selectedFilter
            val queryMatches = q.isEmpty() || listOf(
                item.primaryTitle(),
                item.primarySubtitle(),
                item.ref,
                item.recipientBank,
                item.recipientAccount,
                item.meterNo,
                item.idPel,
                item.customerNo,
                item.serviceName
            ).any { it.lowercase().contains(q) }
            typeMatches && queryMatches
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PyroColors.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PyroColors.Surface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Riwayat Transaksi", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Cari nama, ref, bank, meter...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = PyroColors.Background,
                    focusedContainerColor = PyroColors.Background
                )
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("Semua (${history.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == ReceiptType.TRF,
                        onClick = { selectedFilter = ReceiptType.TRF },
                        label = { Text("Transfer") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == ReceiptType.PLN,
                        onClick = { selectedFilter = ReceiptType.PLN },
                        label = { Text("Token PLN") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == ReceiptType.TAGIHAN,
                        onClick = { selectedFilter = ReceiptType.TAGIHAN },
                        label = { Text("Tagihan") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (history.isEmpty()) "Belum ada riwayat tersimpan." else "Tidak ada hasil yang cocok.",
                    color = PyroColors.TextMuted
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            RecentReceiptRow(item = item, onClick = { onOpenReceipt(item) })
                        }
                        IconButton(onClick = { pendingDeleteId = item.id }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus",
                                tint = PyroColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Hapus Riwayat?", fontWeight = FontWeight.Bold) },
            text = { Text("Data struk ini akan dihapus dari daftar riwayat lokal.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingDeleteId
                    pendingDeleteId = null
                    if (id != null) onDeleteReceipt(id)
                }) {
                    Text("Hapus", color = PyroColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Batal") }
            }
        )
    }
}
