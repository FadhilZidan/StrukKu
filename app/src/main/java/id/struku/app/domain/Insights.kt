package id.struku.app.domain

import id.struku.app.data.Source
import id.struku.app.data.TransactionEntity
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

private const val DAY = 24 * 60 * 60 * 1000L

/** Saran anggaran otomatis (F-08) dan peringatan 80% / 100%. */
object BudgetAdvisor {
    data class Suggestion(val category: String, val limit: Long, val avgMonthly: Long)
    data class Alert(val category: String, val level: Int, val spent: Long, val limit: Long) {
        /** Kunci unik per bulan agar satu peringatan tidak dikirim berulang. */
        fun key(monthKey: String) = "$monthKey:$category:$level"
    }

    /** Minimal 14 hari data sebelum StruKu berani menyarankan angka. */
    const val MIN_DAYS = 14

    fun dataDays(txs: List<TransactionEntity>, now: Long): Int {
        val first = txs.minOfOrNull { it.timestamp } ?: return 0
        return ((now - first) / DAY).toInt() + 1
    }

    /**
     * Rata-rata pengeluaran per hari tiap kategori dikali 30, dibulatkan ke atas ke Rp50.000.
     * Kategori yang sudah punya anggaran dilewati. Hanya kategori dengan minimal 3 transaksi.
     */
    fun suggest(txs: List<TransactionEntity>, existing: Set<String>, now: Long): List<Suggestion> {
        val exp = txs.filter { !it.isIncome && it.timestamp <= now }
        val days = dataDays(exp, now)
        if (days < MIN_DAYS) return emptyList()
        return exp.groupBy { it.category }
            .filter { (cat, l) -> cat !in existing && l.size >= 3 }
            .map { (cat, l) ->
                val monthly = (l.sumOf { it.amount }.toDouble() / days * 30).roundToLong()
                Suggestion(cat, roundUp(monthly, 50_000), monthly)
            }
            .sortedByDescending { it.avgMonthly }
    }

    fun roundUp(v: Long, step: Long): Long = (ceil(v.toDouble() / step).toLong() * step).coerceAtLeast(step)

    /** Kategori yang melewati 80% atau 100% anggaran bulan ini. Hanya level tertinggi yang dilaporkan. */
    fun alerts(spentBy: Map<String, Long>, budgets: Map<String, Long>): List<Alert> =
        budgets.mapNotNull { (cat, limit) ->
            if (limit <= 0) return@mapNotNull null
            val s = spentBy[cat] ?: 0L
            when {
                s > limit -> Alert(cat, 100, s, limit)
                s * 10 >= limit * 8 -> Alert(cat, 80, s, limit)
                else -> null
            }
        }
}

/** Deteksi langganan dan tagihan rutin dari pola transaksi (Could-have PRD). */
object SubscriptionDetector {
    data class Subscription(
        val merchant: String,
        val amount: Long,
        val periodDays: Int,
        val lastPaid: Long,
        val nextDue: Long,
        val count: Int,
        val kind: Kind = Kind.OTHER,
        /** Baru sekali tercatat, dikenali dari nama layanan langganan / paylater; jadwal berikutnya perkiraan. */
        val estimated: Boolean = false,
    ) {
        val monthlyCost: Long get() = if (periodDays <= 8) amount * 52 / 12 else if (periodDays >= 300) amount / 12 else amount
        val periodLabel: String get() = when {
            periodDays <= 8 -> "mingguan"
            periodDays >= 300 -> "tahunan"
            else -> "bulanan"
        }
    }

    fun key(merchant: String) = merchant.lowercase().replace(Regex("[^a-z0-9]"), "")

    enum class Kind(val label: String) {
        STREAMING("Streaming"), MUSIC("Musik"), PAYLATER("Paylater & cicilan"), APP("Aplikasi & cloud"),
        BILL("Tagihan rumah"), OTHER("Rutin"),
    }

