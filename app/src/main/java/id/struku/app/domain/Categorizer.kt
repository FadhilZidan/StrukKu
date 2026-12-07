package id.struku.app.domain

/**
 * Kategori otomatis (F-05). Urutan: aturan merchant dari koreksi pengguna (dicek di repository),
 * lalu kata kunci lokal di bawah ini. Saran LLM bisa ditambahkan sebagai langkah ketiga.
 */
object Categorizer {

    private val keywords: List<Pair<Category, List<String>>> = listOf(
        Categories.MAKAN to listOf(
            "kopi", "coffee", "kenangan", "janji jiwa", "fore", "starbucks", "bakso", "mie", "nasi", "soto",
            "sate", "ayam", "makan", "resto", "warteg", "warung", "gofood", "grabfood", "shopeefood", "es teh",
            "teh", "jus", "roti", "martabak", "pizza", "mcd", "kfc", "burger", "boba", "cafe", "kantin", "snack", "minum",
        ),
        Categories.BELANJA to listOf(
            "indomaret", "alfamart", "alfamidi", "superindo", "hypermart", "transmart", "lotte", "giant",
            "hero", "ranch", "sayur", "pasar", "beras", "minyak", "sabun", "galon", "gas elpiji", "tokopedia", "shopee", "belanja",
        ),
        Categories.TRANSPORT to listOf(
            "parkir", "bensin", "pertamina", "shell", "spbu", "gojek", "goride", "gocar", "grab", "maxim",
            "ojol", "ojek", "krl", "mrt", "transjakarta", "tol", "kereta", "bus", "angkot", "taksi", "bluebird",
        ),
        Categories.TAGIHAN to listOf(
            "netflix", "spotify", "youtube", "icloud", "google one", "pln", "listrik", "token", "pulsa", "kuota",
            "internet", "indihome", "biznet", "telkomsel", "xl", "bpjs", "pdam", "air", "cicilan", "paylater", "kos", "sewa",
        ),
        Categories.HIBURAN to listOf("bioskop", "xxi", "cgv", "game", "steam", "konser", "tiket", "karaoke"),
        Categories.KESEHATAN to listOf("apotek", "kimia farma", "guardian", "klinik", "dokter", "obat", "rs ", "rumah sakit"),
        Categories.PENDIDIKAN to listOf("buku", "gramedia", "kursus", "ukt", "spp", "fotokopi", "print"),
    )

    /**
     * Nama toko / jenis usaha yang jelas. Dicek lebih dulu daripada kata barang, supaya struk Indomaret yang berisi
     * "TEH PUCUK" tetap Belanja dan struk apotek yang berisi "TOLAK ANGIN" tidak dianggap Transportasi.
     */
    private val merchantSignals: List<Pair<Category, List<String>>> = listOf(
        Categories.TAGIHAN to listOf("pln", "listrik prabayar", "token listrik", "pdam", "bpjs", "indihome", "telkomsel", "netflix", "spotify"),
        Categories.KESEHATAN to listOf("apotek", "apotik", "kimia farma", "k-24", "k24", "guardian", "watsons", "century", "klinik", "rumah sakit"),
        Categories.TRANSPORT to listOf("spbu", "pertamina", "shell", "pertalite", "pertamax", "parkir", "parking", "grabbike", "grabcar", "goride", "gocar", "bluebird"),
        Categories.PENDIDIKAN to listOf("gramedia", "togamas"),
        Categories.MAKAN to listOf(
            "gofood", "grabfood", "shopeefood", "hokben", "mcdonald", "kfc", "starbucks", "kopi kenangan", "janji jiwa", "mie gacoan",
            "solaria", "richeese", "pizza hut", "chatime",
        ),
        Categories.BELANJA to listOf(
            "indomaret", "alfamart", "alfamidi", "superindo", "super indo", "hypermart", "transmart", "lotte", "giant", "hero",
            "ranch market", "familymart", "lawson", "circle k", "tokopedia", "shopee", "lazada", "blibli", "uniqlo", "miniso",
            "ace hardware", "ikea", "informa", "mitra10", "bahan bangunan", "material",
        ),
        // Pajak restoran (PB1) hanya ada di struk tempat makan.
        Categories.MAKAN to listOf("pb1", "pajak resto", "service charge", "resto", "restoran", "cafe", "kafe", "kedai", "warung makan", "bakmi", "dine in"),
    )

    private fun wordRegex(w: String): Regex {
        // Kata pendek harus utuh ("tol" bukan "tolak", "xl" bukan "xxl"); kata panjang boleh awalan ("resto" -> "restoran").
        val tail = if (w.length <= 4) "(?![a-z])" else ""
        return Regex("(?<![a-z])" + Regex.escape(w) + tail)
    }

    private val compiledSignals = merchantSignals.map { (c, ws) -> c to ws.map(::wordRegex) }
    private val compiledKeywords = keywords.map { (c, ws) -> c to ws.map { wordRegex(it.trim()) } }

    /** Mengembalikan kategori dan apakah kategori itu tebakan kuat. */
    fun guess(text: String): Pair<Category, Boolean> {
        val t = " " + text.lowercase() + " "
        for ((cat, words) in compiledSignals) {
            if (words.any { it.containsMatchIn(t) }) return cat to true
        }
        for ((cat, words) in compiledKeywords) {
            if (words.any { it.containsMatchIn(t) }) return cat to true
        }
        return Categories.LAINNYA to false
    }

    /** Kunci aturan merchant: huruf kecil, tanpa nomor cabang dan tanda baca. */
    fun merchantKey(merchant: String): String =
        merchant.lowercase()
            .replace(Regex("""[^a-z ]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
