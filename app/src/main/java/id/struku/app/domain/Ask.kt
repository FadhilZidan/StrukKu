package id.struku.app.domain

import id.struku.app.data.TransactionEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs

/**
 * "Tanya StruKu" v2. Pertanyaan bebas diubah jadi [Spec] (apa yang ditanya, periode, kategori, merchant),
 * lewat Gemini bila tersedia atau pemahaman offline di bawah ini. Semua angka selalu dihitung dari data lokal,
 * LLM tidak pernah melihat transaksi dan tidak menghitung apa pun.
 */
object Ask {

    enum class Metric {
        TOTAL, TOP_CATEGORY, TOP_MERCHANT, COUNT, BIGGEST, AVERAGE, COMPARE, BUDGET,
        SUBSCRIPTIONS, INCOME, SAVED, TIPS, LIST, HELP, UNKNOWN,
    }

    enum class PKind { TODAY, YESTERDAY, THIS_WEEK, LAST_WEEK, THIS_MONTH, LAST_MONTH, THIS_YEAR, LAST_YEAR, LAST_DAYS, MONTH, ALL }

    data class Period(val kind: PKind, val days: Int = 0, val month: Int = -1, val year: Int = -1)

    data class Spec(
        val metric: Metric,
        val period: Period = Period(PKind.THIS_MONTH),
        val category: String? = null,
        val merchant: String? = null,
        /** Periode disebut di pertanyaan (bukan bawaan "bulan ini"). */
        val explicitPeriod: Boolean = false,
    )

    data class Data(
        val txs: List<TransactionEntity>,
        val budgets: Map<String, Long> = emptyMap(),
        val now: Long = System.currentTimeMillis(),
    )

    private const val DAY = 24 * 60 * 60 * 1000L

    // =====================================================================
    // Pemahaman offline
    // =====================================================================

    /** Singkatan, bahasa gaul, dan salah ketik umum -> kata baku. */
    private val slang = mapOf(
        "brp" to "berapa", "brpa" to "berapa", "brapa" to "berapa", "berapaan" to "berapa", "brp an" to "berapa",
        "bln" to "bulan", "blan" to "bulan", "bulin" to "bulan",
        "mgg" to "minggu", "mingu" to "minggu", "pekan" to "minggu", "week" to "minggu",
        "kmrn" to "kemarin", "kemaren" to "kemarin", "kmaren" to "kemarin", "kmarin" to "kemarin", "kemarn" to "kemarin", "yesterday" to "kemarin",
        "hr" to "hari", "hri" to "hari", "today" to "hari ini", "thn" to "tahun", "taun" to "tahun", "thun" to "tahun",
        "yg" to "yang", "dgn" to "dengan", "utk" to "untuk", "buat" to "untuk", "bwt" to "untuk",
        "gmn" to "gimana", "gmna" to "gimana", "bagaimana" to "gimana", "gimn" to "gimana",
        "gak" to "tidak", "ga" to "tidak", "nggak" to "tidak", "ngga" to "tidak", "enggak" to "tidak", "gk" to "tidak", "tdk" to "tidak",
        "udh" to "sudah", "udah" to "sudah", "dah" to "sudah", "sdh" to "sudah",
        "abis" to "habis", "ngabisin" to "habis", "ngabisn" to "habis", "ngeluarin" to "keluar", "keluarin" to "keluar",
        "spend" to "habis", "spent" to "habis", "spending" to "pengeluaran", "expense" to "pengeluaran", "pengluaran" to "pengeluaran",
        "duit" to "uang", "doku" to "uang", "cuan" to "uang", "money" to "uang",
        "lg" to "lagi", "aj" to "aja", "saja" to "aja", "sm" to "sama", "dr" to "dari", "ni" to "ini", "nih" to "ini", "tuh" to "itu",
        "bgt" to "banget", "tp" to "tapi", "jg" to "juga", "dmn" to "dimana", "kmn" to "kemana", "di mana" to "dimana", "ke mana" to "kemana",
        "budget" to "anggaran", "bujet" to "anggaran", "budjet" to "anggaran", "anggran" to "anggaran", "angaran" to "anggaran",
        "subscription" to "langganan", "subs" to "langganan", "langgnan" to "langganan", "langgan" to "langganan",
        "ojek" to "ojol", "ojek online" to "ojol", "vs" to "dibanding", "versus" to "dibanding", "bandingin" to "dibanding", "ngebandingin" to "dibanding",
        "trx" to "transaksi", "transaksinya" to "transaksi", "gajian" to "gaji", "salary" to "gaji", "income" to "pemasukan",
        "ngopi" to "kopi", "jajanan" to "jajan", "makanan" to "makan", "mamam" to "makan", "maem" to "makan",
        "nabung" to "tabungan", "tabung" to "tabungan", "saving" to "tabungan",
        "x" to "kali", "kl" to "kali", "klo" to "kalau", "kalo" to "kalau",
        "paling gede" to "paling besar", "gede" to "besar", "gedhe" to "besar", "termahal" to "paling mahal", "terboros" to "paling boros",
        "rata2" to "rata rata", "rata-rata" to "rata rata", "rerata" to "rata rata", "average" to "rata rata",
        "halo" to "halo", "hai" to "halo", "hi" to "halo", "hello" to "halo", "hallo" to "halo", "p" to "halo",
    )

