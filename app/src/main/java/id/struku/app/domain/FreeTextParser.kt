package id.struku.app.domain

/**
 * Ketik bebas gaya chat (F-04): "kopi 25k, parkir 5rb" menjadi dua draf.
 * Awali dengan "+" untuk pemasukan, misalnya "+gaji 7jt".
 */
object FreeTextParser {

    data class Item(
        val description: String,
        val amount: Long,
        val isIncome: Boolean,
        val category: Category,
        val confident: Boolean,
    )

    private val splitter = Regex("""\s*(?:,|;|\n|\s+dan\s+|\s+sama\s+|\s+terus\s+)\s*""", RegexOption.IGNORE_CASE)
    private val filler = Regex("""(?i)\b(tadi|beli|bayar|buat|untuk|habis|rp)\b""")

    fun parse(input: String): List<Item> =
        input.split(splitter).mapNotNull { parseSegment(it.trim()) }

    private fun parseSegment(raw: String): Item? {
        if (raw.isBlank()) return null
        var text = raw
        val income = text.startsWith("+") || Regex("""(?i)\b(gaji|terima|dapat|bonus|thr)\b""").containsMatchIn(text)
        text = text.removePrefix("+").trim()

        val amount: Long
        var desc: String
        val numeric = AmountParser.findNumeric(text)
        if (numeric != null) {
            amount = numeric.amount
            desc = text.removeRange(numeric.range)
        } else {
            val words = AmountParser.findWords(text) ?: return null
            amount = words.first
            desc = text.split(Regex("""\s+"""))
                .filterNot { it.lowercase() in words.second }
                .joinToString(" ")
        }
        desc = desc.replace(filler, " ").replace(Regex("""\s+"""), " ").trim().trim('-', ':', '.')
        if (desc.isBlank()) desc = if (income) "Pemasukan" else "Pengeluaran"
        desc = desc.replaceFirstChar { it.uppercase() }

        val (cat, confident) = if (income) Categories.PEMASUKAN to true else Categorizer.guess(desc)
        return Item(desc, amount, income, cat, confident)
    }
}
