package com.pyroquill.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class AppRepository internal constructor(private val appDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val settingsFile = File(appDir, "settings.json")
    private val historyFile = File(appDir, "history.json")
    private val mutex = Mutex()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun loadSettings(): AppSettings = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!settingsFile.exists()) return@withContext AppSettings()
            runCatching {
                json.decodeFromString<AppSettings>(settingsFile.readText())
            }.getOrDefault(AppSettings())
        }
    }

    suspend fun saveSettings(settings: AppSettings) = mutex.withLock {
        withContext(Dispatchers.IO) {
            writeAtomic(settingsFile, json.encodeToString(settings))
        }
    }

    suspend fun loadHistory(): List<ReceiptRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!historyFile.exists()) return@withContext emptyList()
            runCatching {
                json.decodeFromString<List<ReceiptRecord>>(historyFile.readText())
            }.getOrDefault(emptyList())
        }
    }

    suspend fun upsertHistory(record: ReceiptRecord): List<ReceiptRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = if (historyFile.exists()) {
                val decoded = runCatching {
                    json.decodeFromString<List<ReceiptRecord>>(historyFile.readText())
                }
                if (decoded.isFailure) {
                    backupCorruptHistory()
                    emptyList()
                } else {
                    decoded.getOrThrow()
                }
            } else {
                emptyList()
            }
            val updated = buildList {
                add(record)
                current.filterTo(this) { it.id != record.id }
            }.take(MAX_HISTORY_ITEMS)
            writeAtomic(historyFile, json.encodeToString(updated))
            updated
        }
    }

    suspend fun deleteHistory(id: String): List<ReceiptRecord> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = if (historyFile.exists()) {
                val decoded = runCatching {
                    json.decodeFromString<List<ReceiptRecord>>(historyFile.readText())
                }
                if (decoded.isFailure) {
                    // Jangan timpa history.json yang gagal dibaca agar data lama tidak hilang.
                    return@withContext emptyList()
                }
                decoded.getOrThrow()
            } else {
                emptyList()
            }
            val updated = current.filterNot { it.id == id }
            writeAtomic(historyFile, json.encodeToString(updated))
            updated
        }
    }

    private fun backupCorruptHistory() {
        runCatching {
            val backup = File(appDir, "history.json.corrupt.${System.currentTimeMillis()}")
            historyFile.copyTo(backup, overwrite = true)
        }
    }

    private fun writeAtomic(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) {
            target.writeText(content)
            temp.delete()
        }
    }

    companion object {
        const val MAX_HISTORY_ITEMS = 100
    }
}
