package id.struku.app.domain

import id.struku.app.data.Source
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountParserTest {
    @Test fun formatsPRD() {
        assertEquals(25_000L, AmountParser.findNumeric("kopi 25k")?.amount)
        assertEquals(5_000L, AmountParser.findNumeric("parkir 5rb")?.amount)
        assertEquals(25_000L, AmountParser.findNumeric("makan 25.000")?.amount)
        assertEquals(1_500_000L, AmountParser.findNumeric("sewa 1,5jt")?.amount)
        assertEquals(7_000_000L, AmountParser.findNumeric("+gaji 7jt")?.amount)
    }

    @Test fun words() {
        assertEquals(25_000L, AmountParser.findWords("bensin dua puluh lima ribu")?.first)
        assertEquals(15_000L, AmountParser.findWords("lima belas ribu")?.first)
        assertEquals(250_000L, AmountParser.findWords("dua ratus lima puluh ribu")?.first)
        assertEquals(1_500_000L, AmountParser.findWords("satu juta lima ratus ribu")?.first)
        assertEquals(11_000L, AmountParser.findWords("sebelas ribu")?.first)
        assertEquals(100_000L, AmountParser.findWords("seratus ribu")?.first)
    }
}

class FreeTextParserTest {
    @Test fun twoItems() {
        val r = FreeTextParser.parse("kopi 25k, parkir 5rb")
        assertEquals(2, r.size)
        assertEquals("Kopi", r[0].description)
        assertEquals(25_000L, r[0].amount)
        assertEquals(Categories.MAKAN, r[0].category)
        assertEquals("Parkir", r[1].description)
        assertEquals(Categories.TRANSPORT, r[1].category)
    }

    @Test fun wordsAndIncome() {
        val r = FreeTextParser.parse("bensin dua puluh lima ribu")
        assertEquals(1, r.size)
        assertEquals("Bensin", r[0].description)
        assertEquals(25_000L, r[0].amount)
        val g = FreeTextParser.parse("+gaji 7jt").single()
        assertTrue(g.isIncome)
        assertEquals(7_000_000L, g.amount)
    }

    @Test fun voiceStyle() {
        val r = FreeTextParser.parse("tadi beli bakso 15rb sama es teh 5rb")
        assertEquals(listOf("Bakso", "Es teh"), r.map { it.description })
    }
}

class ReceiptParserTest {
    @Test fun sampleIndomaret() {
        val r = ReceiptParser.parse(ReceiptParser.SAMPLE, now = 1_900_000_000_000L)
        assertEquals("Indomaret Jl. Kaliurang", r.merchant)
        assertEquals(87_400L, r.total)
        assertEquals(6, r.itemCount)
        assertEquals(86_400L, r.itemsSum) // sengaja selisih Rp1.000, seperti di desain
        assertEquals("QRIS", r.paymentMethod)
        assertTrue("item" in r.uncertain)
        assertTrue("tanggal" !in r.uncertain)
    }

    @Test fun decimalsAndSubtotal() {
        val lines = listOf("ALFAMART", "01/11/26 08:15", "SUBTOTAL 50.000,00", "TOTAL 45.000,00", "TUNAI 50.000", "KEMBALI 5.000")
        val r = ReceiptParser.parse(lines, now = 1_900_000_000_000L)
        assertEquals(45_000L, r.total)
        assertEquals("Tunai", r.paymentMethod)
    }

    @Test fun futureDateIsDoubtful() {
        val r = ReceiptParser.parse(listOf("WARUNG", "01.01.2099", "TOTAL 10.000"), now = 1_800_000_000_000L)
        assertTrue("tanggal" in r.uncertain)
    }
}

class NotificationParserTest {
    @Test fun gopay() {
        val p = NotificationParser.parse("GoPay", "Pembayaran Rp25.000 ke Kopi Kenangan berhasil")
        assertNotNull(p); p!!
        assertEquals(25_000L, p.amount)
        assertEquals("Kopi Kenangan", p.merchant)
    }

    @Test fun dana() {
        val p = NotificationParser.parse(null, "Kamu berhasil bayar Rp87.400 ke Indomaret Kaliurang")!!
        assertEquals(87_400L, p.amount)
        assertEquals("Indomaret Kaliurang", p.merchant)
    }

