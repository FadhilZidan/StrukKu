package id.struku.app.domain

import java.util.Calendar

/**
 * Parser struk berbasis aturan, dipakai tanpa internet (pipeline langkah 4, cadangan offline)
 * dan sebagai validasi hasil LLM. Masukannya baris-baris teks hasil OCR ML Kit.
 *
 * Aturan di sini disetel dengan fixture berlabel di app/src/test/resources/receipts
 * (format struk Indonesia + contoh CORD v2). Jalankan ReceiptFixturesTest setelah mengubah aturan.
 */
object ReceiptParser {

    data class Result(
        val merchant: String,
        val timestamp: Long,
        val total: Long,
        val itemCount: Int,
        val itemsSum: Long,
        val paymentMethod: String?,
        val uncertain: Set<String>,
        val confidence: Float,
        val lines: List<String>,
    )

    /** Merek yang dikenali; dicocokkan per kata supaya "ACE" tidak cocok dengan "PLACE". Urutan: yang lebih spesifik dulu. */
    private val knownMerchants = listOf(
        "INDOMARET" to null, "INDO MARET" to "Indomaret", "ALFAMIDI" to null, "ALFA MIDI" to "Alfamidi",
        "ALFAMART" to null, "ALFA MART" to "Alfamart", "SUPER INDO" to "Superindo", "SUPERINDO" to null,
        "HYPERMART" to null, "TRANSMART" to null, "LOTTE MART" to null, "LOTTE GROSIR" to "Lotte Mart", "GIANT" to null,
        "HERO" to null, "RANCH MARKET" to null, "FARMERS MARKET" to null, "K3MART" to "K3Mart",
        "FAMILYMART" to null, "FAMILY MART" to "FamilyMart", "LAWSON" to null, "CIRCLE K" to null,
        "KOPI KENANGAN" to null, "JANJI JIWA" to null, "STARBUCKS" to null, "FORE COFFEE" to null, "TOMORO" to null,
        "POINT COFFEE" to null, "CHATIME" to null, "MIXUE" to null,
        "ROTI'O" to "Roti'O", "HOLLAND BAKERY" to null, "J.CO" to "J.CO", "BREADTALK" to "BreadTalk", "MAKO" to null,
        "MCDONALD'S" to "McDonald's", "MCDONALD" to "McDonald's", "KFC" to null, "HOKBEN" to null, "MIE GACOAN" to null,
        "BURGER KING" to null, "DOMINO'S" to "Domino's", "MARUGAME" to null, "YOSHINOYA" to null, "BAKMI GM" to "Bakmi GM",
        "WAROENG SS" to "Waroeng SS", "RICHEESE" to null, "SOLARIA" to null, "PIZZA HUT" to null,
        "PERTAMINA" to null, "SHELL" to null, "VIVO" to null, "BP" to null,
        "GUARDIAN" to null, "WATSONS" to null, "KIMIA FARMA" to null, "APOTEK K-24" to "Apotek K-24", "CENTURY" to null,
        "GRAMEDIA" to null, "MR.DIY" to "MR.DIY", "MR DIY" to "MR.DIY", "ACE" to null, "IKEA" to null, "UNIQLO" to null, "MINISO" to null,
        "TOKOPEDIA" to null, "SHOPEE" to null, "LAZADA" to null, "GOFOOD" to "GoFood", "GRABFOOD" to "GrabFood",
        "GOJEK" to null, "GRAB" to null, "PLN" to null,
    )

    // ---------- Total ----------
    /** Kata kunci total, dari yang paling bisa dipercaya. Indeks = peringkat (kecil = lebih kuat). */
    private val totalStrong = Regex("""(?i)(gr[a4]nd\s*t[o0]t[a4][l1]|grandtotal|t[o0]t[a4][l1]\s*(bayar|tagihan|pembayaran|paid|due|dibayar|harus\s*dibayar|all|net)|amount\s*due|jumlah\s*(bayar|tagihan)|rp\s*bayar)""")
    private val totalWeak = Regex("""(?i)(t[o0]t[a4][l1]\s*(belanja|harga|penjualan)|(?<![a-z])(jumlah|tagihan|due|netto)(?![a-z])|^\s*(tl|tt)(?![a-z]))""")
    private val totalPlain = Regex("""(?i)(?<![a-z])(t[o0]t[a4][l1]|jotal|tatal|ttl)(?![a-z])""")
    private val totalLast = Regex("""(?i)(?<![a-z])(amount|tarif)(?![a-z])""")

