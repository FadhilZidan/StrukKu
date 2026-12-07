package id.struku.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitItemsTest {
    @Test fun parsesBaksoReceipt() {
        val p = BillItems.parse(BillItems.SAMPLE)
        assertEquals(listOf("Bakso Urat Jumbo", "Mie Ayam Bakso", "Es Teh Manis", "Kerupuk"), p.items.map { it.name })
        assertEquals(listOf(56_000L, 22_000L, 18_000L, 8_000L), p.items.map { it.price })
        assertEquals(listOf(2, 1, 3, 1), p.items.map { it.qty })
        assertEquals(10_400L, p.tax)
        assertEquals(5_200L, p.service)
    }

    @Test fun parsesIndomaretSample() {
        val p = BillItems.parse(ReceiptParser.SAMPLE)
        assertEquals(6, p.items.size)
        // Struk contoh memang 86.400 di baris barang (total cetak 87.400).
        assertEquals(86_400L, p.items.sumOf { it.price })
        assertEquals("Susu Uht 1l", p.items[2].name)
        assertEquals(2, p.items[2].qty)
    }

    @Test fun nameOnOneLinePriceOnNext() {
        val p = BillItems.parse(listOf("NASI GORENG SPESIAL", "2 x 25.000      50.000", "TOTAL 50.000"))
        assertEquals(1, p.items.size)
        assertEquals("Nasi Goreng Spesial", p.items[0].name)
        assertEquals(50_000L, p.items[0].price)
        assertEquals(2, p.items[0].qty)
    }

    @Test fun perItemSplitWithProportionalTaxSumsToTotal() {
        val base = BillItems.billFrom(BillItems.SAMPLE, 119_600)
        // Kamu: bakso urat; Dimas: mie ayam; Sari: kerupuk; es teh bertiga.
        val items = base.items.mapIndexed { i, it ->
            it.copy(people = when (i) { 0 -> listOf(0); 1 -> listOf(1); 2 -> listOf(0, 1, 2); else -> listOf(2) })
        }
        val bill = base.copy(items = items, people = listOf("Kamu", "Dimas", "Sari"))
        val s = ItemSplit.compute(bill)
        assertEquals(119_600L, s.sumOf { it.total })
        assertEquals(listOf(62_000L, 28_000L, 14_000L), s.map { it.subtotal })
        // 15.600 pajak+service: 62/104, 28/104, 14/104.
        assertEquals(listOf(9_300L, 4_200L, 2_100L), s.map { it.extra })
        assertEquals(32_200L, s[1].total)
        val msg = ItemSplit.message(bill, s[1], "Bakso Pak Man", "28 Nov")
        assertTrue(msg, msg.contains("Halo Dimas"))
        assertTrue(msg, msg.contains("Es Teh Manis (bagi 3)  Rp6.000"))
        assertTrue(msg, msg.contains("*Total: Rp32.200*"))
    }

    @Test fun unassignedItemsAreSharedByEveryone() {
        val bill = Bill(listOf(BillItem("Pizza", 100_001)), total = 100_001, people = listOf("Kamu", "A", "B"))
        val s = ItemSplit.compute(bill)
        assertEquals(listOf(33_335L, 33_333L, 33_333L), s.map { it.total })
    }

    @Test fun roundingRemainderStaysExact() {
        val bill = Bill(
            listOf(BillItem("A", 10_000, people = listOf(0)), BillItem("B", 10_000, people = listOf(1)), BillItem("C", 10_000, people = listOf(2))),
            tax = 1_001, people = listOf("Kamu", "X", "Y"),
        )
        val s = ItemSplit.compute(bill)
        assertEquals(31_001L, s.sumOf { it.total })
        assertEquals(listOf(10_334L, 10_334L, 10_333L), s.map { it.total })
    }

    @Test fun discountReducesShares() {
        val bill = Bill(listOf(BillItem("A", 30_000, people = listOf(0)), BillItem("B", 10_000, people = listOf(1))), discount = 4_000, people = listOf("Kamu", "X"))
        val s = ItemSplit.compute(bill)
        assertEquals(listOf(27_000L, 9_000L), s.map { it.total })
    }

    @Test fun encodeDecodeRoundTrip() {
        val bill = Bill(listOf(BillItem("Es Teh", 6_000, 1, listOf(0, 2))), tax = 600, total = 6_600, people = listOf("Kamu", "Dimas", "Sari"))
        val back = ItemSplit.decode(ItemSplit.encode(bill))
        assertNotNull(back)
        assertEquals(bill, back)
        assertEquals(null, ItemSplit.decode(""))
        assertEquals(null, ItemSplit.decode("{rusak"))
    }
}
