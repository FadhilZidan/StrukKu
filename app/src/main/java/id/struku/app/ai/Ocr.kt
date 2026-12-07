package id.struku.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import id.struku.app.domain.OcrBox
import id.struku.app.domain.OcrLayout
import id.struku.app.domain.ReceiptParser
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

/**
 * OCR di perangkat dengan ML Kit Text Recognition (gratis, tanpa internet).
 *
 * Pipeline akurasi tinggi untuk struk thermal:
 * 1. Muat bitmap dengan koreksi orientasi EXIF & ukuran optimal (hindari downscale berlebih / teks kekecilan).
 * 2. Pass 1: baca gambar asli. Bila hasil sudah yakin penuh (total, item, merchant, tanggal jelas), langsung pakai.
 * 3. Pass 2: grayscale + auto-levels + sharpening untuk tinta thermal pudar atau agak kabur.
 * 4. Pass 3 (bila masih belum terbaca/ragu total): normalisasi bayangan lokal (menghapus bayangan HP di atas struk).
 * 5. Susun baris dengan [OcrLayout.mergeRows] yang mengkompensasi kemiringan foto struk.
 */
object Ocr {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private const val MAX_LONG_EDGE = 2200
    private const val MIN_LONG_EDGE = 1200

    suspend fun readLines(context: Context, uri: Uri): List<String> {
        val base = loadNormalizedBitmap(context, uri)
            ?: return recognizeImage(InputImage.fromFilePath(context, uri))

        try {
            val pass1 = recognizeBitmap(base)
            val score1 = scoreLines(pass1)
            // Hasil sudah bersih dan yakin penuh -> tidak perlu pass tambahan.
            if (isHighConfidence(pass1)) return pass1

            var bestLines = pass1
            var bestScore = score1

            // Pass 2: tingkatkan kontras tinta pudar + tajamkan tepi huruf.
            val enhanced = enhanceContrastAndSharpen(base)
            try {
                val pass2 = recognizeBitmap(enhanced)
                val score2 = scoreLines(pass2)
                if (score2 > bestScore) {
                    bestLines = pass2
                    bestScore = score2
                }
            } finally {
                enhanced.recycle()
            }

            if (isHighConfidence(bestLines)) return bestLines

            // Pass 3: hilangkan bayangan tidak merata pada kertas struk.
            val shadowRemoved = normalizeIllumination(base)
            try {
                val pass3 = recognizeBitmap(shadowRemoved)
                val score3 = scoreLines(pass3)
                if (score3 > bestScore) {
                    bestLines = pass3
                }
            } finally {
                shadowRemoved.recycle()
            }

            return bestLines
        } finally {
            base.recycle()
        }
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): List<String> =
        recognizeImage(InputImage.fromBitmap(bitmap, 0))

