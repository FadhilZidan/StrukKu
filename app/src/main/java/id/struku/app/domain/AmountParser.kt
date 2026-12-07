package id.struku.app.domain

/**
 * Mengurai nominal gaya Indonesia: "25k", "25rb", "25.000", "1,5jt", "Rp 87.400,00",
 * dan angka terbilang seperti "dua puluh lima ribu" (F-04).
 */
object AmountParser {

    private val numeric = Regex(
        """(?i)(?:rp\.?\s*)?(\d{1,3}(?:[.,]\d{3})+|\d+(?:[.,]\d+)?)\s*(k|rb|ribu|jt|juta)?\b"""
    )

    data class Match(val amount: Long, val range: IntRange)

    /** Nominal angka pertama di [text], beserta posisinya. */
    fun findNumeric(text: String): Match? {
        for (m in numeric.findAll(text)) {
            val value = toAmount(m.groupValues[1], m.groupValues[2]) ?: continue
            if (value <= 0) continue
            return Match(value, m.range)
        }
        return null
    }

    fun toAmount(number: String, suffix: String): Long? {
        val s = suffix.lowercase()
        val mult = when (s) {
            "k", "rb", "ribu" -> 1_000L
            "jt", "juta" -> 1_000_000L
            else -> 1L
        }
        // "25.000" atau "1.250.000" = pemisah ribuan; "1,5" dengan sufiks = desimal.
        val thousandsGrouped = Regex("""\d{1,3}([.,]\d{3})+""").matches(number)
        return if (thousandsGrouped && mult == 1L) {
            number.replace(".", "").replace(",", "").toLongOrNull()
        } else if (thousandsGrouped) {
            number.replace(".", "").replace(",", "").toLongOrNull()?.times(mult)
        } else {
            val d = number.replace(",", ".").toDoubleOrNull() ?: return null
            Math.round(d * mult)
        }
    }

    private val digits = mapOf(
        "nol" to 0, "satu" to 1, "se" to 1, "dua" to 2, "tiga" to 3, "empat" to 4, "lima" to 5,
        "enam" to 6, "tujuh" to 7, "delapan" to 8, "sembilan" to 9,
    )
    private val numberWords = digits.keys + setOf(
        "sepuluh", "sebelas", "belas", "puluh", "ratus", "seratus", "ribu", "seribu", "juta", "sejuta",
    )

    /** Mencari rangkaian angka terbilang di [text]. Mengembalikan nominal dan kata-kata yang dipakai. */
    fun findWords(text: String): Pair<Long, List<String>>? {
        val tokens = text.lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
        var start = -1
        var end = -1
        for ((i, t) in tokens.withIndex()) {
            if (t in numberWords && t != "se") {
                if (start == -1) start = i
                end = i
            } else if (start != -1) break
        }
        if (start == -1) return null
        val used = tokens.subList(start, end + 1)
        val value = wordsToNumber(used)
        return if (value > 0) value to used else null
    }

    fun wordsToNumber(words: List<String>): Long {
        var total = 0L
        var group = 0L
        var pending = 0L
        for (w in words) {
            when (w) {
                "sepuluh" -> group += 10
                "sebelas" -> group += 11
                "seratus" -> group += 100
                "seribu" -> { total += 1_000; group = 0; pending = 0 }
                "sejuta" -> { total += 1_000_000; group = 0; pending = 0 }
                "belas" -> { group += pending + 10; pending = 0 }
                "puluh" -> { group += pending * 10; pending = 0 }
                "ratus" -> { group += pending * 100; pending = 0 }
                "ribu" -> {
                    val g = (group + pending).takeIf { it > 0 } ?: 1
                    total += g * 1_000; group = 0; pending = 0
                }
                "juta" -> {
                    val g = (group + pending).takeIf { it > 0 } ?: 1
                    total += g * 1_000_000; group = 0; pending = 0
                }
                else -> digits[w]?.let { pending = it.toLong() }
            }
        }
        return total + group + pending
    }
}