    /** Kata kunci yang boleh dikoreksi bila salah ketik 1–2 huruf. */
    private val vocabulary = listOf(
        "berapa", "bulan", "minggu", "kemarin", "pengeluaran", "anggaran", "langganan", "boros", "dibanding", "pemasukan",
        "transaksi", "terbesar", "rata", "kategori", "belanja", "makan", "transport", "transportasi", "tagihan", "hiburan",
        "kesehatan", "pendidikan", "total", "habis", "sering", "saran", "hemat", "tabungan", "sisa", "gaji", "hari", "tahun",
        "terakhir", "keluar", "bensin", "parkir", "kopi", "jajan", "listrik", "pulsa", "cicilan", "paylater", "favorit",
        "januari", "februari", "maret", "april", "juni", "juli", "agustus", "september", "oktober", "november", "desember",
    )

    private val monthNames = listOf(
        listOf("januari", "jan"), listOf("februari", "feb", "pebruari"), listOf("maret", "mar"), listOf("april", "apr"),
        listOf("mei"), listOf("juni", "jun"), listOf("juli", "jul"), listOf("agustus", "agu", "agt", "ags"),
        listOf("september", "sep", "sept"), listOf("oktober", "okt", "oct"), listOf("november", "nov", "nop"), listOf("desember", "des", "dec"),
    )

    /** Kata kategori dalam bahasa sehari-hari. */
    private val categoryWords: List<Pair<String, List<String>>> = listOf(
        Categories.TRANSPORT.id to listOf("ojol", "transport", "transportasi", "bensin", "bbm", "pertamina", "parkir", "gojek", "grab", "goride", "grabbike", "gocar", "grabcar", "maxim", "krl", "mrt", "lrt", "busway", "transjakarta", "tol", "taksi", "taxi", "kereta", "angkot"),
        Categories.MAKAN.id to listOf("makan", "minum", "kopi", "jajan", "resto", "restoran", "warung", "bakso", "boba", "sarapan", "kuliner", "gofood", "grabfood", "shopeefood", "cafe", "kafe", "snack", "ngemil", "nongkrong"),
        Categories.BELANJA.id to listOf("belanja", "belanjaan", "indomaret", "alfamart", "alfamidi", "minimarket", "supermarket", "sembako", "groceries", "shopee", "tokopedia", "lazada", "baju", "skincare", "online shop", "olshop"),
        Categories.TAGIHAN.id to listOf("tagihan", "listrik", "pln", "token", "pulsa", "kuota", "internet", "wifi", "indihome", "pdam", "air", "kos", "kost", "bpjs"),
        Categories.HIBURAN.id to listOf("hiburan", "nonton", "bioskop", "film", "game", "games", "konser", "liburan", "jalan jalan", "karaoke"),
        Categories.KESEHATAN.id to listOf("kesehatan", "obat", "apotek", "dokter", "klinik", "rumah sakit", "vitamin", "berobat"),
        Categories.PENDIDIKAN.id to listOf("pendidikan", "buku", "kursus", "kuliah", "sekolah", "spp", "les", "ukt"),
    )

    /** Kata yang tidak boleh dianggap nama merchant. */
    private val stop = setOf(
        "berapa", "bulan", "minggu", "hari", "ini", "itu", "lalu", "kemarin", "total", "habis", "aja", "yang", "dimana", "kemana",
        "paling", "kali", "untuk", "di", "ke", "dari", "saya", "aku", "gue", "gw", "ku", "ya", "dong", "sih", "kah", "nya", "tahun", "pengeluaran",
    )

    fun normalize(q: String): String {
        var t = " " + q.lowercase()
            .replace(Regex("""[?!.,;:()"“”]"""), " ")
            .replace(Regex("""(\d+)\s*x\b"""), "$1 kali ")
            .replace(Regex("""\s+"""), " ").trim() + " "
        // Frasa dulu (yang mengandung spasi), lalu kata.
        slang.filterKeys { ' ' in it }.forEach { (k, v) -> t = t.replace(" $k ", " $v ") }
        val words = t.trim().split(' ').map { w ->
            slang[w] ?: w.takeIf { it in vocabulary || it.length < 5 || it.any(Char::isDigit) } ?: fuzzy(w) ?: w
        }
        return words.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
    }

    private fun fuzzy(w: String): String? {
        val max = if (w.length >= 8) 2 else 1
        return vocabulary.filter { abs(it.length - w.length) <= max }
            .map { it to distance(w, it) }.filter { it.second <= max }
            .minByOrNull { it.second }?.first
    }

    /** Jarak edit dengan pertukaran dua huruf bersebelahan dihitung 1 ("senaj" -> "senja"). */
    fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    private fun has(t: String, vararg words: String) = words.any { Regex("""(?<![a-z])${Regex.escape(it)}(?![a-z])""").containsMatchIn(t) }

