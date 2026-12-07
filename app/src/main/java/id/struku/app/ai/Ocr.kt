package id.struku.app.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** OCR di perangkat dengan ML Kit Text Recognition (gratis, tanpa internet). */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun readLines(context: Context, uri: Uri): List<String> {
        val image = InputImage.fromFilePath(context, uri)
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    // Urutkan baris dari atas ke bawah supaya mirip urutan struk.
                    val lines = result.textBlocks
                        .flatMap { it.lines }
                        .sortedBy { it.boundingBox?.top ?: 0 }
                        .let(::mergeRows)
                    cont.resume(lines)
                }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
    }

    private fun mergeRows(lines: List<com.google.mlkit.vision.text.Text.Line>): List<String> {
        val rows = mutableListOf<MutableList<com.google.mlkit.vision.text.Text.Line>>()
        for (l in lines) {
            val box = l.boundingBox
            val row = rows.lastOrNull()
            val rowBox = row?.firstOrNull()?.boundingBox
            if (row != null && box != null && rowBox != null &&
                kotlin.math.abs(box.centerY() - rowBox.centerY()) < rowBox.height() / 2
            ) row += l else rows += mutableListOf(l)
        }
        return rows.map { r -> r.sortedBy { it.boundingBox?.left ?: 0 }.joinToString("   ") { it.text } }
    }
}