    /** Peringkat baris total: 0 paling bisa dipercaya, -1 bukan baris total. */
    private fun totalRank(l: String): Int = when {
        notTotal.containsMatchIn(l) -> -1
        totalStrong.containsMatchIn(l) -> 0
        totalWeak.containsMatchIn(l) -> 2
        totalPlain.containsMatchIn(l) -> 1
        totalLast.containsMatchIn(l) -> 3
        else -> -1
    }
    private val notTotal = Regex(
        """(?i)(sub[\s.-]*t[o0a4]?t[a4]?[l1]|s\.?ot[o0]t[a4][l1]|subttl|net\s*total|t[o0]t[a4][l1]\s*(item|items|iten|itema|qty|quantity|disc|diskon|hemat|potongan|kembali|kembalian|ongkos|ongkir|makanan|minuman|barang\s*\))|ttl\s*(makanan|minuman)|jumlah\s*(item|iten)|kembali|change|ppn|pajak|tax|hemat|tunai|cash|tendered|uang\s*bayar|volume|liter)"""
    )

    // ---------- Angka ----------
    private val money = Regex("""(?<![\d.,])(\d{1,3}(?:[.,]\d{3})+|\d{3,})(?:[.,]00)?(?![\d])""")
    private val negativeAmount = Regex("""(?:^|\s)-\s*(rp\.?\s*)?\d|\(\s*\d[\d.,]*\s*\)""", RegexOption.IGNORE_CASE)

    // ---------- Tanggal ----------
    private val dateDmy = Regex("""(?<!\d)(\d{1,2})[./-](\d{1,2})[./-](\d{4}|\d{2})(?!\d)""")
    private val dateYmd = Regex("""(?<!\d)(20\d{2})[./-](\d{1,2})[./-](\d{1,2})(?!\d)""")
    private const val MONTHS = "jan(?:uari|uary)?|feb(?:ruari|ruary)?|mar(?:et|ch)?|apr(?:il)?|mei|may|jun(?:i|e)?|jul(?:i|y)?|agu(?:stus)?|agt|aug(?:ust)?|sep(?:t(?:ember)?)?|okt(?:ober)?|oct(?:ober)?|nov(?:ember)?|des(?:ember)?|dec(?:ember)?"
    private val dateDMonY = Regex("""(?i)(?<!\d)(\d{1,2})\s*($MONTHS)\.?\s*,?\s*(\d{4}|\d{2})(?!\d)""")
    private val dateMonDY = Regex("""(?i)(?<![a-z])($MONTHS)\.?\s+(\d{1,2}),?\s+(\d{4})(?!\d)""")
    private val time = Regex("""(?i)(?<![\d.,])([01]?\d|2[0-3])[:.]([0-5]\d)(?:[:.][0-5]\d)?(?!\d)\s*(am|pm)?""")

