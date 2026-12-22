package com.pyroquill.app

import com.pyroquill.app.data.AppRepository
import com.pyroquill.app.data.ReceiptRecord
import com.pyroquill.app.data.ReceiptType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun upsertHistory_backsUpCorruptHistoryBeforeWriting() = runBlocking {
        val dir = tempFolder.newFolder("app-upsert")
        val historyFile = File(dir, "history.json")
        val corruptContent = "{not valid json"
        historyFile.writeText(corruptContent)

        val repo = AppRepository(dir)
        val record = ReceiptRecord(id = "rec-1", type = ReceiptType.TRF, amount = 50_000L)
        val updated = repo.upsertHistory(record)

        assertEquals(1, updated.size)
        assertEquals("rec-1", updated.first().id)

        val backups = dir.listFiles { _, name -> name.startsWith("history.json.corrupt.") }.orEmpty()
        assertEquals(1, backups.size)
        assertEquals(corruptContent, backups.first().readText())
    }

    @Test
    fun deleteHistory_doesNotOverwriteCorruptHistory() = runBlocking {
        val dir = tempFolder.newFolder("app-delete")
        val historyFile = File(dir, "history.json")
        val corruptContent = "[{\"broken\":"
        historyFile.writeText(corruptContent)

        val repo = AppRepository(dir)
        val result = repo.deleteHistory("rec-1")

        assertTrue(result.isEmpty())
        assertEquals(corruptContent, historyFile.readText())
    }
}
