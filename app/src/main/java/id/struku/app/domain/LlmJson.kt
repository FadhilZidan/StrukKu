package id.struku.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Prompt dan pembacaan JSON untuk LLM cloud (Gemini). Bagian ini murni Kotlin supaya bisa diuji tanpa Android.
 * Prinsip PRD: LLM hanya mengekstrak atau memahami pertanyaan. Angka laporan tetap dihitung dari data lokal,
 * dan hasil LLM selalu divalidasi oleh parser lokal.
 */
object LlmJson {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    // ---------- Struk ----------
    @Serializable
    data class Receipt(
        val merchant: String? = null,
        val date: String? = null,
        val total: Long? = null,
        @SerialName("item_count") val itemCount: Int? = null,
        @SerialName("items_sum") val itemsSum: Long? = null,
        @SerialName("payment_method") val paymentMethod: String? = null,
        val category: String? = null,
        val confidence: Float? = null,
    )

    /**
     * Prompt struk dengan aturan dan contoh few-shot. Contoh dipilih dari kesalahan yang paling sering di fixture
     * (app/src/test/resources/receipts): total tertukar dengan subtotal/tunai, pajak dan topping dihitung sebagai barang,
     * dan tanggal format Indonesia (hari dulu).
     */
    fun receiptPrompt(redactedText: String): String = """
        Kamu mengekstrak data dari teks OCR struk belanja Indonesia. Jawab HANYA JSON dengan kunci:
        merchant (string), date ("yyyy-MM-dd HH:mm" atau null), total (bilangan bulat rupiah),
        item_count (int), items_sum (bilangan bulat rupiah), payment_method (Tunai/QRIS/GoPay/OVO/DANA/ShopeePay/Debit/Kredit atau null),
        category (salah satu: ${Categories.expense.joinToString("/") { it.id }}), confidence (0..1).
        Aturan:
        - total = jumlah yang benar-benar dibayar: GRAND TOTAL / TOTAL BAYAR / TOTAL TAGIHAN, sesudah pajak (PB1, PPN), service, ongkir, dan potongan.
          Bukan SUBTOTAL, HARGA JUAL, TUNAI/CASH (uang yang diserahkan), atau KEMBALIAN.
        - Angka Indonesia memakai titik atau koma sebagai pemisah ribuan: "3,500" dan "3.500" = 3500; ",00" di belakang adalah sen.
        - item_count = banyaknya baris barang. Jangan hitung pajak, service, diskon, voucher, ongkir, biaya layanan,
          catatan pesanan (Less Ice, +Extra Shot, Pedas), atau barang Rp0. Barang dengan jumlah 2 tetap 1 baris.
        - Struk SPBU: item_count 1 (jenis BBM), total = Total Harga.
        - Tanggal ditulis hari dulu: 05.11.26 = 5 November 2026. Struk parkir: pakai waktu KELUAR.
        - merchant = nama toko di bagian atas, bukan nama PT atau alamat. Jangan mengarang; bila tidak terbaca isi null.
        Contoh 1:
        ALFAMART / JL. SETURAN RAYA NO 3 / BERAS SANIA 2KG 1 32,500 32,500 / MINYAK BIMOLI 1L 1 20,000 20,000 /
        Total Item 2 / Total Belanja 52,500 / Voucher 5,000 / Total Bayar 47,500 / Non Tunai 47,500 / Tgl. 02-11-2026 09:12:44
        {"merchant":"Alfamart","date":"2026-11-02 09:12","total":47500,"item_count":2,"items_sum":52500,"payment_method":null,"category":"belanja","confidence":0.95}
        Contoh 2:
        BAKMI JOWO PAK GITO / 23/11/2026 19:30 Kasir: Ani / 2 BAKMI GODOG 56,000 / 1 NASI GORENG 28,000 / 2 ES TEH MANIS 12,000 /
        Subtotal 96,000 / Service 5% 4,800 / PB1 10% 10,080 / Total 110,880 / Tunai 120,000 / Kembali 9,120
        {"merchant":"Bakmi Jowo Pak Gito","date":"2026-11-23 19:30","total":110880,"item_count":3,"items_sum":96000,"payment_method":"Tunai","category":"makan","confidence":0.95}
        Contoh 3:
        PERTAMINA / SPBU 44.552.08 / Waktu : 20/11/2026 07:15:33 / Nama Produk : PERTALITE / Harga/Liter : Rp. 10.000 /
        Volume : 10.00 L / Total Harga : Rp. 100.000 / CASH : Rp. 100.000
        {"merchant":"Pertamina","date":"2026-11-20 07:15","total":100000,"item_count":1,"items_sum":100000,"payment_method":"Tunai","category":"transport","confidence":0.95}
        Teks OCR:
        $redactedText
    """.trimIndent()

    fun parseReceipt(text: String?): Receipt? = decode<Receipt>(text)

    private val dateFmt = "yyyy-MM-dd HH:mm"

