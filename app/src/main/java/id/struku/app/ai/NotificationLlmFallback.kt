package id.struku.app.ai

import android.content.Context
import id.struku.app.cloud.Gemini
import id.struku.app.domain.LlmJson
import id.struku.app.domain.NotificationParser
import id.struku.app.domain.Redactor

/**
 * Cadangan untuk notifikasi yang tidak cocok dengan templat mana pun (F-02): teks disamarkan,
 * dikirim ke Gemini, dan hasilnya dipakai bila yakin. Tanpa Firebase atau dalam mode offline,
 * draf tetap dibuat dengan keyakinan rendah (chip kuning) supaya pengguna mengeceknya.
 */
object NotificationLlmFallback {
    suspend fun improve(
        context: Context,
        app: String,
        title: String?,
        text: String?,
        parsed: NotificationParser.Parsed,
        offline: Boolean,
    ): NotificationParser.Parsed {
        if (offline || parsed.matched) return parsed
        val redacted = Redactor.redact(listOfNotNull(title, text).joinToString(". ")).take(600)
        val answer = Gemini.json(context, LlmJson.notifPrompt(app, redacted), timeoutMs = 8_000) ?: return parsed
        return LlmJson.improve(parsed, LlmJson.parseNotif(answer))
    }
}
