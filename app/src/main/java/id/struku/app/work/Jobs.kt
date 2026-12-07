package id.struku.app.work

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import id.struku.app.CrashLog
import id.struku.app.StruKuApp
import id.struku.app.cloud.FirebaseSetup
import id.struku.app.data.BackupCodec
import id.struku.app.domain.BudgetAdvisor
import id.struku.app.domain.Dates
import id.struku.app.security.BackupCrypto
import id.struku.app.security.SecretStore
import id.struku.app.widget.StruKuWidget
import java.util.concurrent.TimeUnit

/** Penjadwalan kerja latar dengan WorkManager. */
object Jobs {
    private const val BUDGET = "budget-check"
    private const val BUDGET_NOW = "budget-check-now"
    private const val TEMPLATES = "template-sync"
    private const val BACKUP = "auto-backup"
    const val BACKUP_PASSWORD = "auto_backup_password"

    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            BUDGET, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BudgetWorker>(12, TimeUnit.HOURS).build(),
        )
        if (FirebaseSetup.ready(context)) {
            wm.enqueueUniquePeriodicWork(
                TEMPLATES, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<TemplateSyncWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build(),
            )
        }
    }

    /** Cek anggaran sekarang juga (dipanggil setelah transaksi dikonfirmasi). */
    fun checkBudgetsNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            BUDGET_NOW, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BudgetWorker>().setInitialDelay(3, TimeUnit.SECONDS).build(),
        )
    }

    /** [days] 0 = matikan backup otomatis. */
    fun scheduleBackup(context: Context, days: Int) {
        val wm = WorkManager.getInstance(context)
        if (days <= 0) { wm.cancelUniqueWork(BACKUP); return }
        wm.enqueueUniquePeriodicWork(
            BACKUP, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(days.toLong(), TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build(),
        )
    }

    fun backupNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "$BACKUP-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<AutoBackupWorker>().build(),
        )
    }
}

/** Kirim notifikasi saat kategori melewati 80% / 100% anggaran; sekali per level per bulan. */
class BudgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = runCatching {
        val app = StruKuApp.instance
        StruKuWidget.refresh(app)
        if (!app.prefs.current().budgetAlerts) return Result.success()
        val month = app.repository.confirmedInMonthOnce(0).filter { !it.isIncome }
        val spent = month.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        val budgets = app.repository.budgetsOnce().associate { it.category to it.limitAmount }
        val key = Dates.monthKey(System.currentTimeMillis())
        val sent = app.getSharedPreferences("budget_alerts", Context.MODE_PRIVATE)
        for (a in BudgetAdvisor.alerts(spent, budgets)) {
            if (sent.getBoolean(a.key(key), false)) continue
            Notifier.budget(app, a)
            // Level 100 juga menandai 80 agar tidak ada notifikasi mundur.
            sent.edit().putBoolean(a.key(key), true).putBoolean(a.copy(level = 80).key(key), true).apply()
        }
        Result.success()
    }.getOrElse { CrashLog.note("budget-worker", it); Result.success() }
}

/** Ambil templat notifikasi terbaru dari Firebase Remote Config. */
class TemplateSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        FirebaseSetup.syncTemplatesBlocking(applicationContext)
        return Result.success()
    }
}

/**
 * Backup otomatis terenkripsi ke file pilihan pengguna. Bila file itu ada di Google Drive (dipilih lewat
 * pemilih file Android), aplikasi Drive yang mengunggahnya, jadi StruKu tidak perlu login Google.
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = StruKuApp.instance
        val s = app.prefs.current()
        val uri = s.autoBackupUri ?: return Result.success()
        val password = SecretStore.get(app, Jobs.BACKUP_PASSWORD)
        if (password.isNullOrEmpty()) {
            app.prefs.markAutoBackup(0, "Kata sandi backup hilang, atur ulang backup otomatis")
            return Result.success()
        }
        return try {
            val snapshot = app.repository.backupSnapshot(s.userName)
            val enc = BackupCrypto.encrypt(BackupCodec.encode(snapshot), password.toCharArray())
            // "wt" = tulis ulang isi file yang sama setiap kali.
            app.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use { it.write(enc) } ?: error("File tujuan tidak bisa dibuka")
            app.prefs.markAutoBackup(System.currentTimeMillis(), null)
            Result.success()
        } catch (e: Exception) {
            CrashLog.note("auto-backup", e)
            val msg = e.message ?: e.javaClass.simpleName
            app.prefs.markAutoBackup(0, msg)
            if (runAttemptCount < 2) Result.retry() else { Notifier.backupFailed(app, msg); Result.success() }
        }
    }
}
