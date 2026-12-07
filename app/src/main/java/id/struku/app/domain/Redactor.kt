package id.struku.app.domain

/**
 * Menyamarkan data sensitif sebelum teks OCR atau notifikasi keluar dari HP (pipeline langkah 3).
 * Dipakai oleh [id.struku.app.ai.CloudLlmExtractor] ketika mode cloud diaktifkan.
 */
object Redactor {
    private val card = Regex("""\b(?:\d[ -]?){13,19}\b""")
    private val account = Regex("""(?i)\b(rek(?:ening)?|no\.?\s*rek|acc(?:ount)?)\s*[:.]?\s*\d[\d -]{5,}""")
    private val phone = Regex("""(?:\+62|62|0)8\d{7,11}\b""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")

    fun redact(text: String): String = text
        .replace(account) { it.groupValues[1] + " ••••" }
        .replace(card, "•••• ••••")
        .replace(phone, "08••••")
        .replace(email, "•••@•••")
}
