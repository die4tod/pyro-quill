package com.pyroquill.app.printer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID

data class PairedPrinterDevice(
    val name: String,
    val mac: String
)

enum class PrinterStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

class BluetoothPrinterManager(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    private val mutex = Mutex()
    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var connectedMac: String? = null

    private val _status = MutableStateFlow(PrinterStatus.DISCONNECTED)
    val status: StateFlow<PrinterStatus> = _status.asStateFlow()

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): Result<List<PairedPrinterDevice>> = runCatching {
        require(hasRequiredPermissions()) { "Izin Bluetooth belum diberikan." }
        val btAdapter = adapter ?: error("Perangkat tidak mendukung Bluetooth.")
        require(btAdapter.isEnabled) { "Bluetooth sedang mati. Aktifkan Bluetooth terlebih dahulu." }
        btAdapter.bondedDevices.orEmpty()
            .map { dev ->
                PairedPrinterDevice(
                    name = dev.name?.takeIf { it.isNotBlank() } ?: "Perangkat Bluetooth",
                    mac = dev.address
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    @SuppressLint("MissingPermission")
    suspend fun connect(mac: String): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                require(mac.isNotBlank()) { "Alamat MAC printer kosong." }
                require(hasRequiredPermissions()) { "Izin Bluetooth belum diberikan." }
                val btAdapter = adapter ?: error("Perangkat tidak mendukung Bluetooth.")
                require(btAdapter.isEnabled) { "Bluetooth sedang mati." }

                if (socket?.isConnected == true && connectedMac == mac && outputStream != null) {
                    _status.value = PrinterStatus.CONNECTED
                    return@runCatching
                }

                closeInternal()
                _status.value = PrinterStatus.CONNECTING

                runCatching { btAdapter.cancelDiscovery() }
                val device = btAdapter.getRemoteDevice(mac)
                val newSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                newSocket.connect()
                val out = newSocket.outputStream

                socket = newSocket
                outputStream = out
                connectedMac = mac
                _status.value = PrinterStatus.CONNECTED
            }.onFailure {
                closeInternal()
                _status.value = PrinterStatus.DISCONNECTED
            }
        }
    }

    suspend fun disconnect() = mutex.withLock {
        withContext(Dispatchers.IO) {
            closeInternal()
            _status.value = PrinterStatus.DISCONNECTED
        }
    }

    suspend fun ensureConnected(mac: String): Result<Unit> {
        if (isConnectedTo(mac)) return Result.success(Unit)
        return connect(mac)
    }

    fun isConnectedTo(mac: String): Boolean {
        val active = socket?.isConnected == true && outputStream != null && connectedMac == mac
        if (!active && _status.value == PrinterStatus.CONNECTED) {
            _status.value = PrinterStatus.DISCONNECTED
        }
        return active
    }

    suspend fun printCommands(
        commands: List<PrintCommand>,
        logoBitmap: Bitmap? = null,
        macToReconnect: String? = null
    ): Result<Unit> {
        if (socket?.isConnected != true && !macToReconnect.isNullOrBlank()) {
            val conn = connect(macToReconnect)
            if (conn.isFailure) return conn
        }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    val out = outputStream ?: error("Printer belum terhubung.")
                    require(socket?.isConnected == true) { "Koneksi printer terputus." }
                    val logoMono = logoBitmap?.let { BitmapReceiptRenderer.toMonoBitmap(it) }
                    val payload = EscPosEncoder.encodeCommands(commands, logoMono)
                    writeChunked(out, payload)
                }.onFailure {
                    closeInternal()
                    _status.value = PrinterStatus.DISCONNECTED
                }
            }
        }
    }

    suspend fun testPrint(): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val out = outputStream ?: error("Printer belum terhubung.")
                require(socket?.isConnected == true) { "Koneksi printer terputus." }
                val bmp = BitmapReceiptRenderer.createTestPrintBitmap()
                val mono = BitmapReceiptRenderer.toMonoBitmap(bmp)
                bmp.recycle()
                val payload = EscPosEncoder.encodeTestPrint(mono)
                writeChunked(out, payload)
            }.onFailure {
                closeInternal()
                _status.value = PrinterStatus.DISCONNECTED
            }
        }
    }

    private suspend fun writeChunked(out: OutputStream, data: ByteArray) {
        val chunkSize = 1024
        var offset = 0
        while (offset < data.size) {
            val len = minOf(chunkSize, data.size - offset)
            out.write(data, offset, len)
            out.flush()
            offset += len
            if (offset < data.size) {
                delay(20)
            }
        }
    }

    private fun closeInternal() {
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        outputStream = null
        socket = null
        connectedMac = null
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
