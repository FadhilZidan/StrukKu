package id.struku.app.domain

import id.struku.app.data.Source
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.Ask.Metric
import id.struku.app.domain.Ask.PKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class AskTest {
    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private fun at(s: String) = fmt.parse(s)!!.time
    // Sabtu, 28 November 2026 siang.
    private val now = at("2026-11-28 13:00")
    private val merchants = listOf("Kopi Senja", "Indomaret", "GoRide", "Netflix", "Bakso Pak Man", "Gaji")

    private fun tx(m: String, c: String, a: Long, ts: String, income: Boolean = false) = TransactionEntity(
        amount = a, merchant = m, category = c, timestamp = at(ts), source = Source.MANUAL, status = Status.CONFIRMED, isIncome = income,
    )

    private val data = Ask.Data(
        listOf(
            tx("Kopi Senja", "makan", 28_000, "2026-11-27 08:00"),
            tx("Kopi Senja", "makan", 28_000, "2026-11-20 08:00"),
            tx("Kopi Senja", "makan", 28_000, "2026-11-03 08:00"),
            tx("Indomaret", "belanja", 87_400, "2026-11-27 19:00"),
            tx("GoRide", "transport", 18_000, "2026-11-24 07:30"),
            tx("Bakso Pak Man", "makan", 119_600, "2026-11-28 12:00"),
            tx("Gaji", "pemasukan", 7_000_000, "2026-11-01 09:00", income = true),
            tx("Indomaret", "belanja", 50_000, "2026-10-15 19:00"),
            tx("Kopi Senja", "makan", 28_000, "2026-10-15 08:00"),
        ),
        budgets = mapOf("makan" to 1_200_000L, "belanja" to 100_000L),
        now = now,
    )

    private fun p(q: String) = Ask.parse(q, merchants, now)

    @Test fun understandsEverydayLanguage() {
        p("kmrn abis brp").let { assertEquals(Metric.TOTAL, it.metric); assertEquals(PKind.YESTERDAY, it.period.kind) }
        p("pengluaran minggu lalu berapa ya").let { assertEquals(Metric.TOTAL, it.metric); assertEquals(PKind.LAST_WEEK, it.period.kind) }
        p("Bulan ini paling boros di mana, ya?").let { assertEquals(Metric.TOP_CATEGORY, it.metric); assertEquals(PKind.THIS_MONTH, it.period.kind) }
        p("Total ojol bulan ini?").let { assertEquals(Metric.TOTAL, it.metric); assertEquals("transport", it.category) }
        p("brp x ke kopi senja bln ini").let { assertEquals(Metric.COUNT, it.metric); assertEquals("Kopi Senja", it.merchant) }
        p("anggaran makan masih aman ga").let { assertEquals(Metric.BUDGET, it.metric); assertEquals("makan", it.category) }
        p("Dibanding bulan lalu?").let { assertEquals(Metric.COMPARE, it.metric); assertEquals(PKind.THIS_MONTH, it.period.kind) }
        p("kemarin beli apa aja").let { assertEquals(Metric.LIST, it.metric); assertEquals(PKind.YESTERDAY, it.period.kind) }
        p("langgnan apa aja").let { assertEquals(Metric.SUBSCRIPTIONS, it.metric) }
        p("gimana biar hemat").let { assertEquals(Metric.TIPS, it.metric) }
        p("transaksi paling mahal bulan lalu").let { assertEquals(Metric.BIGGEST, it.metric); assertEquals(PKind.LAST_MONTH, it.period.kind) }
        p("rata2 jajan sehari").let { assertEquals(Metric.AVERAGE, it.metric); assertEquals("makan", it.category) }
        p("7 hari terakhir habis berapa").let { assertEquals(PKind.LAST_DAYS, it.period.kind); assertEquals(7, it.period.days) }
        p("pengeluaran oktober").let { assertEquals(PKind.MONTH, it.period.kind); assertEquals(9, it.period.month); assertEquals(2026, it.period.year) }
        p("sisa uang bulan ini").let { assertEquals(Metric.SAVED, it.metric) }
        p("gajian bulan ini dapet brp").let { assertEquals(Metric.INCOME, it.metric) }
        p("paling sering jajan di mana").let { assertEquals(Metric.TOP_MERCHANT, it.metric) }
        p("halo").let { assertEquals(Metric.HELP, it.metric) }
        p("kopi senaj bulan ini").let { assertEquals("Kopi Senja", it.merchant) }
    }

    @Test fun answersWithLocalNumbers() {
        val a = Ask.answer(p("kmrn abis brp"), data)
        assertTrue(a.text, a.text.contains("Rp115.400") && a.text.contains("2 transaksi"))
        val top = Ask.answer(p("bulan ini paling boros di mana"), data)
        assertTrue(top.text, top.text.startsWith("Paling boros bulan ini di Makan & minum: Rp203.600"))
        val count = Ask.answer(p("berapa kali ke kopi senja bulan ini"), data)
        assertTrue(count.text, count.text.contains("3 kali") && count.text.contains("Rp84.000"))
        val cmp = Ask.answer(p("dibanding bulan lalu gimana"), data)
        assertTrue(cmp.text, cmp.text.contains("naik"))
        val budget = Ask.answer(p("anggaran belanja aman ga"), data)
        assertTrue(budget.text, budget.text.contains("hampir habis") && budget.text.contains("87%"))
        val saved = Ask.answer(p("sisa uang bulan ini"), data)
        assertTrue(saved.text, saved.text.contains("Rp6.691.000"))
        val week = Ask.answer(p("minggu ini habis berapa"), data)
        // Minggu ini = Senin 23 – Minggu 29 Nov.
        assertTrue(week.text, week.text.contains("Rp253.000"))
        val oct = Ask.answer(p("oktober berapa"), data)
        assertTrue(oct.text, oct.text.contains("Rp78.000"))
    }

    @Test fun geminiIntentParsed() {
        val s = Ask.fromJson("```json\n{\"metric\":\"count\",\"period\":\"last_week\",\"merchant\":\"kopi senja\"}\n```", merchants, now)!!
        assertEquals(Metric.COUNT, s.metric)
        assertEquals(PKind.LAST_WEEK, s.period.kind)
        assertEquals("Kopi Senja", s.merchant)
        val m = Ask.fromJson("{\"metric\":\"total\",\"period\":\"month\",\"month\":10,\"year\":2026,\"category\":\"makan\"}", merchants, now)!!
        assertEquals(9, m.period.month)
        assertEquals("makan", m.category)
        assertEquals(Metric.UNKNOWN, Ask.fromJson("{\"metric\":\"apa\"}", merchants, now)!!.metric)
        assertNull(Ask.fromJson("bukan json", merchants, now))
    }
}