    // ---------- Item ----------
    /** Baris yang menandai akhir daftar barang. */
    private val summaryStart = Regex(
        """(?i)((?<![a-z])(sub[\s.-]*t[o0a4]?t[a4]?[l1]|s\.?ot[o0]t[a4][l1]|subttl|t[o0]t[a4][l1]|jotal|tatal|ttl|gr[a4]nd\s*t[o0]t[a4][l1]|grandtotal|harga\s*jual|jumlah|tagihan|net\s*total|netto)(?![a-z])|^\s*(tl|tt|due)(?![a-z])|items?\s*:|\d\s*x\s*items|^\s*\d+\s*items?\s*,?\s*$|ongkos\s*kirim|ongkir|biaya|platform\s*fee|(?<![a-z])fare(?![a-z])|tarif(?![a-z]))"""
    )
    /** Baris kepala / info yang punya angka tapi bukan barang. */
    private val headerLine = Regex(
        """(?i)((?<![a-z])(telp|tlp|phone|hp|wa|npwp|kasir|ksr|cashier|member|kartu\s*no|no\.?\s*(struk|trans|ref|nota|pesanan|order|bon)|pt\.?|cv\.?|cabang|kode|meja|table|pax|pos|shift|chk|booking|invoice|inv|order|pesanan|trx|poin|point|saldo|jl\.?|jalan|ruko|kec\.?|kel\.?|kota|www|http|ig|instagram|penjual|nama\s*produk|no\.?\s*pulau|pompa|pump|waktu|tgl|tanggal|jam|masuk|keluar|durasi|id\s*pel|stroom|token)(?![a-z])|@[a-z])"""
    )
    /** Potongan, pajak, dan biaya di dalam daftar barang. */
    private val adjustmentLine = Regex(
        """(?i)(?<![a-z])(disc|diskon|discount|potongan|voucher|hemat|cashback|ppn|pajak|tax|pb\s*1|service|svc|srv|rounding|pembulatan|admin|asuransi|biaya|ongkos)(?![a-z])"""
    )
    private val qtyMarker = Regex("""(?i)(?<![a-z])\d+(?:[.,]\d+)?\s*[x@*](?![a-z]{2})|(?<![a-z])[x@]\s*\d|\d\s*(kg|gr|g|l|pcs|sak|btl)\s*x""")
    private val leadingCode = Regex("""^\s*\d{3,}\s*-?\s*(?=[A-Za-z(])""")
    private val fuel = Regex("""(?i)(?<![a-z])(pertalite|pertamax|biosolar|solar|dexlite|pertamina\s*dex|shell\s*super|v-power|vpower|revvo)(?![a-z])""")
    private val fuelHint = Regex("""(?i)(harga\s*/\s*l|/liter|volume|litres?)""")

    private val skipMerchant = Regex("""(?i)(jl\.?|jalan|telp|npwp|kasir|ksr|struk|no\.|www|http|invoice|\d{4,}|^pt\.?\s|^cv\.?\s)""")

