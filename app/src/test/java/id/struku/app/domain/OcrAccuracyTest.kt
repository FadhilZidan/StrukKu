package id.struku.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class OcrAccuracyTest {

    /** Simulasikan kotak teks pada struk yang diputar sebesar [deg] derajat searah jarum jam. */
    private fun rotatedBox(text: String, x: Float, y: Float, w: Float, h: Float, deg: Float): OcrBox {
        val rad = Math.toRadians(deg.toDouble())
        val cx = x + w * 0.5f
        val cy = y + h * 0.5f
        val rx = (cx * cos(rad) - cy * sin(rad)).toFloat()
        val ry = (cx * sin(rad) + cy * cos(rad)).toFloat()
        return OcrBox(
            text = text,
            left = rx - w * 0.5f,
            top = ry - h * 0.5f,
            right = rx + w * 0.5f,
            bottom = ry + h * 0.5f,
            angleDeg = deg,
        )
    }

    @Test fun mergeRowsCompensatesReceiptTilt() {
        // Kemiringan 6 derajat pada lebar 800px menggeser sisi kanan sebesar ~84px (> tinggi baris 32px).
        val deg = 6f
        val boxes = listOf(
            rotatedBox("INDOMARET", 240f, 40f, 220f, 34f, deg),
            rotatedBox("AQUA 600ML", 40f, 120f, 220f, 30f, deg),
            rotatedBox("1", 460f, 120f, 24f, 30f, deg),
            rotatedBox("3,500", 680f, 120f, 110f, 30f, deg),
            rotatedBox("ROTI TAWAR", 40f, 165f, 230f, 30f, deg),
            rotatedBox("1", 460f, 165f, 24f, 30f, deg),
            rotatedBox("16,500", 665f, 165f, 125f, 30f, deg),
            rotatedBox("TOTAL", 40f, 220f, 140f, 32f, deg),
            rotatedBox("20,000", 665f, 220f, 125f, 32f, deg),
        )
        val merged = OcrLayout.mergeRows(boxes)
        assertEquals(
            listOf(
                "INDOMARET",
                "AQUA 600ML   1   3,500",
                "ROTI TAWAR   1   16,500",
                "TOTAL   20,000",
            ),
            merged,
        )
        val parsed = ReceiptParser.parse(merged)
        assertEquals(20_000L, parsed.total)
        assertEquals(2, parsed.itemCount)
        assertFalse("total" in parsed.uncertain)
        assertFalse("item" in parsed.uncertain)
    }

    @Test fun mergeRowsDoesNotMergeVerticallyStackedLinesInSameColumn() {
        val boxes = listOf(
            OcrBox("AQUA 600ML", 40f, 100f, 260f, 126f, 0f),
            OcrBox("ROTI TAWAR", 40f, 118f, 260f, 144f, 0f),
        )
        val merged = OcrLayout.mergeRows(boxes)
        assertEquals(listOf("AQUA 600ML", "ROTI TAWAR"), merged)
    }

    @Test fun normalizesCommonOcrDigitConfusions() {
        val lines = listOf(
            "WARUNG SEDERHANA",
            "26/11/2026 12:30",
            "NASI GORENG   l5.000",
            "AYAM BAKAR    1B.000",
            "ES TEH MANIS   1S.000",
            "T0TAL : 48.000",
        )
        val r = ReceiptParser.parse(lines, now = 1_900_000_000_000L)
        assertEquals(48_000L, r.total)
        assertEquals(3, r.itemCount)
        assertEquals(48_000L, r.itemsSum)
        assertFalse("total" in r.uncertain)
        assertFalse("item" in r.uncertain)
    }

    @Test fun handlesDroppedDecimalBeforeSenAndSpaceThousands() {
        val lines = listOf(
            "BAKERY",
            "CHEESE BREAD   9.50000",
            "TOTAL.   9.50000",
        )
        val r = ReceiptParser.parse(lines)
        assertEquals(9_500L, r.total)
        assertEquals(1, r.itemCount)

        val spaced = ReceiptParser.parse(listOf("KOPI KENANGAN", "LATTE Rp 18 000", "TOTAL : 18 000"))
        assertEquals(18_000L, spaced.total)
        assertEquals(1, spaced.itemCount)
    }

    @Test fun billItemsIgnoresHargaJualAndNormalizesOcr() {
        val lines = listOf(
            "INDOMARET",
            "SARI ROTI TAWAR   1   l6,500   l6,500",
            "INDOMIE GORENG    5    3,1OO   15,5OO",
            "HARGA JUAL :   32,000",
            "TOTAL :   32,000",
            "TUNAI :   50,000",
            "KEMBALIAN :   18,000",
        )
        val p = BillItems.parse(lines)
        assertEquals(2, p.items.size)
        assertEquals(32_000L, p.items.sumOf { it.price })
    }
}
