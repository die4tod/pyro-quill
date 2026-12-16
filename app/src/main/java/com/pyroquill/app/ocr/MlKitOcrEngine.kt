package com.pyroquill.app.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

class MlKitOcrEngine(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(imageUri: Uri): Result<String> = runCatching {
        val image = InputImage.fromFilePath(context, imageUri)
        val visionText = suspendCancellableCoroutine<Text> { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }
        }
        formatSpatialText(visionText)
    }

    companion object {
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