    private val kinds = listOf(
        Kind.PAYLATER to Regex("(?i)(pay\\s*later|paylater|spaylater|kredivo|akulaku|indodana|atome|home\\s*credit|kredit\\s*plus|julo|cicilan|angsuran|installment)"),
        Kind.STREAMING to Regex("(?i)(netflix|disney|hotstar|vidio|prime\\s*video|viu|wetv|iqiyi|hbo|max\\b|catchplay|youtube\\s*premium|mola)"),
        Kind.MUSIC to Regex("(?i)(spotify|joox|apple\\s*music|youtube\\s*music|resso|langit\\s*musik)"),
        Kind.APP to Regex("(?i)(icloud|google\\s*(one|play|storage)|chatgpt|openai|claude|canva|microsoft\\s*365|office\\s*365|dropbox|adobe|duolingo|zoom|notion)"),
        Kind.BILL to Regex("(?i)(\\bpln\\b|token\\s*listrik|pdam|indihome|biznet|first\\s*media|myrepublic|bpjs|telkomsel\\s*halo|xl\\s*prioritas|iuran|kos\\b|kost\\b)"),
    )

    /** Jenis langganan dari nama merchant (Netflix = streaming, Kredivo = paylater, ...). */
    fun kind(merchant: String): Kind = kinds.firstOrNull { it.second.containsMatchIn(merchant) }?.first ?: Kind.OTHER

    /**
     * Merchant yang sama, nominal hampir sama (selisih maks 10%), dan jarak pembayaran teratur:
     * mingguan (6–8 hari), bulanan (26–35 hari), atau tahunan (350–380 hari).
     */
    fun detect(txs: List<TransactionEntity>, now: Long): List<Subscription> =
        txs.filter { !it.isIncome && it.amount > 0 }
            .groupBy { key(it.merchant) }
            .filterKeys { it.isNotBlank() }
            .mapNotNull { (_, l) -> l.sortedBy { it.timestamp }.let { fromGroup(it, now) ?: known(it, now) } }
            .sortedBy { it.nextDue }

    private fun fromGroup(l: List<TransactionEntity>, now: Long): Subscription? {
        if (l.size < 2) return null
        val last = l.last()
        // Ambil rangkaian terbaru dengan nominal mirip dengan pembayaran terakhir.
        val similar = l.filter { abs(it.amount - last.amount) * 10 <= last.amount }
        if (similar.size < 2) return null
        val gaps = similar.zipWithNext { a, b -> ((b.timestamp - a.timestamp) / DAY).toInt() }
        val period = gaps.sorted()[gaps.size / 2]
        val window = when (period) {
            in 6..8 -> 6..8
            in 26..35 -> 26..35
            in 350..380 -> 350..380
            else -> return null
        }
        if (gaps.count { it in window } * 10 < gaps.size * 7) return null
        // Belanja harian di minimarket bukan langganan: mingguan butuh minimal 3 kali.
        if (window.first == 6 && similar.size < 3) return null
        val next = last.timestamp + period * DAY
        // Sudah lewat dua periode tanpa pembayaran baru: anggap sudah berhenti.
        if (now - last.timestamp > period * 2L * DAY) return null
        return Subscription(last.merchant, last.amount, period, last.timestamp, next, similar.size, kind(last.merchant))
    }

    /** Layanan langganan / paylater yang dikenal, cukup sekali bayar dalam 35 hari terakhir: anggap bulanan. */
    private fun known(l: List<TransactionEntity>, now: Long): Subscription? {
        val last = l.last()
        val k = kind(last.merchant)
        if (k == Kind.OTHER || k == Kind.BILL && l.size < 2) return null
        if (now - last.timestamp > 35 * DAY) return null
        return Subscription(last.merchant, last.amount, 30, last.timestamp, last.timestamp + 30 * DAY, l.size, k, estimated = true)
    }
}

/** Filter riwayat transaksi: kata kunci, kategori, sumber, jenis. */
object HistoryFilter {
    enum class Kind { ALL, EXPENSE, INCOME }

    data class Criteria(
        val query: String = "",
        val category: String? = null,
        val source: Source? = null,
        val kind: Kind = Kind.ALL,
    )

    fun apply(txs: List<TransactionEntity>, c: Criteria): List<TransactionEntity> {
        // "kopi 25rb" = merchant mengandung "kopi" DAN nominal Rp25.000.
        val num = AmountParser.findNumeric(c.query)?.takeIf { it.amount >= 100 }
        val text = if (num != null) c.query.removeRange(num.range) else c.query
        val terms = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        return txs.filter { t ->
            (c.category == null || t.category == c.category) &&
                (c.source == null || t.source == c.source) &&
                when (c.kind) { Kind.ALL -> true; Kind.EXPENSE -> !t.isIncome; Kind.INCOME -> t.isIncome } &&
                (num == null || t.amount == num.amount) &&
                terms.all { term ->
                    t.merchant.lowercase().contains(term) || t.note.lowercase().contains(term) ||
                        (t.sourceApp?.lowercase()?.contains(term) == true) ||
                        Categories.byId(t.category).label.lowercase().contains(term)
                }
        }
    }

