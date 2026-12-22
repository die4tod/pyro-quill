package com.pyroquill.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class MlKitOcrEngine(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(imageUri: Uri): Result<String> = runCatching {
        var decodedBitmap: Bitmap? = null
        try {
            val image = withContext(Dispatchers.IO) {
                val bmp = decodeSampledBitmap(imageUri, MAX_IMAGE_DIM)
                if (bmp != null) {
                    decodedBitmap = bmp
                    InputImage.fromBitmap(bmp, readExifRotationDegrees(imageUri))
                } else {
                    runCatching {
                        InputImage.fromFilePath(context, imageUri)
                    }.getOrNull() ?: error("Tidak dapat membuka file gambar. Pastikan file gambar valid.")
                }
            }

            val visionText = suspendCancellableCoroutine<Text> { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        if (!cont.isActive) return@addOnSuccessListener
                        if (result == null) {
                            cont.resumeWithException(IllegalStateException("Hasil OCR kosong."))
                        } else {
                            cont.resume(result)
                        }
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
            formatSpatialText(visionText)
        } finally {
            decodedBitmap?.recycle()
        }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val opened = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
            true
        } ?: false
        if (!opened) return null

        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        val rawBitmap: Bitmap? = if (width <= 0 || height <= 0) {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                )
            }
        } else {
            var sampleSize = 1
            while ((width / sampleSize) > maxDim || (height / sampleSize) > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }

        val decoded = rawBitmap ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val largest = max(srcW, srcH)
                    if (largest > maxDim && srcW > 0 && srcH > 0) {
                        val scale = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (srcW * scale).roundToInt().coerceAtLeast(1),
                            (srcH * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        } else {
            null
        } ?: return null

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && decoded.config == Bitmap.Config.HARDWARE) {
            val copy = decoded.copy(Bitmap.Config.ARGB_8888, false)
            decoded.recycle()
            copy
        } else {
            decoded
        }
    }

    private fun readExifRotationDegrees(uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    companion object {
        private const val MAX_IMAGE_DIM = 2048

        internal fun formatSpatialText(visionText: Text): String {
            val lines = visionText.textBlocks
                .flatMap { it.lines }
                .filter { it.text.isNotBlank() }

            if (lines.isEmpty()) return visionText.text.trim()

            val heights = lines.mapNotNull { line ->
                line.boundingBox?.height()?.takeIf { it > 0 }
            }
            val avgHeight = if (heights.isNotEmpty()) heights.average().toFloat() else 24f
            val rowTolerance = (avgHeight * 0.55f).coerceAtLeast(10f)

            val sortedByY = lines.sortedBy { it.boundingBox?.centerY() ?: 0 }
            val rows = mutableListOf<MutableList<Text.Line>>()
            val rowCenters = mutableListOf<Float>()

            for (line in sortedByY) {
                val cy = (line.boundingBox?.centerY() ?: 0).toFloat()
                val matchIndex = rowCenters.indexOfFirst { abs(it - cy) <= rowTolerance }
                if (matchIndex >= 0) {
                    val row = rows[matchIndex]
                    row.add(line)
                    rowCenters[matchIndex] = row.map { (it.boundingBox?.centerY() ?: 0).toFloat() }.average().toFloat()
                } else {
                    rows.add(mutableListOf(line))
                    rowCenters.add(cy)
                }
            }

            return rows.joinToString("\n") { row ->
                row.sortedBy { it.boundingBox?.left ?: 0 }
                    .joinToString("   ") { it.text.trim() }
            }.trim()
        }
    }
}
