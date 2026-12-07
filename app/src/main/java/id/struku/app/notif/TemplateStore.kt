package id.struku.app.notif

import android.content.Context
import id.struku.app.domain.NotificationTemplate
import id.struku.app.domain.NotificationTemplates
import java.io.File

/**
 * Sumber templat notifikasi. Urutan: file `notification_templates.json` di penyimpanan aplikasi
 * (bila ada dan valid), lalu templat bawaan.
 *
 * File itu ditulis oleh [update]. Rencana PRD: panggil [update] dari Firebase Remote Config
 * (`remoteConfig.getString("notification_templates")`) di WorkManager harian, sehingga format
 * notifikasi yang berubah bisa diperbaiki tanpa rilis ulang. Firebase belum dipasang di proyek ini
 * karena butuh `google-services.json` dari proyek Firebase milikmu.
 */
object TemplateStore {
    private const val FILE = "notification_templates.json"
    @Volatile private var cached: List<NotificationTemplate>? = null

    fun templates(context: Context): List<NotificationTemplate> {
        cached?.let { return it }
        val f = File(context.filesDir, FILE)
        val loaded = if (f.exists()) runCatching { NotificationTemplates.fromJson(f.readText()) }.getOrNull() else null
        return (loaded?.takeIf { it.isNotEmpty() } ?: NotificationTemplates.bundled).also { cached = it }
    }

    /** Simpan templat baru (misalnya hasil Remote Config). Mengembalikan false bila JSON tidak valid. */
    fun update(context: Context, json: String): Boolean {
        val list = runCatching { NotificationTemplates.fromJson(json) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return false
        File(context.filesDir, FILE).writeText(json)
        cached = list
        return true
    }

    fun reset(context: Context) {
        File(context.filesDir, FILE).delete()
        cached = null
    }
}