    @Test fun bcaUppercase() {
        val p = NotificationParser.parse("BCA", "Transaksi QRIS Rp 18.000 di WARUNG BU SRI")!!
        assertEquals(18_000L, p.amount)
        assertEquals("Warung Bu Sri", p.merchant)
    }

    @Test fun ignoresOtpPromoAndIncoming() {
        assertNull(NotificationParser.parse("OVO", "Kode OTP kamu 123456. Jangan berikan ke siapa pun"))
        assertNull(NotificationParser.parse("ShopeePay", "Promo! Cashback hingga Rp50.000 untuk pembayaran QRIS"))
        assertNull(NotificationParser.parse("DANA", "Kamu menerima Rp100.000 dari Budi"))
        assertNull(NotificationParser.parse("BCA", "Transfer masuk Rp500.000 dari Andi"))
        assertNull(NotificationParser.parse("GoPay", "Top up berhasil Rp100.000"))
        assertNull(NotificationParser.parse("OVO", "Voucher diskon Rp20.000 untuk kamu"))
    }

    @Test fun idrAndCompletedPaymentWithVoucherOrDiterima() {
        val idr = NotificationParser.parse("BCA", "Transaksi QRIS IDR 50,000.00 di KOPI KENANGAN")
        assertNotNull(idr); idr!!
        assertEquals(50_000L, idr.amount)
        assertEquals("Kopi Kenangan", idr.merchant)

        val diterima = NotificationParser.parse("GoPay", "Pembayaran Rp25.000 ke Kopi Kenangan telah diterima")
        assertNotNull(diterima); diterima!!
        assertEquals(25_000L, diterima.amount)
        assertEquals("Kopi Kenangan", diterima.merchant)

        val voucher = NotificationParser.parse("ShopeePay", "Pembayaran Rp45.000 ke Indomaret berhasil. Pakai voucher Rp5.000")
        assertNotNull(voucher); voucher!!
        assertEquals(45_000L, voucher.amount)
        assertEquals("Indomaret", voucher.merchant)
    }

    @Test fun notificationAppsAliases() {
        assertEquals("GoPay", id.struku.app.data.NotificationApps.byPackage("com.gojek.gopay")?.name)
        assertEquals("ShopeePay", id.struku.app.data.NotificationApps.byPackage("com.shopeepay.id")?.name)
        assertEquals("BCA", id.struku.app.data.NotificationApps.byPackage("com.bca.mybca.omni.android")?.name)
        assertTrue(id.struku.app.data.NotificationApps.isAllowed("com.gojek.gopay", setOf("com.gojek.app")))
        assertTrue(id.struku.app.data.NotificationApps.isAllowed("com.bca.mybca.omni.android", id.struku.app.data.NotificationApps.defaultSelected))
    }
}

class RedactorTest {
    @Test fun masksSensitive() {
        val r = Redactor.redact("Kartu 4111 1111 1111 1111 telp 081234567890 rek 1234567890")
        assertTrue(!r.contains("4111"))
        assertTrue(!r.contains("081234567890"))
        assertTrue(!r.contains("1234567890"))
    }
}

class AssistantTest {
    private fun t(m: String, c: String, a: Long) = TransactionEntity(
        amount = a, merchant = m, category = c, timestamp = 0, source = Source.MANUAL, status = Status.CONFIRMED,
    )

    @Test fun topCategory() {
        val month = listOf(t("Kopi Kenangan", "makan", 25_000), t("Kopi Kenangan", "makan", 25_000), t("Parkir", "transport", 5_000))
        val a = Assistant.answer("Bulan ini paling boros di mana?", month, emptyList())
        assertTrue(a.text, a.text.startsWith("Paling besar di Makan & minum"))
        assertEquals("Kopi Kenangan, 2 kali" to 50_000L, a.breakdown.first())
    }

    @Test fun compare() {
        val a = Assistant.answer("Dibanding bulan lalu?", listOf(t("A", "makan", 112_000)), listOf(t("B", "makan", 100_000)))
        assertTrue(a.text, a.text.startsWith("Naik"))
        assertTrue(a.text, a.text.contains("12%"))
    }
}
