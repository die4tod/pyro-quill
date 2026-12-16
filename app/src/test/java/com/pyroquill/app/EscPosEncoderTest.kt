package com.pyroquill.app

import com.pyroquill.app.printer.EscPosEncoder
import com.pyroquill.app.printer.MonoBitmap
import com.pyroquill.app.printer.PrintCommand
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EscPosEncoderTest {

    @Test
    fun encodeRasterBitmap_buildsExpectedGsV0HeaderAndPayload() {
        // 8x2 bitmap: row 0 = 10101010 (0xAA), row 1 = 11110000 (0xF0)
        val pixels = booleanArrayOf(
            true, false, true, false, true, false, true, false,
            true, true, true, true, false, false, false, false
        )
        val encoded = EscPosEncoder.encodeRasterBitmap(MonoBitmap(width = 8, height = 2, blackPixels = pixels))
        val expected = byteArrayOf(
            0x1D, 0x76, 0x30, 0x00,
            0x01, 0x00, // widthBytes = 1
            0x02, 0x00, // height = 2
            0xAA.toByte(),
            0xF0.toByte()
        )
        assertArrayEquals(expected, encoded)
    }

    @Test
    fun encodeCommands_emitsInitStylesTextAndFeed() {
        val cmds = listOf(
            PrintCommand.TextLine(text = "HEADER", bold = true, doubleSize = true),
            PrintCommand.Feed(lines = 2),
            PrintCommand.TextLine(text = "DETAIL", bold = false, doubleSize = false)
        )
        val bytes = EscPosEncoder.encodeCommands(cmds)

        // Starts with ESC @ (0x1B, 0x40)
        assertTrue(bytes[0] == 0x1B.toByte() && bytes[1] == 0x40.toByte())

        val asString = bytes.toString(Charsets.ISO_8859_1)
        assertTrue(asString.contains("HEADER\n"))
        assertTrue(asString.contains("DETAIL\n"))

        // Contains BOLD_ON (1B 45 01) and SIZE_DOUBLE (1D 21 11)
        assertTrue(containsSubarray(bytes, byteArrayOf(0x1B, 0x45, 0x01)))
        assertTrue(containsSubarray(bytes, byteArrayOf(0x1D, 0x21, 0x11)))
        // Contains Feed 2 (1B 64 02)
        assertTrue(containsSubarray(bytes, byteArrayOf(0x1B, 0x64, 0x02)))
    }

    private fun containsSubarray(haystack: ByteArray, needle: ByteArray): Boolean {
        for (i in 0..(haystack.size - needle.size)) {
            var match = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}