    fun parse(lines: List<String>, now: Long = System.currentTimeMillis()): Result {
        val clean = lines.map { normalizeOcr(it.trim()) }.filter { it.isNotEmpty() }
        val uncertain = mutableSetOf<String>()
        val upper = clean.joinToString("\n").uppercase()

        // ---------- Merchant ----------
        var merchant: String? = merchantFromCompany(clean)
        for ((key, display) in knownMerchants) {
            if (merchant != null) break
            val re = Regex("""(?<![A-Z0-9])${Regex.escape(key)}(?![A-Z])""")
            val idx = clean.take(8).indexOfFirst { re.containsMatchIn(it.uppercase()) }
                .let { if (it >= 0) it else clean.indexOfFirst { l -> re.containsMatchIn(l.uppercase()) } }
            if (idx < 0) continue
            val base = display ?: prettify(key)
            // "INDOMARET" + "JL. KALIURANG KM 5" -> "Indomaret Jl. Kaliurang"
            val street = clean.getOrNull(idx + 1)?.takeIf { it.uppercase().startsWith("JL") }
                ?.split(Regex("""\s+"""))?.take(2)?.joinToString(" ")?.let(::prettify)
            merchant = listOfNotNull(base, street).joinToString(" ")
            break
        }
        if (merchant == null) {
            merchant = clean.take(5).firstOrNull { l ->
                l.count { it.isLetter() } >= 3 && !skipMerchant.containsMatchIn(l) && amountsIn(l).isEmpty() &&
                    !isDateLine(l) && !time.containsMatchIn(l)
            }?.let(::prettify)
            uncertain += "merchant"
        }

        // ---------- Item ----------
        val shift = labelShift(clean)
        val items = findItems(clean, shift)
        var itemAmounts = items.toMutableList()
        // ---------- Total ----------
        var total: Long? = null
        var totalIndex = -1
        run {
            var bestRank = Int.MAX_VALUE
            for ((i, l) in clean.withIndex()) {
                val rank = totalRank(l)
                if (rank < 0 || rank > bestRank) continue
                val amt = positiveAmounts(l).lastOrNull() ?: adjacentAmount(clean, i, shift, itemAmounts.sum()) ?: continue
                // Peringkat sama: ambil yang paling bawah (total setelah pajak biasanya di bawah).
                bestRank = rank; total = amt; totalIndex = i
            }
        }
        val allAmounts = clean.flatMap { positiveAmounts(it) }
        if (total == null) {
            total = allAmounts.maxOrNull()
            uncertain += "total"
        }

        // ---------- Tanggal & jam ----------
        val ts = findTimestamp(clean)
        val timestamp = if (ts == null || ts > now + 60_000) { // tanggal tidak boleh di masa depan
            uncertain += "tanggal"; now
        } else ts

        if (total != null && fuel.containsMatchIn(upper) && fuelHint.containsMatchIn(upper)) {
            itemAmounts = mutableListOf(total!!) // struk SPBU: satu jenis BBM, baris lain adalah harga per liter dan volume
        }
        // Bila jumlah item tidak sama dengan total, coba buang satu baris yang membuat jumlahnya pas
        // (misalnya baris harga yang terbaca dua kali oleh OCR).
        if (total != null && itemAmounts.size > 1 && itemAmounts.sum() != total) {
            val sum = itemAmounts.sum()
            val extra = itemAmounts.indexOfLast { sum - it == total }
            if (extra >= 0) itemAmounts.removeAt(extra)
        }
        val itemsSum = itemAmounts.sum()
        if (itemAmounts.isNotEmpty() && total != null && itemsSum != total) uncertain += "item"

        val payment = when {
            upper.contains("QRIS") -> "QRIS"
            upper.contains("GOPAY") || upper.contains("GO-PAY") -> "GoPay"
            Regex("""(?<![A-Z])OVO(?![A-Z])""").containsMatchIn(upper) -> "OVO"
            Regex("""(?<![A-Z])DANA(?![A-Z])""").containsMatchIn(upper) -> "DANA"
            upper.contains("SHOPEEPAY") -> "ShopeePay"
            Regex("""KREDIT|CREDIT|VISA|MASTER""").containsMatchIn(upper) -> "Kredit"
            Regex("""DEBIT|EDC|(?<![A-Z])(BCA|BNI|BRI|MANDIRI)(?![A-Z])""").containsMatchIn(upper) -> "Debit"
            Regex("""TUNAI|CASH""").containsMatchIn(upper) -> "Tunai"
            else -> null
        }

        val confidence = when {
            "total" in uncertain -> 0.55f
            "tanggal" in uncertain || "merchant" in uncertain -> 0.75f
            "item" in uncertain -> 0.88f
            else -> 0.97f
        }

        return Result(
            merchant = merchant ?: "Struk tanpa nama",
            timestamp = timestamp,
            total = total ?: 0L,
            itemCount = itemAmounts.size,
            itemsSum = itemsSum,
            paymentMethod = payment,
            uncertain = uncertain,
            confidence = confidence,
            lines = clean,
        )
    }

