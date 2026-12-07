package id.struku.app.cloud

import android.content.Context
import com.google.android.gms.tasks.Tasks
import android.content.pm.ApplicationInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import id.struku.app.CrashLog
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import id.struku.app.BuildConfig
import id.struku.app.notif.TemplateStore
import java.util.concurrent.TimeUnit
import java.io.File
import android.util.Log

/**
 * Semua akses Firebase lewat sini. Bila google-services.json tidak dipasang, [ready] bernilai false dan
 * setiap fungsi diam-diam tidak melakukan apa-apa, sehingga aplikasi tetap berjalan offline penuh.
 */
object FirebaseSetup {
    /** Kunci Remote Config yang dipakai StruKu. */
    const val RC_TEMPLATES = "notification_templates"
    const val RC_MODEL = "gemini_model"
    /** gemini-2.5-flash-lite sudah tidak tersedia untuk project baru (Nov 2026). */
    const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    /** Dicoba berurutan bila model dari Remote Config dihentikan Google. */
    val FALLBACK_MODELS = listOf(DEFAULT_MODEL, "gemini-3.5-flash", "gemini-flash-lite-latest", "gemini-flash-latest")

    @Volatile private var model: String = DEFAULT_MODEL

    fun ready(context: Context): Boolean =
        BuildConfig.HAS_FIREBASE && runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    fun geminiModel(): String = model