    /** Kelompokkan per hari untuk tampilan riwayat; kunci = awal hari (ms). */
    fun byDay(txs: List<TransactionEntity>): List<Pair<Long, List<TransactionEntity>>> =
        txs.groupBy { startOfDay(it.timestamp) }.toList().sortedByDescending { it.first }

    fun startOfDay(ts: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = ts
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
}

/** Bagi tagihan: hitung bagianku dari total untuk [people] orang. */
object SplitBill {
    data class Result(val myShare: Long, val othersOwe: Long, val perPerson: Long)

    fun split(total: Long, people: Int, myPortions: Int = 1): Result {
        require(people >= 2) { "Minimal 2 orang" }
        val portions = myPortions.coerceIn(1, people)
        val per = total / people
        val remainder = total - per * people
        // Sisa pembulatan ditanggung pembayar (aku) supaya total tetap pas.
        val mine = per * portions + remainder
        return Result(mine, total - mine, per)
    }

    fun note(total: Long, people: Int, r: Result) =
        "Bagi tagihan $people orang dari ${Rupiah.format(total)}. Teman berutang ${Rupiah.format(r.othersOwe)}."
}

/** Rekap bulanan ala "Wrapped" (Could-have PRD). Semua angka dari data lokal. */
object Wrapped {
    data class Recap(
        val monthTs: Long,
        val total: Long,
        val income: Long,
        val count: Int,
        val topCategory: String?,
        val topCategoryAmount: Long,
        val topMerchant: String?,
        val topMerchantCount: Int,
        val topMerchantAmount: Long,
        val biggest: TransactionEntity?,
        val busiestDay: Long?,
        val busiestDayAmount: Long,
        val vsLastMonthPct: Int?,
        val activeDays: Int,
        val byCategory: List<Pair<String, Long>>,
    ) {
        val saved: Long get() = income - total
    }

    fun compute(month: List<TransactionEntity>, previous: List<TransactionEntity>, monthTs: Long): Recap {
        val exp = month.filter { !it.isIncome }
        val total = exp.sumOf { it.amount }
        val byCat = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.toList().sortedByDescending { it.second }
        val byMerchant = exp.groupBy { SubscriptionDetector.key(it.merchant) }.values
            .map { l -> Triple(l.first().merchant, l.size, l.sumOf { it.amount }) }
            .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
        val byDay = exp.groupBy { HistoryFilter.startOfDay(it.timestamp) }.mapValues { e -> e.value.sumOf { it.amount } }
        val busiest = byDay.maxByOrNull { it.value }
        val prev = previous.filter { !it.isIncome }.sumOf { it.amount }
        return Recap(
            monthTs = monthTs,
            total = total,
            income = month.filter { it.isIncome }.sumOf { it.amount },
            count = exp.size,
            topCategory = byCat.firstOrNull()?.first,
            topCategoryAmount = byCat.firstOrNull()?.second ?: 0,
            topMerchant = byMerchant.firstOrNull()?.first,
            topMerchantCount = byMerchant.firstOrNull()?.second ?: 0,
            topMerchantAmount = byMerchant.firstOrNull()?.third ?: 0,
            biggest = exp.maxByOrNull { it.amount },
            busiestDay = busiest?.key,
            busiestDayAmount = busiest?.value ?: 0,
            vsLastMonthPct = if (prev > 0) (((total - prev) * 100) / prev).toInt() else null,
            activeDays = byDay.size,
            byCategory = byCat,
        )
    }

    /** Julukan bulan ini, berdasarkan kategori teratas. */
    fun persona(r: Recap): String = when (r.topCategory) {
        "makan" -> "Pemburu Kuliner"
        "belanja" -> "Raja Minimarket"
        "transport" -> "Penjelajah Kota"
        "tagihan" -> "Si Tertib Tagihan"
        "hiburan" -> "Penikmat Hiburan"
        "kesehatan" -> "Pejuang Sehat"
        "pendidikan" -> "Si Haus Ilmu"
        null -> "Pencatat Pemula"
        else -> "Serba Bisa"
    }
}