    /**
     * Daftar barang: baris di atas ringkasan (subtotal/total) yang berisi nama + harga.
     * Mendukung format satu baris ("AQUA 1 x 3.500 3.500"), dua baris (nama lalu "1 x 17.000 17.000"),
     * dan barang timbang ("DADA AYAM" lalu "0.856 KG x 62.500 53.500").
     */
    private fun findItems(clean: List<String>, shift: Int): List<Long> {
        var end = clean.indexOfFirst { summaryStart.containsMatchIn(it) }
        if (end < 0) end = clean.size
        // Struk miring: nominal ringkasan terbaca di atas labelnya, jadi baris angka tepat sebelum "HARGA JUAL :" bukan barang.
        if (shift < 0 && end > 0 && isNumericOnly(clean[end - 1])) end--
        val out = mutableListOf<Long>()
        var pendingName = false   // baris nama tanpa harga, menunggu baris angka
        var pendingQty = false    // baris "2 X 13.000" tanpa nama, menunggu baris nama + harga
        var leadingQtyItems = 0   // berapa barang yang ditulis dengan jumlah di depan ("1 EGG TART 13,000")
        for (raw in clean.take(end)) {
            if (headerLine.containsMatchIn(raw) || isDateLine(raw)) { pendingName = false; continue }
            if (adjustmentLine.containsMatchIn(raw) || negativeAmount.containsMatchIn(raw)) { pendingName = false; continue }
            val l = raw.replace(leadingCode, "")
            val amounts = priceAmounts(l)
            val named = hasName(l)
            when {
                amounts.isEmpty() -> {
                    // "+Ice", "Less Sugar", "70%" adalah catatan pesanan; nama barang tanpa harga menunggu baris angka.
                    pendingName = named && !l.trimStart().startsWith("+") && !l.trimStart().startsWith("*")
                    if (!named && qtyMarker.containsMatchIn(l)) pendingQty = true
                }
                named && out.isNotEmpty() && isAddon(l, leadingQtyItems == out.size) -> {
                    // Topping / tambahan ("+ Extra Shot 5.000", "COCONUT JELLY 4,000" di bawah "1 JASMINE MT") ikut barang di atasnya.
                    out[out.lastIndex] += amounts.last(); pendingName = false
                }
                named -> {
                    out += amounts.last(); pendingName = false; pendingQty = false
                    if (leadingQty.containsMatchIn(l)) leadingQtyItems++
                }
                pendingName -> { out += amounts.last(); pendingName = false }
                qtyMarker.containsMatchIn(l) && !pendingQty && amounts.size == 1 -> pendingQty = true
                else -> { out += amounts.last(); pendingQty = false }
            }
        }
        return out.filter { it > 0 }
    }

    private val leadingQty = Regex("""^\s*\d{1,3}\s*(x\s*)?[A-Za-z]""", RegexOption.IGNORE_CASE)
    private val addonWords = Regex("""(?i)^\s*(\d{1,2}\s*)?(\+|extra|add|topping|tambah(an)?|ice|less|large|regular|upsize)(?![a-z])""")

    private fun isAddon(l: String, allPreviousHadQty: Boolean): Boolean =
        addonWords.containsMatchIn(l) ||
            (allPreviousHadQty && !leadingQty.containsMatchIn(l) && !qtyMarker.containsMatchIn(l))

    /** Nama dagang dari nama PT di kepala struk (logo merek sering tidak terbaca OCR). */
    private val companyAliases = listOf(
        Regex("""(?i)ind[o0]mar[c]?[o0]|ind[o0]maret|(?<![a-z0-9])[i1l]dm(?![a-z])""") to "Indomaret",
        Regex("""(?i)sumber\s*alfaria|alfamart""") to "Alfamart",
        Regex("""(?i)midi\s*utama|alfamidi""") to "Alfamidi",
        Regex("""(?i)lion\s*super\s*indo""") to "Superindo",
        Regex("""(?i)matahari\s*putra\s*prima""") to "Hypermart",
    )