    private suspend fun recognizeImage(image: InputImage): List<String> =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result -> cont.resume(extractLines(result)) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }

    private fun extractLines(result: Text): List<String> {
        val boxes = result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            val pts = line.cornerPoints
            val angle = if (pts != null && pts.size >= 2) {
                OcrLayout.angleFromCorners(
                    pts[0].x.toFloat(), pts[0].y.toFloat(),
                    pts[1].x.toFloat(), pts[1].y.toFloat(),
                )
            } else null
            OcrBox(
                text = line.text,
                left = box.left.toFloat(),
                top = box.top.toFloat(),
                right = box.right.toFloat(),
                bottom = box.bottom.toFloat(),
                angleDeg = angle,
            )
        }
        return OcrLayout.mergeRows(boxes)
    }

    /** Apakah hasil OCR sudah sangat meyakinkan sehingga pass tambahan tidak diperlukan. */
    private fun isHighConfidence(lines: List<String>): Boolean {
        if (lines.size < 4) return false
        val r = ReceiptParser.parse(lines)
        return r.total > 0L && r.uncertain.isEmpty() && r.itemCount > 0 && r.itemsSum == r.total
    }

    /**
     * Skor kualitas hasil OCR untuk memilih pass terbaik (gambar asli vs kontras vs bebas bayangan).
     * Mengutamakan: total jelas, item cocok dengan total, merchant & tanggal terbaca, jumlah baris informatif.
     */
    private fun scoreLines(lines: List<String>): Int {
        if (lines.isEmpty()) return -1000
        val r = ReceiptParser.parse(lines)
        var score = 0
        if (r.total > 0L) score += 40
        if ("total" !in r.uncertain) score += 35
        if ("merchant" !in r.uncertain) score += 20
        if ("tanggal" !in r.uncertain) score += 15
        if (r.itemCount > 0) score += 15 + min(r.itemCount, 12) * 2
        if (r.total > 0L && r.itemsSum == r.total) score += 35
        else if ("item" !in r.uncertain && r.itemCount > 0) score += 15
        if (r.paymentMethod != null) score += 5
        // Bonus untuk jumlah baris yang mengandung angka harga valid, agar pass yang membaca lebih lengkap menang.
        val priceLines = lines.count { ReceiptParser.amountsIn(it).isNotEmpty() }
        score += min(priceLines, 15) * 3
        score += min(lines.size, 30)
        return score
    }

    /** Muat bitmap dari URI dengan orientasi EXIF benar dan ukuran sisi panjang di kisaran optimal. */
    private fun loadNormalizedBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sample = 1
        val maxSrc = max(srcW, srcH)
        while (maxSrc / (sample * 2) >= MAX_LONG_EDGE) sample *= 2

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return null

        val exifOrientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val rotated = applyExif(decoded, exifOrientation)
        if (rotated !== decoded) decoded.recycle()

        val longEdge = max(rotated.width, rotated.height)
        val targetScale = when {
            longEdge > MAX_LONG_EDGE -> MAX_LONG_EDGE.toFloat() / longEdge
            longEdge in 300 until MIN_LONG_EDGE -> min(2f, MIN_LONG_EDGE.toFloat() / longEdge)
            else -> 1f
        }
        if (targetScale == 1f) return rotated

        val scaled = Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * targetScale).toInt().coerceAtLeast(1),
            (rotated.height * targetScale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== rotated) rotated.recycle()
        scaled
    }.getOrNull()

    private fun applyExif(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    /**
     * Pass 2: ubah ke grayscale dengan peregangan kontras persentil (auto-levels) + unsharp mask ringan.
     * Sangat membantu untuk struk thermal pudar, latar kertas kekuningan, atau teks agak buram.
     */
    private fun enhanceContrastAndSharpen(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(w * h)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (77 * r + 150 * g + 29 * b) shr 8
            gray[i] = lum
            hist[lum]++
        }

        // Cari titik hitam (persentil 2%) dan titik putih (persentil 96%) agar kertas jadi putih bersih.
        val total = pixels.size
        val lowCut = (total * 0.02f).toInt()
        val highCut = (total * 0.96f).toInt()
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowCut) { pLow = v; break }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highCut) { pHigh = v; break }
        }
        val span = (pHigh - pLow).coerceAtLeast(16)
        for (i in gray.indices) {
            val stretched = ((gray[i] - pLow) * 255 / span).coerceIn(0, 255)
            // Gamma ringan (sedikit gelapkan tinta abu-abu agar lebih tegas)
            gray[i] = if (stretched < 180) (stretched * stretched / 180).coerceIn(0, 255) else stretched
        }

        // Unsharp mask 3×3 ringan untuk mempertegas angka tipis.
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            val up = max(0, y - 1) * w
            val dn = min(h - 1, y + 1) * w
            for (x in 0 until w) {
                val xl = max(0, x - 1)
                val xr = min(w - 1, x + 1)
                val center = gray[row + x]
                val blur = (gray[up + x] + gray[dn + x] + gray[row + xl] + gray[row + xr]) shr 2
                val sharp = (center + ((center - blur) * 3 shr 2)).coerceIn(0, 255)
                out[row + x] = (0xFF shl 24) or (sharp shl 16) or (sharp shl 8) or sharp
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Pass 3: hapus bayangan tidak merata dengan membagi luminansi piksel terhadap peta pencahayaan lokal.
     * Menyelamatkan struk yang setengahnya terkena bayangan tangan/HP atau lampu miring.
     */
    private fun normalizeIllumination(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val bgW = (w / 24).coerceIn(16, 128)
        val bgH = (h / 24).coerceIn(16, 128)

        val small = Bitmap.createScaledBitmap(src, bgW, bgH, true)
        val bgFull = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val srcPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        src.getPixels(srcPx, 0, w, 0, 0, w, h)
        bgFull.getPixels(bgPx, 0, w, 0, 0, w, h)
        bgFull.recycle()

        val out = IntArray(w * h)
        for (i in srcPx.indices) {
            val sc = srcPx[i]
            val bc = bgPx[i]
            val sLum = (77 * ((sc shr 16) and 0xFF) + 150 * ((sc shr 8) and 0xFF) + 29 * (sc and 0xFF)) shr 8
            val bLum = ((77 * ((bc shr 16) and 0xFF) + 150 * ((bc shr 8) and 0xFF) + 29 * (bc and 0xFF)) shr 8).coerceAtLeast(32)
            // Normalisasi terhadap latar lokal + dorong kontras agar teks makin gelap dan kertas putih.
            val norm = (sLum * 255 / bLum).coerceIn(0, 255)
            val contrasted = ((norm - 110) * 255 / 130).coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (contrasted shl 16) or (contrasted shl 8) or contrasted
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }
}
