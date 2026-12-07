package id.struku.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.struku.app.MainActivity
import id.struku.app.R
import id.struku.app.domain.BudgetAdvisor
import id.struku.app.domain.Categories
import id.struku.app.domain.Rupiah

/** Notifikasi lokal StruKu (tidak lewat server). */
object Notifier {
    const val CH_BUDGET = "budget"
    const val CH_BACKUP = "backup"
    const val EXTRA_ROUTE = "id.struku.app.ROUTE"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_BUDGET, "Peringatan anggaran", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Saat pengeluaran kategori mencapai 80% dan 100% anggaran"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_BACKUP, "Backup otomatis", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Hanya bila backup otomatis gagal"
            }
        )
    }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun open(context: Context, route: String, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java).putExtra(EXTRA_ROUTE, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun budget(context: Context, a: BudgetAdvisor.Alert) {
        if (!canPost(context)) return
        val c = Categories.byId(a.category)
        val title = if (a.level >= 100) "Anggaran ${c.label} terlewati" else "Anggaran ${c.label} sudah ${a.spent * 100 / a.limit}%"
        val body = if (a.level >= 100) "Lewat ${Rupiah.format(a.spent - a.limit)} dari batas ${Rupiah.format(a.limit)}."
        else "Sisa ${Rupiah.format(a.limit - a.spent)} untuk bulan ini."
        val n = NotificationCompat.Builder(context, CH_BUDGET)
            .setSmallIcon(R.drawable.ic_stat_struku)
            .setContentTitle(title)
            .setContentText(body)
            .setColor(if (a.level >= 100) 0xFFA8322A.toInt() else 0xFF9A4F24.toInt())
            .setAutoCancel(true)
            .setContentIntent(open(context, "budget", a.category.hashCode()))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(("budget:" + a.category).hashCode(), n) }
    }

    fun backupFailed(context: Context, reason: String) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CH_BACKUP)
            .setSmallIcon(R.drawable.ic_stat_struku)
            .setContentTitle("Backup otomatis gagal")
            .setContentText(reason)
            .setAutoCancel(true)
            .setContentIntent(open(context, "privacy", 7))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(7001, n) }
    }
}
