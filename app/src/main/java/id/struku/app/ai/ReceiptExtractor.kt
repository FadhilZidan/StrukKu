package id.struku.app.ai

import android.content.Context
import id.struku.app.cloud.Gemini
import id.struku.app.domain.LlmJson
import id.struku.app.domain.ReceiptParser
import id.struku.app.domain.Redactor

/**
 * Langkah "Ekstrak" di pipeline scan. [RuleBasedExtractor] offline penuh;
 * [CloudLlmExtractor] menambahkan Gemini untuk kolom yang ragu.
 */
interface ReceiptExtractor {
    /** Hasil ekstraksi + saran kategori dari LLM (bila ada). */
    suspend fun extract(ocrLines: List<String>): Pair<ReceiptParser.Result, String?>
}

class RuleBasedExtractor : ReceiptExtractor {
    override suspend fun extract(ocrLines: List<String>) = ReceiptParser.parse(ocrLines) to null
}

/**
 * Pipeline PRD: parser lokal dulu -> samarkan teks -> Gemini (JSON) -> validasi & gabung dengan hasil lokal.
 * Gemini hanya dipanggil bila ada kolom yang ragu, supaya hemat kuota dan data yang keluar seminimal mungkin.
 * Bila Firebase belum dipasang atau jaringan gagal, hasil parser lokal yang dipakai.
 */
class CloudLlmExtractor(private val context: Context) : ReceiptExtractor {
    override suspend fun extract(ocrLines: List<String>): Pair<ReceiptParser.Result, String?> {
        val local = ReceiptParser.parse(ocrLines)
        if (local.uncertain.isEmpty() && local.total > 0) return local to null
        val redacted = Redactor.redact(ocrLines.take(80).joinToString("\n"))
        val answer = Gemini.json(context, LlmJson.receiptPrompt(redacted)) ?: return local to null
        return LlmJson.merge(local, LlmJson.parseReceipt(answer), System.currentTimeMillis())
    }
}