    fun parse(question: String, merchants: List<String>, now: Long): Spec {
        val t = normalize(question)
        val (period, explicit) = period(t, now)
        val merchant = merchant(t, merchants)
        val category = if (merchant != null) null else category(t)
        val words = t.split(' ').filter { it.isNotBlank() }
        val metric = when {
            words.size <= 3 && has(t, "halo", "pagi", "siang", "sore", "malam", "assalamualaikum", "permisi") -> Metric.HELP
            has(t, "bisa apa", "bisa tanya apa", "help", "bantuan", "contoh pertanyaan", "cara pakai") -> Metric.HELP
            has(t, "saran", "tips", "ngirit", "irit", "kurangi", "cara hemat", "biar hemat", "supaya hemat", "agar hemat", "biar bisa tabungan", "gimana biar") -> Metric.TIPS
            has(t, "langganan", "berlangganan", "rutin", "paylater", "cicilan", "angsuran", "tagihan bulanan") -> Metric.SUBSCRIPTIONS
            has(t, "anggaran", "limit", "batas", "jatah", "over", "kebablasan", "melebihi", "lewat batas", "masih aman", "aman tidak", "aman gak", "aman") -> Metric.BUDGET
            has(t, "dibanding", "banding", "perbandingan", "lebih boros", "lebih hemat", "naik", "turun", "beda", "selisih") -> Metric.COMPARE
            has(t, "pemasukan", "gaji", "uang masuk", "pendapatan", "penghasilan", "dapat uang", "terima uang") -> Metric.INCOME
            has(t, "sisa uang", "sisa", "tabungan", "surplus", "minus", "cashflow", "arus kas", "bisa tabungan") -> Metric.SAVED
            has(t, "berapa kali", "seberapa sering", "frekuensi", "brp kali", "berapa transaksi", "jumlah transaksi") -> Metric.COUNT
            has(t, "rata rata", "per hari", "sehari", "tiap hari", "setiap hari", "harian") -> Metric.AVERAGE
            has(t, "paling mahal", "transaksi terbesar", "belanja terbesar", "pembelian terbesar", "struk terbesar", "sekali bayar", "terbesar apa", "paling besar apa") -> Metric.BIGGEST
            has(t, "paling sering", "sering", "favorit", "langganan tempat", "tempat apa", "merchant", "toko apa") -> Metric.TOP_MERCHANT
            has(t, "boros", "paling boros", "paling banyak", "paling besar", "terbanyak", "terbesar", "kemana", "dimana", "untuk apa", "kategori", "habis di", "kepake") ->
                if (merchant == null && category == null) Metric.TOP_CATEGORY else Metric.TOTAL
            has(t, "apa aja", "apa saja", "daftar", "riwayat", "rincian", "beli apa", "terakhir", "list", "catatan", "histori") -> Metric.LIST
            has(t, "berapa", "total", "habis", "keluar", "pengeluaran", "jumlah", "bayar", "spend", "biaya", "ongkos") -> Metric.TOTAL
            merchant != null || category != null || explicit -> Metric.TOTAL
            else -> Metric.UNKNOWN
        }
        // "transaksi terakhir" tanpa periode: semua waktu, bukan hanya bulan ini.
        var p = if (metric == Metric.LIST && !explicit && has(t, "terakhir")) Period(PKind.ALL) else period
        // "dibanding bulan lalu" menyebut pembandingnya; yang ditanya periode berjalan.
        if (metric == Metric.COMPARE) {
            Regex("""(dibanding|banding|perbandingan|dari|sama|dengan|daripada)\s+(bulan|minggu|tahun)\s+(lalu|kemarin|sebelumnya)""").find(t)?.let {
                p = Period(when (it.groupValues[2]) { "minggu" -> PKind.THIS_WEEK; "tahun" -> PKind.THIS_YEAR; else -> PKind.THIS_MONTH })
            } ?: Regex("""(dibanding|banding|dari|sama|daripada)\s+kemarin""").find(t)?.let { p = Period(PKind.TODAY) }
        }
        return Spec(metric, p, category, merchant, explicit)
    }

    private fun period(t: String, now: Long): Pair<Period, Boolean> {
        Regex("""(\d{1,3})\s*hari\s*(terakhir|belakangan|ke belakang|kebelakang|lalu)""").find(t)?.let {
            return Period(PKind.LAST_DAYS, it.groupValues[1].toInt().coerceIn(1, 366)) to true
        }
        Regex("""(\d{1,2})\s*minggu\s*(terakhir|belakangan|lalu)""").find(t)?.let {
            return Period(PKind.LAST_DAYS, it.groupValues[1].toInt().coerceIn(1, 52) * 7) to true
        }
        Regex("""(\d{1,2})\s*bulan\s*(terakhir|belakangan)""").find(t)?.let {
            return Period(PKind.LAST_DAYS, it.groupValues[1].toInt().coerceIn(1, 12) * 30) to true
        }
        return when {
            has(t, "seminggu terakhir", "seminggu ini", "7 hari") -> Period(PKind.LAST_DAYS, 7) to true
            has(t, "sebulan terakhir", "30 hari") -> Period(PKind.LAST_DAYS, 30) to true
            has(t, "hari ini", "tadi", "barusan") -> Period(PKind.TODAY) to true
            has(t, "minggu lalu", "minggu kemarin", "minggu sebelumnya", "minggu kemaren") -> Period(PKind.LAST_WEEK) to true
            has(t, "bulan lalu", "bulan kemarin", "bulan sebelumnya", "bulan kemaren") -> Period(PKind.LAST_MONTH) to true
            has(t, "tahun lalu", "tahun kemarin", "tahun sebelumnya") -> Period(PKind.LAST_YEAR) to true
            has(t, "kemarin") -> Period(PKind.YESTERDAY) to true
            has(t, "minggu ini", "seminggu") -> Period(PKind.THIS_WEEK) to true
            has(t, "tahun ini") -> Period(PKind.THIS_YEAR) to true
            has(t, "selama ini", "semua", "sejak awal", "dari awal", "seumur") -> Period(PKind.ALL) to true
            else -> namedMonth(t, now)?.let { it to true } ?: (Period(PKind.THIS_MONTH) to has(t, "bulan ini"))
        }
    }

