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

    /** Notifikasi yang sama sering diposting ulang (diperbarui); jangan jadikan draf dua kali. */
    private val seen = object : LinkedHashMap<String, Boolean>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 200
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        // Cek paket dulu, sebelum menyentuh isi notifikasi (extras dari aplikasi lain bisa gagal dibaca).
        if (NotificationApps.byPackage(pkg) == null) return
        val (title, text) = try {
            val extras = sbn.notification?.extras ?: return
            extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() to
                (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        } catch (e: Exception) {
            CrashLog.note("notif-extras", e)
            return
        }
        val dedupKey = "$pkg|$title|$text"
        synchronized(seen) { if (seen.put(dedupKey, true) != null) return }
        val app = StruKuApp.instance
        scope.launch {
            val settings = app.prefs.current()
            if (pkg !in settings.allowedApps) return@launch
            val raw = NotificationParser.parse(title, text, pkg, TemplateStore.templates(app)) ?: return@launch
            val parsed = NotificationLlmFallback.improve(app, NotificationApps.byPackage(pkg)?.name ?: pkg, title, text, raw, settings.offlineMode)
            val repo = app.repository
            val (cat, fromRule) = repo.categorize(parsed.merchant)
            val appInfo = NotificationApps.byPackage(pkg)
            repo.addDraft(
                TransactionEntity(
                    amount = parsed.amount,
                    merchant = parsed.merchant,
                    category = cat,
                    timestamp = sbn.postTime,
                    source = Source.NOTIF,
                    confidence = if (fromRule) maxOf(parsed.confidence, 0.96f) else parsed.confidence,
                    sourceApp = appInfo?.name ?: pkg,
                    paymentMethod = appInfo?.name,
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
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, PaymentNotificationListener::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
