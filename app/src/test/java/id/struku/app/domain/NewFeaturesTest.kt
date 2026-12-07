package id.struku.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LongReceiptTest {
    @Test fun mergesOverlappingPhotos() {
        val p1 = listOf("INDOMARET", "JL. KALIURANG KM 5", "AQUA 600ML 1 x 3.500 3.500", "ROTI TAWAR 1 x 16.900 16.900")
        val p2 = listOf("roti tawar 1 x 16.900  16.900", "SUSU UHT 1L 2 x 18.500 37.000", "TOTAL 57.400")
        val merged = ReceiptParser.mergePages(listOf(p1, p2))
        assertEquals(6, merged.size)
        val r = ReceiptParser.parse(merged, now = 1_900_000_000_000L)
        assertEquals(57_400L, r.total)
        assertEquals(3, r.itemCount)
        assertFalse("item" in r.uncertain)
    }
}

class TemplatesTest {
    @Test fun jsonRoundTripAndOverride() {
        val json = NotificationTemplates.toJson(NotificationTemplates.bundled)
        assertEquals(NotificationTemplates.bundled, NotificationTemplates.fromJson(json))

        // Templat baru (misalnya dari Remote Config) untuk format yang belum dikenal.
        val custom = listOf(NotificationTemplate("""(?i)anda membayar rp[\d.,]+ kepada (.+?) via""", 0.96f, app = "com.bank.baru"))
        val text = "Anda membayar Rp45.000 kepada Toko Makmur via QRIS"
        val p = NotificationParser.parse(null, text, "com.bank.baru", custom)!!
        assertEquals("Toko Makmur", p.merchant)
        assertEquals(45_000L, p.amount)
        // Templat khusus aplikasi lain tidak dipakai.
        assertFalse(NotificationParser.parse(null, text, "id.dana", custom)!!.matched)
    }

    @Test fun brokenRegexIsSkipped() {
        val list = listOf(NotificationTemplate("(rusak"), NotificationTemplates.bundled.first())
        assertEquals("Kopi Kenangan", NotificationParser.parse(null, "Pembayaran Rp25.000 ke Kopi Kenangan berhasil", null, list)!!.merchant)
    }
}
