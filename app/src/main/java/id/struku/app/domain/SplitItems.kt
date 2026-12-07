package id.struku.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Split bill per item: tiap baris struk bisa diberikan ke satu orang atau dibagi beberapa orang,
 * pajak dan service dibagi proporsional terhadap subtotal masing-masing, dan total per orang selalu
 * berjumlah tepat sama dengan total struk (sisa pembulatan rupiah ditanggung pembayar, orang ke-0).
 *
 * Semua hitungan memakai rupiah bulat (Long) supaya tidak ada selisih koma.
 */
@Serializable
data class BillItem(
    val name: String,
    /** Harga baris (sudah dikali jumlah). */
    val price: Long,
    val qty: Int = 1,
    /** Indeks orang di [Bill.people]. Kosong artinya dibagi rata ke semua orang. */
    val people: List<Int> = emptyList(),
)

@Serializable
data class Bill(
    val items: List<BillItem>,
    val tax: Long = 0,
    val service: Long = 0,
    val discount: Long = 0,
    /** Total di struk. 0 bila tidak diketahui; dipakai sebagai patokan supaya pembulatan pas. */
    val total: Long = 0,
    /** Orang ke-0 selalu pembayar ("Kamu"). */
    val people: List<String> = listOf(ItemSplit.ME),
) {
    val itemsSum: Long get() = items.sumOf { it.price }
    /** Total yang dibagi: total struk bila ada, kalau tidak subtotal + pajak + service − diskon. */
    val grandTotal: Long get() = if (total > 0) total else (itemsSum + tax + service - discount).coerceAtLeast(0)
}

object ItemSplit {
    const val ME = "Kamu"

    data class Portion(val name: String, val amount: Long, val sharedWith: Int)

    data class Share(
        val person: Int,
        val name: String,
        val portions: List<Portion>,
        val subtotal: Long,
        /** Bagian pajak + service − diskon (dan pembulatan agar pas dengan total struk). */
        val extra: Long,
        val total: Long,
    )

    /** Orang yang memakan item ini. */
    fun eaters(item: BillItem, people: Int): List<Int> =
        item.people.filter { it in 0 until people }.distinct().sorted().ifEmpty { (0 until people).toList() }

    fun compute(bill: Bill): List<Share> {
        val n = bill.people.size.coerceAtLeast(1)
        val portions = List(n) { mutableListOf<Portion>() }
        val sub = LongArray(n)
        for (item in bill.items) {
            val who = eaters(item, n)
            val parts = splitEven(item.price, who.size, payerFirst = who.first() == 0)
            who.forEachIndexed { k, p ->
                sub[p] += parts[k]
                portions[p] += Portion(item.name, parts[k], who.size)
            }
        }
        val itemsSum = sub.sum()
        val extraTotal = bill.grandTotal - itemsSum
        val extras = if (itemsSum > 0) proportional(extraTotal, sub) else splitEven(extraTotal, n, true).toLongArray()
        return (0 until n).map { p ->
            Share(p, bill.people.getOrElse(p) { "Orang ${p + 1}" }, portions[p], sub[p], extras[p], sub[p] + extras[p])
        }
    }

    /** Bagi rata; sisa rupiah ke orang pertama (pembayar bila ikut). */
    private fun splitEven(amount: Long, k: Int, payerFirst: Boolean): List<Long> {
        if (k <= 0) return emptyList()
        val base = Math.floorDiv(amount, k.toLong())
        val rem = amount - base * k
        return List(k) { i -> base + if (payerFirst && i == 0) rem else if (!payerFirst && i == k - 1) rem else 0 }
    }

    /** Bagi [amount] sebanding [weights], metode sisa terbesar; selisih akhir ke orang ke-0. */
    fun proportional(amount: Long, weights: LongArray): LongArray {
        val sum = weights.sum()
        val out = LongArray(weights.size)
        if (sum <= 0 || weights.isEmpty()) { if (out.isNotEmpty()) out[0] = amount; return out }
        val sign = if (amount < 0) -1 else 1
        val a = amount * sign
        val rems = LongArray(weights.size)
        for (i in weights.indices) {
            val num = a.toBigInteger() * weights[i].toBigInteger()
            out[i] = (num / sum.toBigInteger()).toLong()
            rems[i] = (num % sum.toBigInteger()).toLong()
        }
        var left = a - out.sum()
        val order = weights.indices.sortedWith(compareByDescending<Int> { rems[it] }.thenBy { it })
        var j = 0
        while (left > 0 && order.isNotEmpty()) { out[order[j % order.size]]++; left--; j++ }
        for (i in out.indices) out[i] *= sign
        return out
    }