    private fun merchantFromCompany(clean: List<String>): String? {
        val head = clean.take(8)
        for ((re, name) in companyAliases) {
            val idx = head.indexOfFirst { re.containsMatchIn(it) }
            if (idx < 0) continue
            // Cabang: "IDM PALAGAN 2" / "INDOMARET SETURAN" -> "Indomaret Palagan 2"; selain itu nama jalan sesudahnya.
            val branch = head.firstNotNullOfOrNull { l ->
                Regex("""(?i)^\s*(?:[i1l]dm|ind[o0]maret|alfamart|alfamidi)\s+([a-z][a-z0-9 .]{2,30})$""").find(l)?.groupValues?.get(1)
            }?.takeIf { !Regex("""(?i)prima|alfaria|trijaya|tbk""").containsMatchIn(it) }
            if (branch != null) return "$name ${prettify(branch)}"
            val street = clean.getOrNull(idx + 1)?.takeIf { it.uppercase().startsWith("JL") }
                ?.split(Regex("""\s+"""))?.take(2)?.joinToString(" ")?.let(::prettify)
            return listOfNotNull(name, street).joinToString(" ")
        }
        return null
    }

    private val labelOnly = Regex("""(?i)^\s*(harga\s*jual|total(\s*(belanja|bayar|disc\.?|item))?|tunai|cash|kembalian|kembali|debit|qris|ppn|non\s*tunai)\s*:?\s*$""")

    /**
     * Bila label ringkasan ("TOTAL :") terpisah dari nominalnya, nominal ada di baris sesudah (+1) atau
     * sebelum (-1) label. Dilihat dari label terakhir: bila tidak ada angka sesudahnya, angkanya ada di atas.
     */
    private fun labelShift(clean: List<String>): Int {
        val labels = clean.indices.filter { labelOnly.containsMatchIn(clean[it]) }
        if (labels.isEmpty()) return 1
        val last = labels.last()
        val after = clean.getOrNull(last + 1)?.let(::isNumericOnly) == true
        val before = clean.getOrNull(last - 1)?.let(::isNumericOnly) == true
        return if (!after && before) -1 else 1
    }

    private fun isNumericOnly(l: String) = l.count { it.isLetter() } <= 3 && positiveAmounts(l).isNotEmpty() && !hasName(l)

    /** Nominal total yang terpisah dari labelnya. Bila tetangga lain cocok dengan jumlah barang, pakai yang itu. */
    private fun adjacentAmount(clean: List<String>, i: Int, shift: Int, itemsSum: Long): Long? {
        fun at(k: Int) = clean.getOrNull(k)?.takeIf(::isNumericOnly)?.let { positiveAmounts(it).lastOrNull() }
        val primary = at(i + shift)
        val other = at(i - shift)
        return if (primary != itemsSum && other != null && other == itemsSum) other else primary
    }

    /**
     * Harga barang di satu baris. Angka yang menempel ke huruf ("600ML", "PCS3", "F4A1/123") adalah ukuran atau kode,
     * dan angka polos tiga digit ("AQUA 600") hanya dianggap harga bila barisnya jelas berformat harga.
     */
    private fun priceAmounts(l: String): List<Long> {
        val ms = money.findAll(l).filter { m ->
            val before = l.getOrNull(m.range.first - 1)
            val after = l.getOrNull(m.range.last + 1)
            val glued = (before != null && (before.isLetter() || before == '/') &&
                !l.substring(0, m.range.first).lowercase().let { it.endsWith("rp") || it.endsWith("x") || it.endsWith("p.") || it.endsWith("idr") }) ||
                (after != null && (after.isLetter() || after == '/'))
            !glued
        }.toList()
        val values = ms.map { it.groupValues[1] }
        return ms.filter { m ->
            val raw = m.groupValues[1]
            raw.contains('.') || raw.contains(',') || raw.length >= 4 || values.size >= 2 || qtyMarker.containsMatchIn(l)
        }.mapNotNull { it.groupValues[1].replace(".", "").replace(",", "").toLongOrNull() }
            .filter { it in 100..100_000_000 }
    }

    /** Masih ada kata (bukan angka, satuan, atau simbol) setelah angka dan satuan dibuang. */
    private fun hasName(l: String): Boolean {
        val words = l.replace(money, " ")
            .replace(Regex("""(?i)(?<![a-z])(rp\.?|idr|x\d*|kg|gr|pcs|sak|btl|ltr?|l)(?![a-z])"""), " ")
            .split(Regex("""[^A-Za-z]+"""))
        return words.any { it.length >= 2 }
    }

