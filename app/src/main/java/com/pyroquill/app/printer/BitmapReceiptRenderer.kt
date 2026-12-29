package com.pyroquill.app.printer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object BitmapReceiptRenderer {
    const val THERMAL_58MM_DOTS = 384

    fun encodeImageUriToLogoBase64(context: Context, uri: Uri, maxWidthPx: Int = 384): String? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val scaled = scaleToWidth(decoded, maxWidthPx.coerceAtMost(decoded.width))
            val composited = flattenOnWhite(scaled)
            val out = ByteArrayOutputStream()
            composited.compress(Bitmap.CompressFormat.JPEG, 90, out)
            if (scaled !== decoded) decoded.recycle()
            if (composited !== scaled) scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decodeLogoBitmap(base64: String?, widthPercent: Int): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val targetWidth = ((THERMAL_58MM_DOTS * widthPercent.coerceIn(30, 100)) / 100f)
                .roundToInt()
                .coerceIn(64, THERMAL_58MM_DOTS)
            val scaled = scaleToWidth(raw, targetWidth)
            val flat = flattenOnWhite(scaled)
            if (scaled !== raw) raw.recycle()
            if (flat !== scaled) scaled.recycle()
            flat
        }.getOrNull()
    }

    fun toMonoBitmap(bitmap: Bitmap, threshold: Int = 140): MonoBitmap {
        val flat = flattenOnWhite(bitmap)
        val w = flat.width
        val h = flat.height
        val pixels = IntArray(w * h)
        flat.getPixels(pixels, 0, w, 0, 0, w, h)
        val mono = BooleanArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val luma = (299 * r + 587 * g + 114 * b) / 1000
            mono[i] = luma < threshold
        }
        if (flat !== bitmap) flat.recycle()
        return MonoBitmap(w, h, mono)
    }

    fun createTestPrintBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(THERMAL_58MM_DOTS, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            typeface = Typeface.MONOSPACE
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("TEST PRINT OK", THERMAL_58MM_DOTS / 2f, 48f, titlePaint)
        canvas.drawText("--------------------------------", THERMAL_58MM_DOTS / 2f, 84f, subPaint)
        return bmp
    }

    fun renderReceiptToFileUri(
        context: Context,
        receiptId: String,
        lines: List<ReceiptLine>,
        logoBase64: String?,
        logoWidthPercent: Int
    ): Uri? {
        return runCatching {
            val paperWidth = 640
            val padX = 36f
            val padY = 40f

            val normalSize = 26f
            val bigSize = 46f
            val normalLineHeight = 36f
            val bigLineHeight = 56f

            val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textSize = normalSize
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = normalSize
            }
            val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = bigSize
            }

            val contentWidth = normalPaint.measureText("M".repeat(ReceiptEngine.WIDTH))
            val contentLeft = ((paperWidth - contentWidth) / 2f).coerceAtLeast(padX)
            val bigSampleWidth = bigPaint.measureText("M".repeat(ReceiptEngine.WIDTH / 2))
            if (bigSampleWidth > contentWidth && bigSampleWidth > 0f) {
                bigPaint.textSize = bigSize * (contentWidth / bigSampleWidth)
            }

            val logoBmp = decodeLogoBitmap(logoBase64, logoWidthPercent)?.let {
                val shareTargetW = (((paperWidth - padX * 2) * logoWidthPercent.coerceIn(30, 100)) / 100f).roundToInt()
                scaleToWidth(it, shareTargetW)
            }

            var contentHeight = padY * 2
            if (logoBmp != null) {
                contentHeight += logoBmp.height + 24f
            }
            for (line in lines) {
                contentHeight += when {
                    line.isFeed -> normalLineHeight * line.feedLines
                    line.doubleSize -> bigLineHeight
                    else -> normalLineHeight
                }
            }

            val outBmp = Bitmap.createBitmap(
                paperWidth,
                contentHeight.roundToInt().coerceAtLeast(200),
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(outBmp)
            canvas.drawColor(Color.WHITE)

            var y = padY
            if (logoBmp != null) {
                val left = (paperWidth - logoBmp.width) / 2f
                canvas.drawBitmap(logoBmp, left, y, null)
                y += logoBmp.height + 24f
                logoBmp.recycle()
            }

            for (line in lines) {
                if (line.isFeed) {
                    y += normalLineHeight * line.feedLines
                    continue
                }
                val paint = when {
                    line.doubleSize -> bigPaint
                    line.bold -> boldPaint
                    else -> normalPaint
                }
                val step = if (line.doubleSize) bigLineHeight else normalLineHeight
                val baseline = y + (step * 0.72f)
                if (line.centered) {
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText(line.plainText().trim(), paperWidth / 2f, baseline, paint)
                } else {
                    paint.textAlign = Paint.Align.LEFT
                    canvas.drawText(line.plainText(), contentLeft, baseline, paint)
                }
                y += step
            }

            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val outFile = File(dir, "struk_${receiptId}.jpg")
            FileOutputStream(outFile).use { fos ->
                outBmp.compress(Bitmap.CompressFormat.JPEG, 95, fos)
            }
            outBmp.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull()
    }

    private fun scaleToWidth(src: Bitmap, targetWidth: Int): Bitmap {
        if (src.width == targetWidth || targetWidth <= 0) return src
        val ratio = targetWidth.toFloat() / src.width.toFloat()
        val targetHeight = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetWidth, targetHeight, true)
    }

    private fun flattenOnWhite(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(src, 0f, 0f, null)
        return out
    }
}
