package id.struku.app.domain

import id.struku.app.data.TransactionEntity

/**
 * Asisten tanya jawab (v1.1, Premium). Sesuai PRD, angka TIDAK pernah dihitung oleh LLM:
 * pertanyaan diubah menjadi kueri terstruktur, kueri dijalankan di data lokal, lalu jawaban dirangkai.
 *
 * Di MVP, langkah "pertanyaan -> kueri" memakai pencocokan kata kunci. Ganti [toQuery] dengan
 * panggilan LLM (output JSON {periode, kategori, merchant, agregasi}) saat cloud siap.
 */
object Assistant {

    sealed interface Query {
        data object TopCategory : Query
        data object CompareLastMonth : Query
        data class CategoryTotal(val category: Category) : Query
        data object Subscriptions : Query
        data class MerchantTotal(val merchant: String) : Query
        data object MonthTotal : Query
        data object Unknown : Query
    }

    data class Answer(val text: String, val breakdown: List<Pair<String, Long>> = emptyList())

    fun toQuery(q: String): Query {
        val t = q.lowercase()
        return when {
            listOf("boros", "paling besar", "terbesar", "paling banyak").any { it in t } -> Query.TopCategory
            listOf("bulan lalu", "banding", "dibanding").any { it in t } -> Query.CompareLastMonth
            listOf("langganan", "berulang", "netflix", "spotify").any { it in t } -> Query.Subscriptions
            listOf("ojol", "transport", "bensin", "parkir", "gojek", "grab").any { it in t } -> Query.CategoryTotal(Categories.TRANSPORT)
            listOf("makan", "kopi", "jajan").any { it in t } -> Query.CategoryTotal(Categories.MAKAN)
            listOf("belanja", "indomaret", "alfamart").any { it in t } -> Query.CategoryTotal(Categories.BELANJA)
            listOf("total", "berapa", "habis").any { it in t } -> Query.MonthTotal
            else -> Query.Unknown
        }
    }

    fun answer(q: String, thisMonth: List<TransactionEntity>, lastMonth: List<TransactionEntity>): Answer =
        answer(toQuery(q), thisMonth, lastMonth)

    /** [history] dipakai untuk mendeteksi langganan (beberapa bulan terakhir). */
    fun answer(
        query: Query,
        thisMonth: List<TransactionEntity>,
        lastMonth: List<TransactionEntity>,
        history: List<TransactionEntity> = thisMonth + lastMonth,
        now: Long = System.currentTimeMillis(),
    ): Answer {
        val exp = thisMonth.filter { !it.isIncome }
        val total = exp.sumOf { it.amount }
        if (exp.isEmpty() && query !is Query.CompareLastMonth && query !is Query.Subscriptions) {
            return Answer("Belum ada pengeluaran terkonfirmasi bulan ini. Coba scan struk atau ketik transaksi dulu.")
        }
        return when (query) {
            Query.TopCategory -> {
                val byCat = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
                val (cat, sum) = byCat.maxBy { it.value }
                val pct = if (total > 0) sum * 100 / total else 0
                val merchants = exp.filter { it.category == cat }.groupBy { it.merchant }
                    .map { (m, l) -> "$m, ${l.size} kali" to l.sumOf { it.amount } }
                    .sortedByDescending { it.second }.take(3)
                Answer("Paling besar di ${Categories.byId(cat).label}, ${Rupiah.format(sum)}, atau $pct% dari pengeluaranmu.", merchants)
            }
            Query.CompareLastMonth -> {
                val last = lastMonth.filter { !it.isIncome }.sumOf { it.amount }
                if (last == 0L) Answer("Belum ada data bulan lalu untuk dibandingkan. Bulan ini sejauh ini ${Rupiah.format(total)}.")
                else {
                    val diff = total - last
                    val pct = kotlin.math.abs(diff) * 100 / last
                    val dir = if (diff >= 0) "Naik" else "Turun"
                    Answer("$dir ${Rupiah.format(kotlin.math.abs(diff))} ($pct%) dari bulan lalu (${Rupiah.format(last)}).")
                }
            }
            is Query.CategoryTotal -> {
                val l = exp.filter { it.category == query.category.id }
                Answer(
                    "Total ${query.category.label} bulan ini ${Rupiah.format(l.sumOf { it.amount })} dari ${l.size} transaksi.",
                    l.groupBy { it.merchant }.map { (m, x) -> m to x.sumOf { it.amount } }.sortedByDescending { it.second }.take(3),
                )
            }
            Query.Subscriptions -> {
                val subs = SubscriptionDetector.detect(history, now)
                if (subs.isNotEmpty()) Answer(
                    "Terdeteksi ${subs.size} pembayaran rutin, sekitar ${Rupiah.format(subs.sumOf { it.monthlyCost })} per bulan.",
                    subs.map { "${it.merchant} · ${it.periodLabel}" to it.amount },
                ) else {
                    val l = exp.filter { it.category == Categories.TAGIHAN.id }
                    if (l.isEmpty()) Answer("Belum ada tagihan atau langganan rutin yang terdeteksi.")
                    else Answer(
                        "Ada ${l.map { it.merchant }.distinct().size} tagihan dan langganan bulan ini, total ${Rupiah.format(l.sumOf { it.amount })}.",
                        l.groupBy { it.merchant }.map { (m, x) -> m to x.sumOf { it.amount } },
                    )
                }
            }
            is Query.MerchantTotal -> {
                val k = SubscriptionDetector.key(query.merchant)
                val l = exp.filter { SubscriptionDetector.key(it.merchant).contains(k) }
                if (l.isEmpty()) Answer("Belum ada transaksi ${query.merchant} bulan ini.")
                else Answer("Bulan ini ${l.size} kali di ${l.first().merchant}, total ${Rupiah.format(l.sumOf { it.amount })}.")
            }
            Query.MonthTotal -> Answer("Pengeluaran bulan ini ${Rupiah.format(total)} dari ${exp.size} transaksi.")
            Query.Unknown -> Answer(
                "Aku belum paham pertanyaan itu. Coba tanya: \"Bulan ini paling boros di mana?\", \"Dibanding bulan lalu?\", atau \"Total ojol bulan ini?\""
            )
        }
    }
}