    private fun isDateLine(l: String) =
        dateDmy.containsMatchIn(l) || dateYmd.containsMatchIn(l) || dateDMonY.containsMatchIn(l) || dateMonDY.containsMatchIn(l)

    private fun findTimestamp(clean: List<String>): Long? {
        data class D(val idx: Int, val y: Int, val m: Int, val d: Int, val rest: String)
        val found = mutableListOf<D>()
        for ((i, l) in clean.withIndex()) {
            val candidates = listOfNotNull(
                dateYmd.find(l)?.let { D(i, it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt(), l.removeRange(it.range)) },
                dateDmy.find(l)?.let { D(i, it.groupValues[3].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toInt(), l.removeRange(it.range)) },
                dateDMonY.find(l)?.let { D(i, it.groupValues[3].toInt(), month(it.groupValues[2]), it.groupValues[1].toInt(), l.removeRange(it.range)) },
                dateMonDY.find(l)?.let { D(i, it.groupValues[3].toInt(), month(it.groupValues[1]), it.groupValues[2].toInt(), l.removeRange(it.range)) },
            ).map { if (it.y < 100) it.copy(y = it.y + 2000) else it }
            found += candidates.firstOrNull { it.d in 1..31 && it.m in 1..12 && it.y in 2000..2100 } ?: continue
        }
        if (found.isEmpty()) return null
        // Struk parkir punya jam masuk dan keluar: yang dibayar adalah saat keluar.
        val pick = found.firstOrNull { Regex("""(?i)(?<![a-z])(keluar|exit|out)(?![a-z])""").containsMatchIn(clean[it.idx]) } ?: found.first()
        val t = time.find(pick.rest)
            ?: (1..2).firstNotNullOfOrNull { k -> clean.getOrNull(pick.idx + k)?.takeIf { !isDateLine(it) }?.let { time.find(it) } }
            ?: clean.getOrNull(pick.idx - 1)?.let { time.find(it) }
        var hour = t?.groupValues?.get(1)?.toInt() ?: 12
        val ampm = t?.groupValues?.get(3)?.lowercase()
        if (ampm == "pm" && hour < 12) hour += 12
        if (ampm == "am" && hour == 12) hour = 0
        return Calendar.getInstance().apply {
            set(pick.y, pick.m - 1, pick.d, hour, t?.groupValues?.get(2)?.toInt() ?: 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun month(s: String): Int {
        val k = s.lowercase().take(3)
        return when (k) {
            "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "mei", "may" -> 5; "jun" -> 6; "jul" -> 7
            "agu", "agt", "aug" -> 8; "sep" -> 9; "okt", "oct" -> 10; "nov" -> 11; "des", "dec" -> 12
            else -> 0
        }
    }

    /**
     * Perbaiki salah baca karakter OCR yang umum di angka harga:
     * - O/o di tengah angka ("127,3OO") -> 0
     * - l/I/| di dalam angka berpemisah ribuan ("l5.000", "12,50I") -> 1
     * - S/B di dalam angka berpemisah ribuan ("1S.000", "12.B00") -> 5/8
     * - Koma sen ",00" yang hilang ("9.50000" -> "9.500,00")
     * - Pemisah ribuan yang terbaca spasi ("18 000" -> "18.000")
     */
    internal fun normalizeOcr(s: String): String {
        var out = s
        repeat(3) { out = out.replace(Regex("""(?<=\d[.,]?)[Oo](?=[\dOo.,]|\b)"""), "0") }
        // l/I/| sebagai angka 1 di dalam nominal berpemisah ribuan.
        out = out.replace(Regex("""(?<=^|\s|[Rr][Pp]\.?\s?)[lI|](?=\d{0,2}[.,]\d{3}(?!\d))"""), "1")
        out = out.replace(Regex("""(?<=\d[.,]\d{0,2})[lI|](?=\d{0,2}(?:\s|$|[.,]))"""), "1")
        // S -> 5 dan B -> 8 di sekitar pemisah ribuan.
        out = out.replace(Regex("""(?<=\d)S(?=[.,]\d{3}(?!\d))"""), "5")
        out = out.replace(Regex("""(?<=\d[.,])S(?=\d{2}(?!\d))"""), "5")
        out = out.replace(Regex("""(?<=\d)B(?=[.,]\d{3}(?!\d))"""), "8")
        out = out.replace(Regex("""(?<=\d[.,])B(?=\d{2}(?!\d))"""), "8")
        // Pemisah sen hilang sebelum "00" ("9.50000" -> "9.500,00", "10.00000" -> "10.000,00").
        out = out.replace(Regex("""(?<![\d.,])(\d{1,3}(?:[.,]\d{3})+)00(?!\d)"""), "$1,00")
        // Pemisah ribuan terbaca spasi: "1 250 000", "Rp 3 500", "Mineral Water 18 000", "TOTAL : 8 500".
        out = out.replace(Regex("""(?<=\s|^)(\d{1,3}) (\d{3}) (\d{3})(?=\s|$)"""), "$1.$2.$3")
        out = out.replace(Regex("""(?i)(?<=rp\.?\s{0,3})(\d{1,3}) (\d{3})(?!\d)"""), "$1.$2")
        out = out.replace(Regex("""(?<=:\s{1,15})(\d{1,3}) (\d{3})(?=\s*$)"""), "$1.$2")
        out = out.replace(Regex("""(?<=[A-Za-z]\s{1,20}|^)(\d{2,3}) (\d{3})(?=\s*$)"""), "$1.$2")
        return out
    }

    /**
     * Struk panjang (2–3 foto): gabungkan baris tiap foto dan buang baris yang terfoto dua kali
     * di sambungan (akhir foto sebelumnya = awal foto berikutnya).
     */
    fun mergePages(pages: List<List<String>>): List<String> {
        val out = mutableListOf<String>()
        fun norm(s: String) = s.uppercase().replace(Regex("""\s+"""), " ").trim()
        for (page in pages) {
            val p = page.map { it.trim() }.filter { it.isNotEmpty() }
            var overlap = 0
            for (k in minOf(8, out.size, p.size) downTo 1) {
                if ((0 until k).all { norm(out[out.size - k + it]) == norm(p[it]) }) { overlap = k; break }
            }
            out += p.drop(overlap)
        }
        return out
    }

    fun amountsIn(line: String): List<Long> =
        money.findAll(line).mapNotNull { m ->
            m.groupValues[1].replace(".", "").replace(",", "").toLongOrNull()
        }.filter { it in 100..100_000_000 }.toList()

    /** Nominal yang tidak diawali tanda minus (potongan) dan bukan kode panjang tanpa pemisah di awal baris. */
    private fun positiveAmounts(line: String): List<Long> =
        money.findAll(line).filter { m ->
            val before = line.substring(0, m.range.first).trimEnd()
            !before.endsWith("-") && !before.lowercase().endsWith("-rp")
        }.mapNotNull { m -> m.groupValues[1].replace(".", "").replace(",", "").toLongOrNull() }
            .filter { it in 100..100_000_000 }.toList()

    private fun prettify(s: String): String =
        s.lowercase().split(Regex("""\s+""")).joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }.trim()

    /** Struk contoh untuk onboarding dan emulator tanpa kamera. */
    val SAMPLE = listOf(
        "INDOMARET",
        "JL. KALIURANG KM 5",
        "26.11.2026 19:42 KSR 02",
        "AQUA 600ML        1 x 3.500    3.500",
        "ROTI TAWAR        1 x 16.900  16.900",
        "SUSU UHT 1L       2 x 18.500  37.000",
        "TELUR 10 BTR      1 x 24.500  24.500",
        "KANTONG BELANJA   1 x    500     500",
        "PERMEN            1 x  4.000   4.000",
        "TOTAL                         87.400",
        "QRIS                          87.400",
        "TERIMA KASIH",
    )
}
