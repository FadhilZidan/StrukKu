package id.struku.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Templat notifikasi pembayaran (F-02). Templat bawaan ada di [NotificationTemplates.bundled];
 * versi yang lebih baru bisa ditimpa tanpa rilis ulang lewat [id.struku.app.notif.TemplateStore]
 * (file JSON yang diisi oleh sinkronisasi Remote Config).
 */
@Serializable
data class NotificationTemplate(
    /** Regex Java, satu grup tangkap = nama merchant. */
    val pattern: String,
    val confidence: Float = 0.97f,
    /** Paket aplikasi yang memakai templat ini; null = semua aplikasi. */
    val app: String? = null,
    val note: String = "",
)

object NotificationTemplates {
    val bundled: List<NotificationTemplate> = listOf(
        NotificationTemplate("""(?i)pembayaran\s+rp\.?\s?[\d.,]+\s+(?:ke|di)\s+(.+?)\s+(?:berhasil|sukses)""", note = "GoPay: Pembayaran Rp25.000 ke Kopi Kenangan berhasil"),
        NotificationTemplate("""(?i)berhasil\s+(?:bayar|membayar)\s+rp\.?\s?[\d.,]+\s+(?:ke|di)\s+([^.,!\n]+)""", note = "DANA: Kamu berhasil bayar Rp25.000 ke Kopi Kenangan"),
        NotificationTemplate("""(?i)(?:pembayaran|transaksi)\s+(?:berhasil|sukses)\s+(?:di|ke)\s+(.+?)\s+(?:sebesar|senilai|rp)""", note = "OVO/ShopeePay: Pembayaran berhasil di X sebesar Rp25.000"),
        NotificationTemplate("""(?i)(?:qris|debit|transaksi)\s+rp\.?\s?[\d.,]+\s+(?:di|ke|pada)\s+([^.,!\n]+)""", note = "BCA/livin': Transaksi QRIS Rp25.000 di KOPI KENANGAN"),
        NotificationTemplate("""(?i)\b(?:ke|di|kepada)\s+([A-Z][\w&' .-]{2,40}?)(?:\s+(?:berhasil|sukses|pada|tanggal)|[.,!]|$)""", confidence = 0.82f, note = "Umum"),
    )

    private val json = Json { ignoreUnknownKeys = true }
    fun fromJson(text: String): List<NotificationTemplate> = json.decodeFromString(ListSerializer(NotificationTemplate.serializer()), text)
    fun toJson(list: List<NotificationTemplate>): String = json.encodeToString(ListSerializer(NotificationTemplate.serializer()), list)
}

object NotificationParser {

    /** [matched] false berarti tidak ada templat yang cocok: kandidat untuk cadangan LLM. */
    data class Parsed(val amount: Long, val merchant: String, val confidence: Float, val matched: Boolean = true)

    private val ignore = Regex(
        """(?i)\b(otp|kode verifikasi|kode rahasia|jangan berikan|promo|voucher|diskon|cashback hingga|gratis ongkir|undian|menang)\b"""
    )
    private val paymentWords = Regex("""(?i)\b(pembayaran|bayar|dibayar|transaksi|transfer|terpotong|debit|qris|berhasil|sukses)\b""")
    private val incomingWords = Regex("""(?i)\b(diterima|masuk|menerima|top ?up berhasil|isi saldo)\b""")
    private val amount = Regex("""(?i)rp\.?\s?(\d{1,3}(?:[.,]\d{3})+|\d+)(?:[.,]\d{2})?""")
    private val cache = HashMap<String, Regex?>()

    private fun regex(p: String): Regex? = synchronized(cache) {
        cache.getOrPut(p) { runCatching { Regex(p) }.getOrNull() }
    }

    fun parse(
        title: String?,
        text: String?,
        packageName: String? = null,
        templates: List<NotificationTemplate> = NotificationTemplates.bundled,
    ): Parsed? {
        val full = listOfNotNull(title, text).joinToString(". ").trim()
        if (full.isBlank()) return null
        if (ignore.containsMatchIn(full)) return null
        if (!paymentWords.containsMatchIn(full)) return null
        if (incomingWords.containsMatchIn(full)) return null // pemasukan dicatat manual dulu (keputusan desain)

        val amt = amount.find(full)?.groupValues?.get(1)
            ?.replace(".", "")?.replace(",", "")?.toLongOrNull() ?: return null
        if (amt <= 0) return null

        for (t in templates) {
            if (t.app != null && packageName != null && t.app != packageName) continue
            val m = regex(t.pattern)?.find(full) ?: continue
            val merchant = m.groupValues.getOrNull(1)?.trim()?.trimEnd('.', '!')?.takeIf { it.length >= 2 } ?: continue
            val pretty = if (merchant == merchant.uppercase()) {
                merchant.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            } else merchant
            return Parsed(amt, pretty, t.confidence)
        }
        return Parsed(amt, "Pembayaran", 0.6f, matched = false)
    }
}