    /**
     * Gabungkan hasil parser lokal dengan hasil LLM. Kolom yang ragu menurut parser lokal diisi dari LLM;
     * kolom yang yakin di parser lokal tidak ditimpa, tapi ditandai ragu bila LLM tidak setuju.
     */
    fun merge(local: ReceiptParser.Result, llm: Receipt?, now: Long): Pair<ReceiptParser.Result, String?> {
        if (llm == null) return local to null
        val conf = (llm.confidence ?: .8f).coerceIn(0f, 1f)
        val trust = conf >= .75f
        val uncertain = local.uncertain.toMutableSet()

        var merchant = local.merchant
        val llmMerchant = llm.merchant?.trim()?.takeIf { it.length in 2..40 }
        if (llmMerchant != null && "merchant" in uncertain && trust) { merchant = llmMerchant; uncertain -= "merchant" }

        var total = local.total
        val llmTotal = llm.total?.takeIf { it in 100..1_000_000_000 }
        if (llmTotal != null) {
            when {
                local.total <= 0 || ("total" in uncertain && trust) -> { total = llmTotal; if (trust) uncertain -= "total" }
                llmTotal != local.total -> uncertain += "total"
            }
        }

        var ts = local.timestamp
        val llmTs = llm.date?.let { d -> runCatching { SimpleDateFormat(dateFmt, Locale.US).parse(d)?.time }.getOrNull() }
            ?.takeIf { it <= now + 24 * 3600_000L && it >= now - 366L * 24 * 3600_000L }
        if (llmTs != null && "tanggal" in uncertain && trust) { ts = llmTs; uncertain -= "tanggal" }

        var itemCount = local.itemCount
        var itemsSum = local.itemsSum
        if ((local.itemCount == 0 || "item" in uncertain) && (llm.itemCount ?: 0) > 0) {
            itemCount = llm.itemCount ?: 0
            itemsSum = llm.itemsSum ?: itemsSum
            if (trust) uncertain -= "item"
        }

        val confidence = if (uncertain.isEmpty()) maxOf(local.confidence, minOf(conf, .97f)) else minOf(local.confidence, .9f)
        val category = llm.category?.takeIf { c -> Categories.expense.any { it.id == c } }
        return local.copy(
            merchant = merchant, total = total, timestamp = ts, itemCount = itemCount, itemsSum = itemsSum,
            paymentMethod = local.paymentMethod ?: llm.paymentMethod, uncertain = uncertain, confidence = confidence,
        ) to category
    }

    // ---------- Notifikasi ----------
    @Serializable
    data class Notif(
        @SerialName("is_payment") val isPayment: Boolean = false,
        @SerialName("is_income") val isIncome: Boolean = false,
        val amount: Long? = null,
        val merchant: String? = null,
        val confidence: Float? = null,
    )

    fun notifPrompt(app: String, redactedText: String): String = """
        Notifikasi dari aplikasi $app. Tentukan apakah ini pembayaran atau uang masuk yang benar-benar terjadi
        (bukan promo, OTP, atau iklan). Jawab HANYA JSON: is_payment (bool), is_income (bool), amount (bilangan bulat rupiah atau null),
        merchant (nama toko/penerima singkat atau null), confidence (0..1).
        Notifikasi: $redactedText
    """.trimIndent()

    fun parseNotif(text: String?): Notif? = decode<Notif>(text)

    /** Hasil LLM dipakai bila yakin; keyakinan dibatasi 0,9 supaya draf tetap dicek di kotak masuk. */
    fun improve(parsed: NotificationParser.Parsed, llm: Notif?): NotificationParser.Parsed {
        if (llm == null || !llm.isPayment) return parsed
        val amount = llm.amount?.takeIf { it in 100..1_000_000_000 } ?: return parsed
        val conf = (llm.confidence ?: .7f).coerceIn(0f, 1f)
        if (conf < .6f) return parsed
        if (parsed.amount > 0 && parsed.amount != amount) return parsed
        val merchant = llm.merchant?.trim()?.takeIf { it.length in 2..40 } ?: parsed.merchant
        return parsed.copy(amount = amount, merchant = merchant, confidence = minOf(conf, .9f), matched = true)
    }

    // ---------- Asisten ----------
    @Serializable
    data class Intent(
        val intent: String = "unknown",
        val category: String? = null,
        val merchant: String? = null,
    )

    fun assistantPrompt(question: String): String = """
        Ubah pertanyaan keuangan pribadi berbahasa Indonesia menjadi kueri. Jawab HANYA JSON:
        intent: salah satu top_category, compare_last_month, category_total, merchant_total, subscriptions, month_total, unknown.
        category: salah satu ${Categories.expense.joinToString("/") { it.id }} (hanya untuk category_total).
        merchant: nama merchant (hanya untuk merchant_total).
        Jangan menghitung angka apa pun.
        Pertanyaan: $question
    """.trimIndent()

    fun parseIntent(text: String?): Assistant.Query? {
        val i = decode<Intent>(text) ?: return null
        return when (i.intent) {
            "top_category" -> Assistant.Query.TopCategory
            "compare_last_month" -> Assistant.Query.CompareLastMonth
            "subscriptions" -> Assistant.Query.Subscriptions
            "month_total" -> Assistant.Query.MonthTotal
            "category_total" -> Categories.expense.firstOrNull { it.id == i.category }?.let { Assistant.Query.CategoryTotal(it) }
            "merchant_total" -> i.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let { Assistant.Query.MerchantTotal(it) }
            else -> Assistant.Query.Unknown
        }
    }

    /** LLM kadang membungkus JSON dengan ```json ... ```; ambil objek pertama saja. */
    private inline fun <reified T> decode(text: String?): T? {
        if (text.isNullOrBlank()) return null
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { json.decodeFromString<T>(text.substring(start, end + 1)) }.getOrNull()
    }
}