    private fun namedMonth(t: String, now: Long): Period? {
        val idx = monthNames.indexOfFirst { names -> names.any { has(t, it) } }
        if (idx < 0) return null
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val y = Regex("""(?<!\d)(20\d\d)(?!\d)""").find(t)?.groupValues?.get(1)?.toInt()
            ?: if (idx > cal.get(Calendar.MONTH)) cal.get(Calendar.YEAR) - 1 else cal.get(Calendar.YEAR)
        return Period(PKind.MONTH, month = idx, year = y)
    }

    private fun category(t: String): String? =
        categoryWords.firstOrNull { (_, ws) -> ws.any { has(t, it) } }?.first

    /** Merchant dari riwayat yang disebut di pertanyaan (paling panjang menang, toleran salah ketik 1 huruf). */
    fun merchant(t: String, merchants: List<String>): String? {
        val words = t.split(' ').filter { it.length >= 3 && it !in stop }
        return merchants.distinct()
            .mapNotNull { m ->
                val key = m.lowercase().replace(Regex("""[^a-z0-9 ]"""), " ").replace(Regex("""\s+"""), " ").trim()
                if (key.length < 3 || key in stop) return@mapNotNull null
                when {
                    has(t, key) -> m to key.length * 2
                    // "kopi senja" cukup dengan "senja"; "kenangan" cocok dengan "kenagan".
                    key.split(' ').filter { it.length >= 5 && it !in stop }.any { part ->
                        words.any { w -> w == part || (w.length >= 5 && distance(w, part) <= 1) }
                    } -> m to key.length
                    else -> null
                }
            }
            .maxByOrNull { it.second }?.first
    }

    // =====================================================================
    // Pemahaman lewat Gemini (JSON intent)
    // =====================================================================

    @Serializable
    data class Intent(
        val metric: String? = null,
        val period: String? = null,
        val days: Int? = null,
        val month: Int? = null,
        val year: Int? = null,
        val category: String? = null,
        val merchant: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    fun prompt(redactedQuestion: String, now: Long): String {
        val today = SimpleDateFormat("EEEE, d MMMM yyyy", ID_LOCALE).format(Date(now))
        return """
            Kamu memahami pertanyaan keuangan pribadi berbahasa Indonesia (termasuk bahasa gaul, singkatan, dan salah ketik)
            lalu mengubahnya menjadi kueri JSON. JANGAN menghitung angka apa pun. Hari ini: $today.
            Jawab HANYA JSON dengan kunci:
            metric: total | top_category | top_merchant | count | biggest | average | compare | budget | subscriptions | income | saved | tips | list | help | unknown
            period: today | yesterday | this_week | last_week | this_month | last_month | this_year | last_year | last_days | month | all
            days: angka (hanya untuk last_days), month: 1-12 dan year (hanya untuk month)
            category: ${Categories.expense.joinToString(" | ") { it.id }} | null
            merchant: nama toko/aplikasi yang disebut (mis. "Kopi Senja", "Indomaret"), atau null
            Arti metric:
            total = berapa uang keluar; top_category = paling boros/habis di mana; top_merchant = paling sering ke mana;
            count = berapa kali; biggest = transaksi termahal; average = rata-rata per hari; compare = dibanding periode sebelumnya;
            budget = anggaran/sisa anggaran/masih aman?; subscriptions = langganan, tagihan rutin, paylater, cicilan;
            income = pemasukan/gaji; saved = sisa uang/tabungan (pemasukan dikurangi pengeluaran); tips = saran berhemat;
            list = daftar transaksi; help = sapaan atau tanya bisa apa.
            Bila periode tidak disebut, pakai this_month. ojol/bensin/parkir = transport, kopi/jajan/gofood = makan,
            indomaret/alfamart/shopee = belanja, listrik/pulsa/wifi = tagihan.
            Untuk compare, period = periode yang ditanya, bukan pembandingnya ("dibanding bulan lalu" -> this_month).
            Contoh:
            "kmrn abis brp" -> {"metric":"total","period":"yesterday"}
            "bulan ini paling boros di mana, ya?" -> {"metric":"top_category","period":"this_month"}
            "minggu lalu ngopi berapa kali" -> {"metric":"count","period":"last_week","category":"makan"}
            "jajan di kopi senja oktober" -> {"metric":"total","period":"month","month":10,"year":2026,"merchant":"Kopi Senja"}
            "anggaran makan masih aman ga" -> {"metric":"budget","period":"this_month","category":"makan"}
            "gimana biar bisa nabung" -> {"metric":"tips","period":"this_month"}
            "lebih boros ga dibanding bulan lalu" -> {"metric":"compare","period":"this_month"}
            Pertanyaan: $redactedQuestion
        """.trimIndent()
    }

    fun fromJson(text: String?, merchants: List<String>, now: Long): Spec? {
        if (text.isNullOrBlank()) return null
        val s = text.indexOf('{'); val e = text.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        val i = runCatching { json.decodeFromString(Intent.serializer(), text.substring(s, e + 1)) }.getOrNull() ?: return null
        val metric = runCatching { Metric.valueOf(i.metric.orEmpty().trim().uppercase()) }.getOrDefault(Metric.UNKNOWN)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val period = when (i.period?.trim()?.lowercase()) {
            "today" -> Period(PKind.TODAY)
            "yesterday" -> Period(PKind.YESTERDAY)
            "this_week" -> Period(PKind.THIS_WEEK)
            "last_week" -> Period(PKind.LAST_WEEK)
            "last_month" -> Period(PKind.LAST_MONTH)
            "this_year" -> Period(PKind.THIS_YEAR)
            "last_year" -> Period(PKind.LAST_YEAR)
            "all" -> Period(PKind.ALL)
            "last_days" -> Period(PKind.LAST_DAYS, (i.days ?: 7).coerceIn(1, 366))
            "month" -> {
                val m = (i.month ?: (cal.get(Calendar.MONTH) + 1)).coerceIn(1, 12) - 1
                Period(PKind.MONTH, month = m, year = i.year ?: cal.get(Calendar.YEAR))
            }
            else -> Period(PKind.THIS_MONTH)
        }
        val raw = i.merchant?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() != "null" }
        val merchant = raw?.let { r -> merchant(normalize(r), merchants) ?: r }
        val category = i.category?.trim()?.lowercase()?.takeIf { c -> Categories.expense.any { it.id == c } }
        return Spec(metric, period, if (merchant != null) null else category, merchant, period.kind != PKind.THIS_MONTH)
    }

