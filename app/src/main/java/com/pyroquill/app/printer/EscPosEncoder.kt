package com.pyroquill.app.printer

import java.io.ByteArrayOutputStream

data class MonoBitmap(
    val width: Int,
    val height: Int,
    val blackPixels: BooleanArray
) {
    init {
        require(width > 0 && height > 0) { "Bitmap dimensions must be positive" }
        require(blackPixels.size == width * height) { "Pixel array length mismatch" }
    }
}

object EscPosEncoder {
    val INIT = byteArrayOf(0x1B, 0x40) // ESC @
    val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    val BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    val BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    val SIZE_NORMAL = byteArrayOf(0x1D, 0x21, 0x00)
    val SIZE_DOUBLE = byteArrayOf(0x1D, 0x21, 0x11)

    fun feed(lines: Int): ByteArray {
        val clamped = lines.coerceIn(1, 255)
        return byteArrayOf(0x1B, 0x64, clamped.toByte())
    }

    fun encodeRasterBitmap(mono: MonoBitmap): ByteArray {
        val widthBytes = (mono.width + 7) / 8
        val out = ByteArrayOutputStream(8 + widthBytes * mono.height)
        // GS v 0 m xL xH yL yH
        out.write(0x1D)
        out.write(0x76)
        out.write(0x30)
        out.write(0x00)
        out.write(widthBytes and 0xFF)
        out.write((widthBytes shr 8) and 0xFF)
        out.write(mono.height and 0xFF)
        out.write((mono.height shr 8) and 0xFF)

        for (y in 0 until mono.height) {
            val rowOffset = y * mono.width
            for (byteIdx in 0 until widthBytes) {
                var slice = 0
                for (bit in 0 until 8) {
                    val x = byteIdx * 8 + bit
                    if (x < mono.width && mono.blackPixels[rowOffset + x]) {
                        slice = slice or (1 shl (7 - bit))
                    }
                }
                out.write(slice)
            }
        }
        return out.toByteArray()
    }

    fun encodeCommands(commands: List<PrintCommand>, logo: MonoBitmap? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(INIT)

        if (logo != null) {
            out.write(ALIGN_CENTER)
            out.write(encodeRasterBitmap(logo))
            out.write('\n'.code)
        }

        out.write(ALIGN_LEFT)
        for (cmd in commands) {
            when (cmd) {
                is PrintCommand.Feed -> out.write(feed(cmd.lines))
                is PrintCommand.TextLine -> {
                    out.write(if (cmd.bold) BOLD_ON else BOLD_OFF)
                    out.write(if (cmd.doubleSize) SIZE_DOUBLE else SIZE_NORMAL)
                    out.write(cmd.text.toByteArray(Charsets.US_ASCII))
                    out.write('\n'.code)
                }
            }
        }

        out.write(BOLD_OFF)
        out.write(SIZE_NORMAL)
        out.write(feed(3))
        return out.toByteArray()
    }

    fun encodeTestPrint(banner: MonoBitmap? = null): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(INIT)
        if (banner != null) {
            out.write(ALIGN_CENTER)
            out.write(encodeRasterBitmap(banner))
        }
        out.write(ALIGN_CENTER)
        out.write(BOLD_ON)
        out.write("TEST PRINT OK\n".toByteArray(Charsets.US_ASCII))
        out.write(BOLD_OFF)
        out.write("PYRO QUILL THERMAL 58MM\n".toByteArray(Charsets.US_ASCII))
        out.write("KONEKSI BLUETOOTH BERHASIL\n".toByteArray(Charsets.US_ASCII))
        out.write(ALIGN_LEFT)
        out.write(feed(3))
        return out.toByteArray()
    }
}