    /** Pesan tagihan rapi untuk WhatsApp (pakai *tebal* ala WhatsApp). */
    fun message(bill: Bill, share: Share, merchant: String, date: String, payer: String = ME): String = buildString {
        val greet = if (share.person == 0) "Rincian bagianku" else "Halo ${share.name}, ini tagihan split bill kita"
        appendLine("$greet 🧾")
        appendLine("*$merchant* · $date")
        appendLine()
        for (p in share.portions) {
            val shared = if (p.sharedWith > 1) " (bagi ${p.sharedWith})" else ""
            appendLine("• ${p.name}$shared  ${Rupiah.format(p.amount)}")
        }
        if (share.extra != 0L) {
            val label = when {
                bill.tax > 0 && bill.service > 0 -> "Pajak & service"
                bill.tax > 0 -> "Pajak"
                bill.service > 0 -> "Service"
                share.extra < 0 -> "Diskon"
                else -> "Pembulatan"
            }
            appendLine("• $label  ${Rupiah.format(share.extra)}")
        }
        appendLine()
        appendLine("*Total: ${Rupiah.format(share.total)}*")
        if (share.person != 0) {
            appendLine()
            append("Transfer ke ${payer.takeUnless { it == ME } ?: "aku"} ya. Makasih! 🙏")
        }
        appendLine()
        appendLine()
        append("Dihitung dengan StruKu")
    }.trimEnd()

    /** Ringkasan semua orang dalam satu pesan, untuk dikirim ke grup. */
    fun summary(bill: Bill, shares: List<Share>, merchant: String, date: String): String = buildString {
        appendLine("Split bill *$merchant* · $date 🧾")
        appendLine()
        for (s in shares) appendLine("• ${s.name}: *${Rupiah.format(s.total)}*")
        appendLine()
        appendLine("Total ${Rupiah.format(bill.grandTotal)} (pajak & service dibagi sesuai pesanan)")
        append("Dihitung dengan StruKu")
    }

    // ---------- Simpan di kolom transaksi ----------
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun encode(bill: Bill): String = if (bill.items.isEmpty()) "" else json.encodeToString(Bill.serializer(), bill)
    fun decode(s: String): Bill? = if (s.isBlank()) null else runCatching { json.decodeFromString(Bill.serializer(), s) }.getOrNull()
}

/** Ambil nama barang + harga, pajak, service, dan diskon dari baris OCR struk. */
object BillItems {
    private val money = Regex("""(?<![\d.,\p{L}])(\d{1,3}(?:[.,]\d{3})+|\d{3,})(?:[.,]00)?(?![\d\p{L}%])""")
    private val qtyX = Regex("""(?i)(?<![\d.,])(\d{1,2})\s*[x@*]\s*(?:rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d{3,})""")
    private val leadingQty = Regex("""^\s*(\d{1,2})\s*(?:x\s*)?(?=[A-Za-z])""", RegexOption.IGNORE_CASE)
    private val trailingQty = Regex("""(?i)\s+x?(\d{1,2})x?\s*$""")
    private val tax = Regex("""(?i)(?<![a-z])(ppn|pajak|tax|pb1|pb\s*1|pbjt|vat)(?![a-z])""")
    private val service = Regex("""(?i)(service|servis|svc|layanan|s\.?charge|serv\.?\s*ch)""")
    private val discount = Regex("""(?i)(disc|diskon|discount|potongan|voucher|promo|hemat)""")
    private val stop = Regex("""(?i)(?<![a-z])(sub[\s.-]*t[o0a4]?t[a4]?[l1]|s\.?ot[o0]t[a4][l1]|subttl|gr[a4]nd\s*t[o0]t[a4][l1]|t[o0]t[a4][l1]|jotal|tatal|ttl|harga\s*jual|anda\s*hemat|pembulatan|rounding|jumlah|tagihan|netto|tunai|non\s*tunai|cash|kembalian|kembali|change|bayar|qris|debit|kredit|gopay|ovo|dana|shopeepay)(?![a-z])""")
    private val header = Regex("""(?i)(jl\.?\s|jalan|telp|tlp|phone|npwp|kasir|ksr|cashier|meja|table|order|no\.?\s*(nota|bill|struk|trx)|tanggal|tgl|date|jam|time|pelanggan|customer|waiter|pelayan|terima\s*kasih|thank)""")
    private val date = Regex("""\d{1,2}[./-]\d{1,2}[./-]\d{2,4}|\d{1,2}:\d{2}""")

    data class Parsed(val items: List<BillItem>, val tax: Long, val service: Long, val discount: Long)

