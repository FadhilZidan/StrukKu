package id.struku.app.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Kotak teks hasil OCR ML Kit dalam koordinat piksel gambar.
 * Dipisahkan ke domain murni Kotlin supaya logika penyusunan baris struk bisa diuji tanpa Android.
 */
data class OcrBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** Sudut kemiringan garis dalam derajat (positif = miring searah jarum jam), opsional. */
    val angleDeg: Float? = null,
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * Menyusun potongan teks OCR menjadi baris struk dari atas ke bawah, kiri ke kanan.
 *
 * Masalah utama ML Kit pada foto struk adalah kemiringan kamera (walau hanya 2–5 derajat):
 * teks nama barang di kiri dan harga di kanan punya posisi Y berbeda cukup jauh sehingga
 * pembandingan `top` atau `centerY` mentah memecah satu baris struk menjadi dua baris
 * atau memasangkan nama dengan harga baris lain.
 *
 * Solusi:
 * 1. Estimasi sudut kemiringan struk (median sudut garis yang cukup panjang, dibatasi ±25°).
 * 2. Putar koordinat pusat tiap kotak sebesar `-sudut` agar baris menjadi horizontal.
 * 3. Kelompokkan ke baris dengan toleransi tinggi adaptif dan cegah penggabungan dua kotak
 *    yang bertumpuk kuat secara horizontal (artinya memang baris atas-bawah, bukan kiri-kanan).
 */
object OcrLayout {

    /**
     * Hitung sudut (derajat) dari 4 titik sudut ML Kit (kiri-atas, kanan-atas, kanan-bawah, kiri-bawah).
     */
    fun angleFromCorners(topLeftX: Float, topLeftY: Float, topRightX: Float, topRightY: Float): Float {
        val dx = topRightX - topLeftX
        val dy = topRightY - topLeftY
        if (dx == 0f && dy == 0f) return 0f
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    fun mergeRows(boxes: List<OcrBox>): List<String> {
        val clean = boxes.filter { it.text.isNotBlank() }
        if (clean.isEmpty()) return emptyList()
        if (clean.size == 1) return listOf(clean[0].text.trim())

        val skewDeg = estimateSkewDeg(clean)
        val pivotX = clean.map { it.centerX }.average().toFloat()
        val pivotY = clean.map { it.centerY }.average().toFloat()
        val rad = Math.toRadians(-skewDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        data class Placed(
            val box: OcrBox,
            val cx: Float,
            val cy: Float,
            val left: Float,
            val right: Float,
            val height: Float,
        )

        val placed = clean.map { b ->
            val dx = b.centerX - pivotX
            val dy = b.centerY - pivotY
            val rx = dx * cosA - dy * sinA + pivotX
            val ry = dx * sinA + dy * cosA + pivotY
            val halfW = b.width * 0.5f
            Placed(b, rx, ry, rx - halfW, rx + halfW, b.height)
        }.sortedWith(compareBy<Placed> { it.cy }.thenBy { it.left })

        class Row(first: Placed) {
            val items = mutableListOf(first)
            var sumY = first.cy
            var sumH = first.height
            val avgY: Float get() = sumY / items.size
            val avgH: Float get() = sumH / items.size

            fun add(p: Placed) {
                items += p
                sumY += p.cy
                sumH += p.height
            }

            /** Cek apakah [p] bertumpuk kuat secara horizontal dengan item yang sudah ada di baris ini. */
            fun overlapsHorizontally(p: Placed): Boolean {
                for (it in items) {
                    val overlap = min(it.right, p.right) - max(it.left, p.left)
                    if (overlap <= 0f) continue
                    val minW = min(it.box.width, p.box.width)
                    if (overlap > minW * 0.55f) return true
                }
                return false
            }
        }

        val rows = mutableListOf<Row>()
        for (p in placed) {
            var bestRow: Row? = null
            var bestDist = Float.MAX_VALUE
            // Cek beberapa baris terakhir karena urutan Y bisa sedikit bergeser antar kolom.
            val startIdx = (rows.size - 4).coerceAtLeast(0)
            for (i in startIdx until rows.size) {
                val r = rows[i]
                val dist = abs(p.cy - r.avgY)
                val tol = max(min(p.height, r.avgH) * 0.6f, max(p.height, r.avgH) * 0.48f)
                if (dist <= tol && dist < bestDist && !r.overlapsHorizontally(p)) {
                    bestDist = dist
                    bestRow = r
                }
            }
            if (bestRow != null) bestRow.add(p) else rows += Row(p)
        }

        return rows
            .sortedBy { it.avgY }
            .map { r ->
                r.items
                    .sortedBy { it.left }
                    .joinToString("   ") { it.box.text.trim() }
            }
    }

    private fun estimateSkewDeg(boxes: List<OcrBox>): Float {
        // Ambil sudut dari kotak yang cukup lebar (lebih stabil daripada kotak 1–2 karakter).
        val wide = boxes.filter { it.angleDeg != null && it.width > it.height * 1.5f }
            .mapNotNull { it.angleDeg }
            .filter { abs(it) <= 25f }
            .sorted()
        val candidates = wide.ifEmpty {
            boxes.mapNotNull { it.angleDeg }.filter { abs(it) <= 25f }.sorted()
        }
        if (candidates.isEmpty()) return 0f
        val median = candidates[candidates.size / 2]
        // Abaikan kemiringan sangat kecil (< 0.4°) agar tidak menambah noise pembulatan.
        return if (abs(median) < 0.4f) 0f else median
    }
}