    fun init(context: Context) {
        if (!ready(context)) return
        installAppCheck(context)
        runCatching {
            val rc = FirebaseRemoteConfig.getInstance()
            rc.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder().setMinimumFetchIntervalInSeconds(21_600L).build()
            )
            rc.setDefaultsAsync(mapOf(RC_MODEL to DEFAULT_MODEL, RC_TEMPLATES to ""))
            rc.getString(RC_MODEL).takeIf { it.isNotBlank() }?.let { model = it }
        }
    }

    /**
     * App Check melindungi kuota Gemini dari aplikasi palsu. Build rilis memakai Play Integrity.
     * Build debug memakai debug provider: token debug-nya harus didaftarkan sekali di
     * Firebase Console > App Check > Apps > ⋮ > Manage debug tokens. Supaya tidak perlu mencari di Logcat,
     * token itu juga ditampilkan di layar Privasi (hanya build debug) dan dicatat dengan tag "StruKuAppCheck".
     */
    private fun installAppCheck(context: Context) {
        val debuggable = isDebuggable(context)
        appCheckMode = when {
            !debuggable -> AppCheckMode.PLAY_INTEGRITY
            !BuildConfig.APP_CHECK || devAppCheckOff(context) -> AppCheckMode.OFF
            BuildConfig.APP_CHECK_DEBUG_TOKEN.matches(uuid) -> AppCheckMode.FIXED_DEBUG_TOKEN
            else -> AppCheckMode.DEBUG_TOKEN
        }
        if (appCheckMode == AppCheckMode.OFF) {
            // Tanpa App Check: Firebase AI Logic hanya menerima bila App Check di console berstatus "Unenforced".
            Log.w(LOG_TAG, "App Check dimatikan untuk build debug ini (struku.appCheck=off atau sakelar di Privasi > Lanjutan).")
            return
        }
        if (appCheckMode == AppCheckMode.FIXED_DEBUG_TOKEN) presetDebugToken(context, BuildConfig.APP_CHECK_DEBUG_TOKEN)
        runCatching {
            // Kelas debug hanya ada di build debug (debugImplementation), jadi dipanggil lewat refleksi.
            val factory: AppCheckProviderFactory = if (debuggable) {
                Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                    .getMethod("getInstance").invoke(null) as AppCheckProviderFactory
            } else PlayIntegrityAppCheckProviderFactory.getInstance()
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(factory)
            if (debuggable) {
                // Minta token sekali supaya debug provider dibuat dan rahasianya tersimpan, lalu catat.
                val app = context.applicationContext
                appCheck.getAppCheckToken(false).addOnCompleteListener { task ->
                    val secret = readDebugToken(app)
                    debugTokenError = if (task.isSuccessful) null else task.exception?.message
                    if (secret != null) {
                        Log.w(LOG_TAG, "Debug token App Check (daftarkan di Firebase Console > App Check > Manage debug tokens): $secret")
                    } else {
                        Log.w(LOG_TAG, "Debug token App Check belum ditemukan: ${task.exception?.message}")
                    }
                }
            }
        }.onFailure {
            debugTokenError = it.message ?: it.javaClass.simpleName
            CrashLog.note("app-check", it)
        }
    }

    const val LOG_TAG = "StruKuAppCheck"

    enum class AppCheckMode(val label: String) {
        PLAY_INTEGRITY("Play Integrity"),
        DEBUG_TOKEN("token debug acak (daftarkan sekali per instalasi)"),
        FIXED_DEBUG_TOKEN("token debug tetap dari local.properties"),
        OFF("mati (console harus Unenforced)"),
    }

    @Volatile var appCheckMode: AppCheckMode = AppCheckMode.PLAY_INTEGRITY
        private set

    private const val DEV_PREFS = "struku_dev"
    private const val DEV_APP_CHECK_OFF = "app_check_off"

    /** Sakelar khusus build debug di Privasi > Lanjutan. Berlaku setelah aplikasi dibuka ulang. */
    fun devAppCheckOff(context: Context): Boolean =
        context.getSharedPreferences(DEV_PREFS, Context.MODE_PRIVATE).getBoolean(DEV_APP_CHECK_OFF, false)

    fun setDevAppCheckOff(context: Context, off: Boolean) {
        context.getSharedPreferences(DEV_PREFS, Context.MODE_PRIVATE).edit().putBoolean(DEV_APP_CHECK_OFF, off).apply()
    }

    /**
     * Tulis token debug tetap ke tempat debug provider Firebase menyimpannya, sebelum provider dipasang.
     * Dengan begitu token yang sudah didaftarkan di console tetap berlaku walau aplikasi dipasang ulang atau datanya dihapus.
     */
    private fun presetDebugToken(context: Context, token: String) {
        runCatching {
            val key = FirebaseApp.getInstance().persistenceKey
            context.getSharedPreferences("com.google.firebase.appcheck.debug.store.$key", Context.MODE_PRIVATE)
                .edit().putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", token).apply()
        }.onFailure { CrashLog.note("app-check-token", it) }
    }

    /** Pesan galat terakhir saat meminta token App Check (build debug), untuk ditampilkan di Privasi. */
    @Volatile var debugTokenError: String? = null
        private set

    fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private val uuid = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /**
     * Rahasia debug App Check yang dibuat debug provider. Firebase menyimpannya di SharedPreferences
     * bernama "com.google.firebase.appcheck.debug.store.<kunci aplikasi>"; berkasnya dicari menurut awalan
     * agar tidak bergantung pada kunci internal. Null bila bukan build debug atau token belum dibuat.
     */
    fun readDebugToken(context: Context): String? {
        if (!ready(context) || !isDebuggable(context)) return null
        return runCatching {
            val dir = File(context.applicationInfo.dataDir, "shared_prefs")
            dir.listFiles { f -> f.name.startsWith("com.google.firebase.appcheck.debug") }
                .orEmpty()
                .firstNotNullOfOrNull { f ->
                    context.getSharedPreferences(f.name.removeSuffix(".xml"), Context.MODE_PRIVATE)
                        .all.values.filterIsInstance<String>().firstOrNull { uuid.matches(it) }
                }
        }.getOrNull()
    }

    /** Kirim error yang tertangkap ke Crashlytics (tanpa isi transaksi). */
    fun record(context: Context, e: Throwable) {
        if (!ready(context)) return
        runCatching { FirebaseCrashlytics.getInstance().recordException(e) }
    }

    fun setCrashReporting(context: Context, enabled: Boolean) {
        if (!ready(context)) return
        runCatching { FirebaseCrashlytics.getInstance().isCrashlyticsCollectionEnabled = enabled }
    }

    /**
     * Ambil templat notifikasi terbaru dari Remote Config (dipanggil dari WorkManager, di thread latar).
     * Mengembalikan true bila templat baru tersimpan.
     */
    fun syncTemplatesBlocking(context: Context): Boolean {
        if (!ready(context)) return false
        return runCatching {
            val rc = FirebaseRemoteConfig.getInstance()
            Tasks.await(rc.fetchAndActivate(), 30, TimeUnit.SECONDS)
            rc.getString(RC_MODEL).takeIf { it.isNotBlank() }?.let { model = it }
            val json = rc.getString(RC_TEMPLATES)
            json.isNotBlank() && TemplateStore.update(context, json)
        }.getOrDefault(false)
    }
}
