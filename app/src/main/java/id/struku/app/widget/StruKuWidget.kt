package id.struku.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import id.struku.app.CrashLog
import id.struku.app.MainActivity
import id.struku.app.R
import id.struku.app.StruKuApp
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.work.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Widget layar utama: total bulan ini + tombol Scan dan Catat. */
class StruKuWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            try { render(context.applicationContext, manager, ids) } finally { pending.finish() }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Perbarui semua widget yang terpasang (dipanggil setelah transaksi berubah). */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, StruKuWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            scope.launch { render(app, manager, ids) }
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            try {
                val now = System.currentTimeMillis()
                val month = StruKuApp.instance.repository.confirmedInMonthOnce(0).filter { !it.isIncome }
                val views = RemoteViews(context.packageName, R.layout.widget_struku).apply {
                    setTextViewText(R.id.w_title, "Pengeluaran ${Dates.month(now)}")
                    setTextViewText(R.id.w_amount, Rupiah.format(month.sumOf { it.amount }))
                    setTextViewText(R.id.w_sub, "${month.size} transaksi")
                    setOnClickPendingIntent(R.id.w_root, open(context, "home", 1))
                    setOnClickPendingIntent(R.id.w_scan, open(context, "scan", 2))
                    setOnClickPendingIntent(R.id.w_type, open(context, "type", 3))
                }
                manager.updateAppWidget(ids, views)
            } catch (e: Exception) {
                CrashLog.note("widget", e)
            }
        }

        fun open(context: Context, route: String, code: Int): PendingIntent = PendingIntent.getActivity(
            context, 100 + code,
            Intent(context, MainActivity::class.java)
                .putExtra(Notifier.EXTRA_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