    fun parse(lines: List<String>): Parsed {
        val items = mutableListOf<BillItem>()
        var t = 0L; var s = 0L; var d = 0L
        var pendingName: String? = null
        var pendingQty = 1
        var inSummary = false
        for (raw in lines.map { ReceiptParser.normalizeOcr(it.trim()) }.filter { it.isNotEmpty() }) {
            val amounts = money.findAll(raw).map { toLong(it.groupValues[1]) }.filter { it > 0 }.toList()
            val words = name(raw)
            when {
                tax.containsMatchIn(raw) && amounts.isNotEmpty() -> { t += amounts.last(); pendingName = null; continue }
                service.containsMatchIn(raw) && amounts.isNotEmpty() -> { s += amounts.last(); pendingName = null; continue }
                discount.containsMatchIn(raw) || Regex("""(?:^|\s)-\s*(rp\.?\s*)?\d""").containsMatchIn(raw) -> {
                    if (amounts.isNotEmpty() && items.isNotEmpty()) d += amounts.last()
                    pendingName = null; continue
                }
                // Setelah subtotal/total hanya pajak, service, dan diskon yang dibaca.
                stop.containsMatchIn(raw) -> { pendingName = null; if (items.isNotEmpty()) inSummary = true; continue }
                inSummary -> continue
                header.containsMatchIn(raw) || date.containsMatchIn(raw) -> { pendingName = null; continue }
            }
            if (amounts.isEmpty()) {
                // Nama barang di satu baris, "2 x 15.000   30.000" di baris berikutnya.
                if (words.length >= 3) {
                    pendingName = words
                    pendingQty = leadingQty.find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                }
                continue
            }
            val qx = qtyX.find(raw)
            var qty = qx?.groupValues?.get(1)?.toIntOrNull()
                ?: leadingQty.find(raw)?.groupValues?.get(1)?.toIntOrNull()
                ?: pendingQty.takeIf { pendingName != null && words.isEmpty() } ?: 1
            if (qx == null && leadingQty.find(raw) == null) {
                trailingQty.find(raw.replace(money, " "))?.groupValues?.get(1)?.toIntOrNull()?.let { qty = it }
            }
            val unit = qx?.groupValues?.get(2)?.let(::toLong)
            var price = amounts.last()
            if (unit != null && price == unit && qty > 1) price = unit * qty
            val label = words.ifBlank { pendingName ?: "" }
            pendingName = null; pendingQty = 1
            if (label.length < 2 || price <= 0) continue
            items += BillItem(tidy(label), price, qty.coerceIn(1, 99))
        }
        return Parsed(items, t, s, d)
    }

    /** Bill siap dibagi dari baris OCR dan total struk. */
    fun billFrom(lines: List<String>, total: Long): Bill {
        val p = parse(lines)
        return Bill(p.items, p.tax, p.service, p.discount, total)
    }

    private fun toLong(s: String) = s.replace(".", "").replace(",", "").toLongOrNull() ?: 0L

    private fun name(l: String): String = l.replace(qtyX, " ").replace(money, " ")
        .replace(leadingQty, " ")
        .replace(Regex("""(?i)(?<![a-z])(rp\.?|idr|pcs|porsi|x)(?![a-z])"""), " ")
        .replace(Regex("""[^\p{L}\d&'()/+.-]+"""), " ")
        .replace(Regex("""(?<![\p{L}])\d{1,2}\s*$"""), " ")
        .trim(' ', '.', '-', '/')
        .replace(Regex("""\s+"""), " ")
        .takeIf { w -> w.count { it.isLetter() } >= 2 } ?: ""

    /** "ES TEH MANIS" -> "Es Teh Manis". */
    private fun tidy(s: String): String =
        if (s.any { it.isLowerCase() }) s
        else s.lowercase(ID_LOCALE).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(ID_LOCALE) } }

    /** Struk contoh untuk mencoba split bill (sesuai adegan video promo). */
    val SAMPLE = listOf(
        "BAKSO PAK MAN",
        "Jl. Gejayan No. 12, Sleman",
        "28/11/2026 19:20  Meja 4",
        "Bakso Urat Jumbo   2 x 28.000   56.000",
        "Mie Ayam Bakso     1 x 22.000   22.000",
        "Es Teh Manis       3 x  6.000   18.000",
        "Kerupuk            1 x  8.000    8.000",
        "SUBTOTAL                       104.000",
        "PB1 10%                         10.400",
        "Service 5%                       5.200",
        "TOTAL                          119.600",
        "TUNAI                          120.000",
    )
}