    // =====================================================================
    // Menjawab dengan data lokal
    // =====================================================================

    private fun cal(now: Long) = Calendar.getInstance().apply {
        timeInMillis = now
        firstDayOfWeek = Calendar.MONDAY
    }

    private fun startOfDay(c: Calendar) = c.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    /** Rentang waktu [start, end) sebuah periode. */
    fun range(p: Period, now: Long): LongRange {
        val today = startOfDay(cal(now)).timeInMillis
        fun weekStart(): Long = startOfDay(cal(now)).apply { set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }.timeInMillis
            .let { if (it > today) it - 7 * DAY else it }
        fun monthStart(offset: Int) = startOfDay(cal(now)).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }
        return when (p.kind) {
            PKind.TODAY -> today until today + DAY
            PKind.YESTERDAY -> today - DAY until today
            PKind.THIS_WEEK -> weekStart() until weekStart() + 7 * DAY
            PKind.LAST_WEEK -> weekStart() - 7 * DAY until weekStart()
            PKind.THIS_MONTH -> monthStart(0).timeInMillis until monthStart(1).timeInMillis
            PKind.LAST_MONTH -> monthStart(-1).timeInMillis until monthStart(0).timeInMillis
            PKind.THIS_YEAR -> startOfDay(cal(now)).apply { set(Calendar.DAY_OF_YEAR, 1) }.timeInMillis.let { s ->
                s until startOfDay(cal(s)).apply { add(Calendar.YEAR, 1) }.timeInMillis
            }
            PKind.LAST_YEAR -> startOfDay(cal(now)).apply { set(Calendar.DAY_OF_YEAR, 1); add(Calendar.YEAR, -1) }.timeInMillis.let { s ->
                s until startOfDay(cal(s)).apply { add(Calendar.YEAR, 1) }.timeInMillis
            }
            PKind.LAST_DAYS -> today + DAY - p.days * DAY until today + DAY
            PKind.MONTH -> startOfDay(cal(now)).apply { set(Calendar.YEAR, p.year); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.MONTH, p.month) }
                .let { c -> c.timeInMillis until (c.clone() as Calendar).apply { add(Calendar.MONTH, 1) }.timeInMillis }
            PKind.ALL -> 0L until Long.MAX_VALUE
        }
    }

    fun label(p: Period, now: Long): String = when (p.kind) {
        PKind.TODAY -> "hari ini"
        PKind.YESTERDAY -> "kemarin"
        PKind.THIS_WEEK -> "minggu ini"
        PKind.LAST_WEEK -> "minggu lalu"
        PKind.THIS_MONTH -> "bulan ini"
        PKind.LAST_MONTH -> "bulan lalu (${Dates.month(range(p, now).first)})"
        PKind.THIS_YEAR -> "tahun ini"
        PKind.LAST_YEAR -> "tahun lalu"
        PKind.LAST_DAYS -> "${p.days} hari terakhir"
        PKind.MONTH -> Dates.monthYear(range(p, now).first)
        PKind.ALL -> "selama ini"
    }

    /** Periode pembanding: periode sebelumnya dengan panjang yang sama. */
    private fun previous(p: Period, now: Long): Period = when (p.kind) {
        PKind.TODAY -> Period(PKind.YESTERDAY)
        PKind.YESTERDAY -> Period(PKind.LAST_DAYS, 1) // ditangani khusus di compare
        PKind.THIS_WEEK -> Period(PKind.LAST_WEEK)
        PKind.THIS_MONTH -> Period(PKind.LAST_MONTH)
        PKind.THIS_YEAR -> Period(PKind.LAST_YEAR)
        PKind.LAST_MONTH, PKind.MONTH -> {
            val start = range(p, now).first
            val c = cal(start).apply { add(Calendar.MONTH, -1) }
            Period(PKind.MONTH, month = c.get(Calendar.MONTH), year = c.get(Calendar.YEAR))
        }
        else -> p
    }

    private fun Data.expenses(r: LongRange, s: Spec) = txs.filter { t ->
        !t.isIncome && t.timestamp in r && t.timestamp <= now &&
            (s.category == null || t.category == s.category) &&
            (s.merchant == null || matchesMerchant(t.merchant, s.merchant))
    }

    private fun matchesMerchant(m: String, q: String): Boolean {
        val a = SubscriptionDetector.key(m); val b = SubscriptionDetector.key(q)
        return b.isNotEmpty() && (a.contains(b) || b.contains(a) && a.length >= 4)
    }

    private fun what(s: Spec): String = when {
        s.merchant != null -> "di ${s.merchant}"
        s.category != null -> "untuk ${Categories.byId(s.category).label}"
        else -> ""
    }

    private fun byMerchant(l: List<TransactionEntity>, n: Int = 3) =
        l.groupBy { it.merchant }.map { (m, x) -> "$m, ${x.size}×" to x.sumOf { it.amount } }.sortedByDescending { it.second }.take(n)

    private fun byCategory(l: List<TransactionEntity>, n: Int = 4) =
        l.groupBy { it.category }.map { (c, x) -> Categories.byId(c).label to x.sumOf { it.amount } }.sortedByDescending { it.second }.take(n)

    private fun pct(a: Long, b: Long) = if (b > 0) a * 100 / b else 0

    fun answer(s: Spec, d: Data): Assistant.Answer {
        val r = range(s.period, d.now)
        val lbl = label(s.period, d.now)
        val subject = what(s)
        val exp = d.expenses(r, s)
        val sum = exp.sumOf { it.amount }
        val empty = "Belum ada pengeluaran ${listOf(subject, lbl).filter { it.isNotEmpty() }.joinToString(" ")} yang tercatat."
        return when (s.metric) {
            Metric.HELP -> Assistant.Answer(
                "Halo! Tanya apa saja soal uangmu, misalnya:\n• \"Kemarin habis berapa?\"\n• \"Bulan ini paling boros di mana?\"\n" +
                    "• \"Berapa kali ke Kopi Senja bulan ini?\"\n• \"Anggaran makan masih aman?\"\n• \"Dibanding bulan lalu gimana?\"\n• \"Langganan apa saja?\""
            )
            Metric.UNKNOWN -> Assistant.Answer(
                "Aku belum yakin maksudnya. Coba sebut apa dan kapan, misalnya \"pengeluaran minggu lalu\", \"ojol bulan ini\", " +
                    "\"transaksi terbesar\", atau \"sisa anggaran\"."
            )
            Metric.TOTAL -> if (exp.isEmpty()) Assistant.Answer(empty) else Assistant.Answer(
                "Pengeluaran ${listOf(subject, lbl).filter { it.isNotEmpty() }.joinToString(" ")} ${Rupiah.format(sum)} dari ${exp.size} transaksi.",
                if (s.merchant != null) emptyList() else if (s.category != null) byMerchant(exp) else byCategory(exp),
            )
            Metric.TOP_CATEGORY -> if (exp.isEmpty()) Assistant.Answer(empty) else {
                val (cat, cs) = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.maxBy { it.value }
                Assistant.Answer(
                    "Paling boros $lbl di ${Categories.byId(cat).label}: ${Rupiah.format(cs)}, atau ${pct(cs, sum)}% dari ${Rupiah.format(sum)}.",
                    byMerchant(exp.filter { it.category == cat }),
                )
            }
            Metric.TOP_MERCHANT -> if (exp.isEmpty()) Assistant.Answer(empty) else {
                val g = exp.groupBy { it.merchant }.maxWith(compareBy<Map.Entry<String, List<TransactionEntity>>> { it.value.size }.thenBy { e -> e.value.sumOf { it.amount } })
                Assistant.Answer(
                    "Paling sering $lbl ke ${g.key}: ${g.value.size} kali, total ${Rupiah.format(g.value.sumOf { it.amount })}.",
                    exp.groupBy { it.merchant }.map { (m, x) -> "$m, ${x.size}×" to x.sumOf { it.amount } }
                        .sortedWith(compareByDescending<Pair<String, Long>> { it.first.substringAfterLast(", ").removeSuffix("×").toIntOrNull() ?: 0 }.thenByDescending { it.second })
                        .take(4),
                )
            }
            Metric.COUNT -> Assistant.Answer(
                if (exp.isEmpty()) empty
                else "${listOf(subject.ifEmpty { "Transaksi" }.replaceFirstChar { it.uppercase() }, lbl).joinToString(" ")}: ${exp.size} kali, total ${Rupiah.format(sum)}" +
                    (if (exp.size > 1) ", rata-rata ${Rupiah.format(sum / exp.size)} sekali bayar." else "."),
            )
            Metric.BIGGEST -> if (exp.isEmpty()) Assistant.Answer(empty) else {
                val top = exp.sortedByDescending { it.amount }.take(3)
                Assistant.Answer(
                    "Transaksi terbesar $lbl: ${top[0].merchant} ${Rupiah.format(top[0].amount)} pada ${Dates.dayTime(top[0].timestamp)}.",
                    top.map { "${it.merchant} · ${Dates.dayMonth(it.timestamp)}" to it.amount },
                )
            }
            Metric.AVERAGE -> if (exp.isEmpty()) Assistant.Answer(empty) else {
                val end = minOf(r.last + 1, startOfDay(cal(d.now)).timeInMillis + DAY)
                val start = if (s.period.kind == PKind.ALL) exp.minOf { it.timestamp } else r.first
                val days = ((end - start + DAY - 1) / DAY).coerceAtLeast(1)
                Assistant.Answer(
                    "Rata-rata pengeluaran ${listOf(subject, lbl).filter { it.isNotEmpty() }.joinToString(" ")} ${Rupiah.format(sum / days)} per hari " +
                        "(${Rupiah.format(sum)} dalam $days hari).",
                )
            }
            Metric.LIST -> if (exp.isEmpty()) Assistant.Answer(empty) else {
                val l = exp.sortedByDescending { it.timestamp }
                Assistant.Answer(
                    "${l.size} transaksi ${listOf(subject, lbl).filter { it.isNotEmpty() }.joinToString(" ")}, total ${Rupiah.format(sum)}." +
                        if (l.size > 6) " Ini 6 yang terbaru." else "",
                    l.take(6).map { "${it.merchant} · ${Dates.dayTime(it.timestamp)}" to it.amount },
                )
            }
            Metric.COMPARE -> compare(s, d)
            Metric.BUDGET -> budget(s, d)
            Metric.SUBSCRIPTIONS -> {
                val subs = SubscriptionDetector.detect(d.txs.filter { it.timestamp <= d.now }, d.now)
                if (subs.isEmpty()) Assistant.Answer("Belum ada langganan atau tagihan rutin yang terdeteksi. StruKu mengenalinya setelah merchant yang sama ditagih rutin, atau dari nama layanan seperti Netflix, Spotify, dan paylater.")
                else {
                    val pay = subs.filter { it.kind == SubscriptionDetector.Kind.PAYLATER }
                    Assistant.Answer(
                        "Ada ${subs.size} pembayaran rutin, sekitar ${Rupiah.format(subs.sumOf { it.monthlyCost })} per bulan" +
                            (if (pay.isNotEmpty()) ", termasuk ${pay.size} paylater/cicilan ${Rupiah.format(pay.sumOf { it.monthlyCost })}." else "."),
                        subs.map { "${it.merchant} · ${it.kind.label.lowercase()}" to it.amount },
                    )
                }
            }
            Metric.INCOME -> {
                val inc = d.txs.filter { it.isIncome && it.timestamp in r && it.timestamp <= d.now }
                if (inc.isEmpty()) Assistant.Answer("Belum ada pemasukan $lbl yang tercatat. Catat lewat Catat cepat, mis. \"+gaji 7jt\".")
                else Assistant.Answer(
                    "Pemasukan $lbl ${Rupiah.format(inc.sumOf { it.amount })} dari ${inc.size} transaksi.",
                    byMerchant(inc),
                )
            }
            Metric.SAVED -> {
                val inc = d.txs.filter { it.isIncome && it.timestamp in r && it.timestamp <= d.now }.sumOf { it.amount }
                val out = d.expenses(r, s.copy(category = null, merchant = null)).sumOf { it.amount }
                if (inc == 0L) Assistant.Answer("Belum ada pemasukan $lbl, jadi sisa uang belum bisa dihitung. Pengeluaran $lbl ${Rupiah.format(out)}.")
                else {
                    val left = inc - out
                    Assistant.Answer(
                        if (left >= 0) "Sisa uang $lbl ${Rupiah.format(left)}, atau ${pct(left, inc)}% dari pemasukan ${Rupiah.format(inc)}."
                        else "Pengeluaran $lbl melewati pemasukan sebesar ${Rupiah.format(-left)} (keluar ${Rupiah.format(out)}, masuk ${Rupiah.format(inc)}).",
                        listOf("Pemasukan" to inc, "Pengeluaran" to out),
                    )
                }
            }
            Metric.TIPS -> tips(d)
        }
    }

    private fun compare(s: Spec, d: Data): Assistant.Answer {
        val p = s.period
        val r = range(p, d.now)
        val lbl = label(p, d.now)
        // Periode berjalan dibandingkan dengan periode lalu pada titik yang sama (mis. tanggal 1–28 vs 1–28).
        val ongoing = p.kind in setOf(PKind.THIS_WEEK, PKind.THIS_MONTH, PKind.THIS_YEAR, PKind.TODAY)
        val cutoff = d.now
        val prevP = if (p.kind == PKind.YESTERDAY) null else previous(p, d.now)
        val prevR = if (prevP == null) (r.first - DAY until r.first) else range(prevP, d.now)
        val prevLbl = if (prevP == null) "hari sebelumnya" else label(prevP, d.now)
        val curExp = d.expenses(r.first until minOf(r.last + 1, cutoff + 1), s)
        val cur = curExp.sumOf { it.amount }
        val sameEnd = if (ongoing) prevR.first + (cutoff - r.first) else prevR.last + 1
        val prevExp = d.expenses(prevR.first until minOf(prevR.last + 1, sameEnd + 1), s)
        val prev = prevExp.sumOf { it.amount }
        val fullPrev = d.expenses(prevR, s).sumOf { it.amount }
        val subj = what(s).let { if (it.isEmpty()) "" else " $it" }
        if (prev == 0L && fullPrev == 0L) return Assistant.Answer("Belum ada data$subj $prevLbl untuk dibandingkan. $lbl sejauh ini ${Rupiah.format(cur)}.".replaceFirstChar { it.uppercase() })
        val base = if (prev > 0) prev else fullPrev
        val diff = cur - base
        val dir = if (diff >= 0) "naik" else "turun"
        val point = if (ongoing && prev > 0) " di titik yang sama" else ""
        val text = "Pengeluaran$subj $lbl ${Rupiah.format(cur)}, $dir ${Rupiah.format(abs(diff))} (${pct(abs(diff), base)}%) dibanding $prevLbl$point (${Rupiah.format(base)})." +
            (if (ongoing && fullPrev != base) " Total penuh $prevLbl ${Rupiah.format(fullPrev)}." else "")
        // Kategori yang paling berubah.
        val changes = (curExp.map { it.category } + prevExp.map { it.category }).distinct().map { c ->
            Categories.byId(c).label to (curExp.filter { it.category == c }.sumOf { it.amount } - prevExp.filter { it.category == c }.sumOf { it.amount })
        }.filter { it.second != 0L }.sortedByDescending { abs(it.second) }.take(3)
        return Assistant.Answer(text, if (s.category == null && s.merchant == null) changes else emptyList())
    }

    private fun budget(s: Spec, d: Data): Assistant.Answer {
        if (d.budgets.isEmpty()) return Assistant.Answer("Belum ada anggaran. Atur di tab Anggaran, atau pakai saran anggaran dari polamu.")
        val r = range(Period(PKind.THIS_MONTH), d.now)
        val c = cal(d.now)
        val day = c.get(Calendar.DAY_OF_MONTH)
        val daysIn = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        val left = (daysIn - day + 1).coerceAtLeast(1)
        val spentBy = d.txs.filter { !it.isIncome && it.timestamp in r && it.timestamp <= d.now }
            .groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        fun line(limit: Long, spent: Long, name: String): String {
            val rest = limit - spent
            val projected = spent * daysIn / day.coerceAtLeast(1)
            return when {
                rest < 0 -> "$name sudah lewat ${Rupiah.format(-rest)} dari anggaran ${Rupiah.format(limit)}."
                projected > limit -> "$name terpakai ${pct(spent, limit)}% (${Rupiah.format(spent)} dari ${Rupiah.format(limit)}). Sisa ${Rupiah.format(rest)}, " +
                    "sekitar ${Rupiah.format(rest / left)} per hari untuk $left hari. Kalau begini terus, akhir bulan bisa ${Rupiah.format(projected)}."
                spent * 10 >= limit * 8 -> "$name hampir habis: terpakai ${pct(spent, limit)}% (${Rupiah.format(spent)} dari ${Rupiah.format(limit)}), " +
                    "sisa ${Rupiah.format(rest)} atau ${Rupiah.format(rest / left)} per hari untuk $left hari."
                else -> "$name masih aman: terpakai ${pct(spent, limit)}% (${Rupiah.format(spent)} dari ${Rupiah.format(limit)}), sisa ${Rupiah.format(rest)} " +
                    "atau ${Rupiah.format(rest / left)} per hari."
            }
        }
        val cat = s.category
        if (cat != null) {
            val limit = d.budgets[cat] ?: return Assistant.Answer(
                "Belum ada anggaran untuk ${Categories.byId(cat).label}. Bulan ini sudah ${Rupiah.format(spentBy[cat] ?: 0)}."
            )
            return Assistant.Answer("Anggaran " + line(limit, spentBy[cat] ?: 0, Categories.byId(cat).label))
        }
        val limit = d.budgets.values.sum()
        val spent = d.budgets.keys.sumOf { spentBy[it] ?: 0 }
        val over = d.budgets.filter { (k, v) -> (spentBy[k] ?: 0) > v }.keys.map { Categories.byId(it).label }
        val warn = d.budgets.filter { (k, v) -> val x = spentBy[k] ?: 0; x <= v && x * 10 >= v * 8 }.keys.map { Categories.byId(it).label }
        val tail = listOfNotNull(
            over.takeIf { it.isNotEmpty() }?.let { "Lewat: ${it.joinToString(", ")}." },
            warn.takeIf { it.isNotEmpty() }?.let { "Hampir habis: ${it.joinToString(", ")}." },
        ).joinToString(" ")
        return Assistant.Answer(
            "Total anggaran " + line(limit, spent, "bulan ini").replaceFirst("bulan ini ", "") + (if (tail.isNotEmpty()) " $tail" else ""),
            d.budgets.map { (k, v) -> "${Categories.byId(k).label} · ${pct(spentBy[k] ?: 0, v)}%" to (spentBy[k] ?: 0) }.sortedByDescending { it.second },
        )
    }

    private fun tips(d: Data): Assistant.Answer {
        val r = range(Period(PKind.THIS_MONTH), d.now)
        val exp = d.txs.filter { !it.isIncome && it.timestamp in r && it.timestamp <= d.now }
        if (exp.isEmpty()) return Assistant.Answer("Catat beberapa transaksi dulu, nanti aku kasih saran dari polamu.")
        val total = exp.sumOf { it.amount }
        val out = mutableListOf<String>()
        val (cat, cs) = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }.maxBy { it.value }
        val catLimit = d.budgets[cat]
        out += "${Categories.byId(cat).label} paling besar (${pct(cs, total)}% dari pengeluaran). " +
            if (catLimit == null) "Pasang anggaran di sana dulu." else "Anggarannya sudah terpakai ${pct(cs, catLimit)}%."
        exp.groupBy { it.merchant }.filter { it.value.size >= 4 }.maxByOrNull { e -> e.value.sumOf { it.amount } }?.let { (m, l) ->
            val half = l.sumOf { it.amount } / 2
            out += "Kamu ${l.size} kali ke $m. Kurangi setengahnya, hemat sekitar ${Rupiah.format(half)} bulan ini."
        }
        val subs = SubscriptionDetector.detect(d.txs.filter { it.timestamp <= d.now }, d.now)
        if (subs.isNotEmpty()) out += "Ada ${subs.size} langganan rutin (${Rupiah.format(subs.sumOf { it.monthlyCost })}/bulan). Cek yang jarang dipakai."
        val spentBy = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        d.budgets.filter { (k, v) -> (spentBy[k] ?: 0) > v }.keys.firstOrNull()?.let {
            out += "Anggaran ${Categories.byId(it).label} sudah lewat. Tahan dulu belanja di kategori ini sampai bulan depan."
        }
        return Assistant.Answer("Saran dari polamu bulan ini:\n" + out.take(3).joinToString("\n") { "• $it" })
    }
}
