package id.struku.app.notif

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import id.struku.app.StruKuApp
import id.struku.app.ai.NotificationLlmFallback
import id.struku.app.data.NotificationApps
import id.struku.app.data.Source
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.NotificationParser
import id.struku.app.CrashLog
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Membaca notifikasi pembayaran dari aplikasi yang dipilih pengguna (F-02).
 * Berbasis event (tanpa polling). Isi notifikasi tidak disimpan; hanya draf transaksi yang dibuat.
 */
class PaymentNotificationListener : NotificationListenerService() {
    // Kesalahan apa pun di sini tidak boleh menutup aplikasi: catat saja dan abaikan notifikasinya.
    private val guard = CoroutineExceptionHandler { _, e -> CrashLog.note("notif", e) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + guard)

    /** Notifikasi yang sama sering diposting ulang dalam beberapa detik; dedup hanya dalam jendela singkat agar transaksi berulang tidak hilang. */
    private val seen = object : LinkedHashMap<String, Long>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 200
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        // Cek paket dulu, sebelum menyentuh isi notifikasi (extras dari aplikasi lain bisa gagal dibaca).
        val appInfo = NotificationApps.byPackage(pkg) ?: return
        val (title, text) = try {
            val extras = sbn.notification?.extras ?: return
            val mainText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(". ")
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() to mainText?.toString()
        } catch (e: Exception) {
            CrashLog.note("notif-extras", e)
            return
        }
        val postTime = sbn.postTime
        val app = StruKuApp.instance
        scope.launch {
            val settings = app.prefs.current()
            if (!NotificationApps.isAllowed(pkg, settings.allowedApps)) return@launch
            val dedupKey = "$pkg|$title|$text"
            val isDupPost = synchronized(seen) {
                val prev = seen[dedupKey]
                if (prev != null && kotlin.math.abs(postTime - prev) < DEDUP_WINDOW_MS) {
                    true
                } else {
                    seen[dedupKey] = postTime
                    false
                }
            }
            if (isDupPost) return@launch
            val raw = NotificationParser.parse(title, text, pkg, TemplateStore.templates(app)) ?: return@launch
            val parsed = NotificationLlmFallback.improve(app, appInfo.name, title, text, raw, settings.offlineMode)
            val repo = app.repository
            val (cat, fromRule) = repo.categorize(parsed.merchant)
            repo.addDraft(
                TransactionEntity(
                    amount = parsed.amount,
                    merchant = parsed.merchant,
                    category = cat,
                    timestamp = postTime,
                    source = Source.NOTIF,
                    confidence = if (fromRule) maxOf(parsed.confidence, 0.96f) else parsed.confidence,
                    sourceApp = appInfo.name,
                    paymentMethod = appInfo.name,
                ),
                autoConfirmHigh = settings.autoConfirmHigh,
            )
            if (settings.autoConfirmHigh) id.struku.app.widget.StruKuWidget.refresh(app)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 60_000L

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, PaymentNotificationListener::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
