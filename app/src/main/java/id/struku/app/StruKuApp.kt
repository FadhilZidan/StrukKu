package id.struku.app

import android.app.Application
import id.struku.app.ai.CloudLlmExtractor
import id.struku.app.ai.ReceiptExtractor
import id.struku.app.ai.RuleBasedExtractor
import id.struku.app.cloud.FirebaseSetup
import id.struku.app.work.Jobs
import id.struku.app.work.Notifier
import id.struku.app.data.AppDatabase
import id.struku.app.data.Prefs
import id.struku.app.data.Repository

/**
 * Wadah dependensi sederhana. PRD menyebut Hilt; untuk MVP cukup satu objek ini
 * supaya proyek mudah dibuka dan dipahami. Mudah dipindah ke Hilt nanti.
 */
class StruKuApp : Application() {
    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashLog.install(this)
        BuildConfigInfo.version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: "?"
        repository = Repository(AppDatabase.create(this))
        prefs = Prefs(this)
        FirebaseSetup.init(this)
        Notifier.createChannels(this)

        runCatching { Jobs.scheduleAll(this) }.onFailure { CrashLog.note("jobs", it) }
    }

    fun extractor(offline: Boolean): ReceiptExtractor =
        if (offline || !FirebaseSetup.ready(this)) RuleBasedExtractor() else CloudLlmExtractor(this)

    companion object {
        lateinit var instance: StruKuApp
            private set
    }
}
