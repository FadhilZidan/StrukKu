package id.struku.app.domain

import id.struku.app.data.Source
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private val day = 24 * 3600_000L
    private val now = 1_790_000_000_000L
    private fun tx(m: String, a: Long, daysAgo: Int, cat: String = "makan", income: Boolean = false) = TransactionEntity(
        amount = a, merchant = m, category = cat, timestamp = now - daysAgo * day, source = Source.MANUAL,
        status = Status.CONFIRMED, isIncome = income,
    )

    @Test fun noSuggestionBefore14Days() {
        val l = (0 until 10).map { tx("Kopi", 25_000, it) }
        assertTrue(BudgetAdvisor.suggest(l, emptySet(), now).isEmpty())
    }

    @Test fun suggestsRoundedMonthlyBudget() {
        // 20 hari, Rp30.000 per hari = Rp900.000/bulan -> dibulatkan Rp900.000
        val l = (0 until 20).map { tx("Warung", 30_000, it) } + (0 until 20 step 5).map { tx("Gojek", 20_000, it, "transport") }
        val s = BudgetAdvisor.suggest(l, setOf("transport"), now)
        assertEquals(1, s.size)
        assertEquals("makan", s[0].category)
        assertEquals(900_000L, s[0].limit)
    }

    @Test fun alertsAt80And100() {
        val a = BudgetAdvisor.alerts(mapOf("makan" to 850L, "belanja" to 1200L, "transport" to 100L), mapOf("makan" to 1000L, "belanja" to 1000L, "transport" to 1000L))
        assertEquals(mapOf("makan" to 80, "belanja" to 100), a.associate { it.category to it.level })
    }

    @Test fun detectsMonthlySubscription() {
        val l = listOf(tx("Netflix", 54_990, 65), tx("NETFLIX", 54_990, 35), tx("Netflix", 54_990, 5), tx("Indomaret", 54_000, 3), tx("Indomaret", 20_000, 1))
        val s = SubscriptionDetector.detect(l, now)
        assertEquals(1, s.size)
        assertEquals("bulanan", s[0].periodLabel)
        assertEquals(now - 5 * day + 30 * day, s[0].nextDue)
    }

    @Test fun stoppedSubscriptionIgnored() {
        val l = listOf(tx("Spotify", 54_990, 130), tx("Spotify", 54_990, 100))
        assertTrue(SubscriptionDetector.detect(l, now).isEmpty())
    }

    @Test fun historySearchTextAndAmount() {
        val l = listOf(tx("Kopi Kenangan", 25_000, 1), tx("Kopi Janji Jiwa", 30_000, 2), tx("Bakso", 25_000, 3))
        assertEquals(2, HistoryFilter.apply(l, HistoryFilter.Criteria(query = "kopi")).size)
        assertEquals(listOf("Kopi Kenangan"), HistoryFilter.apply(l, HistoryFilter.Criteria(query = "kopi 25rb")).map { it.merchant })
        assertEquals(2, HistoryFilter.apply(l, HistoryFilter.Criteria(query = "25.000")).size)
    }

    @Test fun splitBillKeepsTotal() {
        val r = SplitBill.split(100_000, 3)
        assertEquals(33_334L, r.myShare)
        assertEquals(66_666L, r.othersOwe)
        assertEquals(100_000L, r.myShare + r.othersOwe)
    }

    @Test fun wrappedRecap() {
        val m = listOf(tx("Kopi", 25_000, 1), tx("Kopi", 25_000, 2), tx("Indomaret", 200_000, 2, "belanja"), tx("Gaji", 5_000_000, 3, "pemasukan", true))
        val r = Wrapped.compute(m, listOf(tx("X", 125_000, 40)), now)
        assertEquals(250_000L, r.total)
        assertEquals("belanja", r.topCategory)
        assertEquals("Kopi", r.topMerchant)
        assertEquals(100, r.vsLastMonthPct)
        assertEquals(4_750_000L, r.saved)
        assertEquals("Raja Minimarket", Wrapped.persona(r))
    }

    @Test fun llmFillsUncertainFieldsOnly() {
        val local = ReceiptParser.Result("Toko", now, 50_000, 2, 50_000, null, setOf("merchant"), .8f, emptyList())
        val llm = LlmJson.parseReceipt("```json\n{\"merchant\":\"Toko Sinar Jaya\",\"total\":50000,\"confidence\":0.9,\"category\":\"belanja\"}\n```")
        val (r, cat) = LlmJson.merge(local, llm, now)
        assertEquals("Toko Sinar Jaya", r.merchant)
        assertTrue(r.uncertain.isEmpty())
        assertEquals("belanja", cat)
    }

    @Test fun llmDisagreementMarksTotal() {
        val local = ReceiptParser.Result("Indomaret", now, 50_000, 2, 50_000, null, emptySet(), .97f, emptyList())
        val (r, _) = LlmJson.merge(local, LlmJson.Receipt(total = 55_000, confidence = .95f), now)
        assertEquals(50_000L, r.total)
        assertTrue("total" in r.uncertain)
    }

    @Test fun llmNotifAndIntent() {
        val p = NotificationParser.Parsed(0, "Pembayaran", .5f, matched = false)
        val n = LlmJson.improve(p, LlmJson.parseNotif("{\"is_payment\":true,\"amount\":42000,\"merchant\":\"Sate Pak Kumis\",\"confidence\":0.95}"))
        assertEquals(42_000L, n.amount)
        assertEquals(.9f, n.confidence, .001f)
        assertNull(LlmJson.parseIntent("bukan json"))
        assertEquals(Assistant.Query.MerchantTotal("Starbucks"), LlmJson.parseIntent("{\"intent\":\"merchant_total\",\"merchant\":\"Starbucks\"}"))
        assertNotNull(LlmJson.parseIntent("{\"intent\":\"category_total\",\"category\":\"transport\"}") as? Assistant.Query.CategoryTotal)
    }
}
