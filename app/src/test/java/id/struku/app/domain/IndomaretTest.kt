package id.struku.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class IndomaretTest {
    @Test fun singleItemRealLayout() {
        val lines = listOf(
            "INDOMARET",
            "PT. INDOMARCO PRIMA",
            "JL. KALIURANG KM 5 NO 12",
            "NPWP 01.337.994.6-092.000",
            "TELP 0274 123456",
            "26.11.26-19:42 2.4.11 KSR 02/AGUS",
            "AQUA 600ML        1    3,500    3,500",
            "HARGA JUAL :               3,500",
            "TOTAL :                    3,500",
            "TUNAI :                    5,000",
            "KEMBALIAN :                1,500",
            "PPN :                        347",
            "TERIMA KASIH",
        )
        val r = ReceiptParser.parse(lines)
        assertEquals(3_500L, r.total)
        assertEquals(1, r.itemCount)
        assertFalse("item" in r.uncertain)
    }

    @Test fun duplicatedPriceLineDropped() {
        // OCR kadang membaca harga dua kali di baris terpisah dengan sisa huruf.
        val lines = listOf("INDOMARET", "26.11.2026 19:42", "INDOMIE GORENG 1 3.100 3.100", "Rp 3.100 A", "TOTAL 3.100")
        val r = ReceiptParser.parse(lines)
        assertEquals(1, r.itemCount)
    }

    @Test fun sampleStillSix() {
        assertEquals(6, ReceiptParser.parse(ReceiptParser.SAMPLE).itemCount)
    }
}
