package id.struku.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Akurasi parser struk pada fixture berlabel di src/test/resources/receipts.
 * - format-indonesia.txt: 37 tata letak struk Indonesia (minimarket, supermarket, SPBU, apotek, resto, kafe, e-commerce, dll.)
 * - indomaret-mlkit.txt: struk Indomaret/Alfamart dengan pola kesalahan ML Kit (header PT, kolom terpecah, qty menempel)
 * - cord-sample.txt: 99 struk CORD v2 (CC BY 4.0), dipakai untuk menyetel aturan
 * - cord-ocr-holdout.txt: 114 struk CORD dengan OCR nyata, TIDAK dipakai untuk menyetel aturan (data uji)
 * Batas di bawah sedikit di bawah hasil saat ini, supaya perubahan aturan yang menurunkan akurasi langsung ketahuan.
 */
class ReceiptFixturesTest {
    private data class Fx(
        val id: String, val merchant: String?, val date: String?, val total: Long?, val items: Int?, val category: String?,
        val lines: List<String>,
    )

    private data class Score(val total: Double, val items: Double, val allOk: Double, val failures: List<String>)

    private val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private val now = fmt.parse("2026-11-28 23:59")!!.time

    private fun load(name: String): List<Fx> {
        val text = javaClass.classLoader!!.getResource("receipts/$name")!!.readText()
        return text.split(Regex("(?m)^=== ")).drop(1).map { block ->
            val ls = block.lines()
            val meta = mutableMapOf("id" to ls[0].removePrefix("id:").trim())
            var i = 1
            while (i < ls.size && Regex("^(merchant|date|total|items|category):").containsMatchIn(ls[i])) {
                val (k, v) = ls[i].split(":", limit = 2); meta[k] = v.trim(); i++
            }
            fun v(k: String) = meta[k]?.takeIf { it != "?" }
            Fx(meta["id"]!!, v("merchant"), v("date"), v("total")?.toLong(), v("items")?.toInt(), v("category"),
                ls.drop(i).filter { it.isNotBlank() })
        }
    }

    private fun score(name: String): Score {
        val fx = load(name)
        var nT = 0; var okT = 0; var okI = 0; var all = 0
        val failures = mutableListOf<String>()
        for (x in fx) {
            val r = ReceiptParser.parse(x.lines, now)
            val errs = mutableListOf<String>()
            x.total?.let { nT++; if (r.total == it) okT++ else errs += "total ${r.total}≠$it" }
            x.items?.let { if (r.itemCount == it) okI++ else errs += "item ${r.itemCount}≠$it" }
            x.merchant?.let { m ->
                val got = r.merchant.lowercase().replace(" ", "")
                if (m.split("|").none { got.contains(it.lowercase().replace(" ", "")) }) errs += "merchant '${r.merchant}'≠'$m'"
            }
            x.date?.let { d ->
                val got = if ("tanggal" in r.uncertain) "-" else fmt.format(r.timestamp)
                if (got != d) errs += "tanggal $got≠$d"
            }
            x.category?.let { c ->
                val got = Categorizer.guess("${r.merchant} ${x.lines.joinToString(" ")}").first.id
                if (got != c) errs += "kategori $got≠$c"
            }
            if (errs.isEmpty()) all++ else failures += "${x.id}: ${errs.joinToString("; ")}"
        }
        val s = Score(okT.toDouble() / nT, okI.toDouble() / fx.size, all.toDouble() / fx.size, failures)
        println("$name: total %.1f%%, item %.1f%%, semua benar %.1f%%".format(s.total * 100, s.items * 100, s.allOk * 100))
        return s
    }

    @Test fun indonesianFormats() {
        val s = score("format-indonesia.txt")
        assertTrue(s.failures.joinToString("\n"), s.allOk >= 0.97)
    }

    @Test fun indomaretMlKitStyle() {
        val s = score("indomaret-mlkit.txt")
        assertTrue(s.failures.joinToString("\n"), s.allOk >= 0.95)
    }

    @Test fun cordTuningSet() {
        val s = score("cord-sample.txt")
        assertTrue(s.failures.joinToString("\n"), s.total >= 0.97 && s.allOk >= 0.88)
    }

    @Test fun cordHoldoutRealOcr() {
        val s = score("cord-ocr-holdout.txt")
        assertTrue(s.failures.joinToString("\n"), s.total >= 0.88 && s.allOk >= 0.60)
    }
}
