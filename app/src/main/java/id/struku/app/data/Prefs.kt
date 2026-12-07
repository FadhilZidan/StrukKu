package id.struku.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "struku_prefs")

data class Settings(
    val onboarded: Boolean = false,
    val userName: String = "",
    val goal: String = "",
    val allowedApps: Set<String> = emptySet(),
    val offlineMode: Boolean = true,
    val autoConfirmHigh: Boolean = false,
    val biometricLock: Boolean = false,
    val scansThisMonth: Int = 0,
    val scanMonthKey: String = "",
    /** Notifikasi saat anggaran kategori mencapai 80% dan 100%. */
    val budgetAlerts: Boolean = true,
    /** Status langganan Premium terakhir dari Google Play. */
    val premium: Boolean = false,
    /** Hanya build debug: paksa Premium aktif untuk mencoba fitur tanpa membeli. */
    val premiumDebug: Boolean = false,
    /** File tujuan backup otomatis (bisa di Google Drive), null = belum diatur. */
    val autoBackupUri: String? = null,
    /** 0 = mati, 1 = harian, 7 = mingguan. */
    val autoBackupDays: Int = 0,
    val lastAutoBackup: Long = 0,
    val lastAutoBackupError: String? = null,
    val crashReports: Boolean = true,
) {
    val isPremium: Boolean get() = premium || premiumDebug
}

class Prefs(private val context: Context) {
    private object K {
        val onboarded = booleanPreferencesKey("onboarded")
        val userName = stringPreferencesKey("user_name")
        val goal = stringPreferencesKey("goal")
        val allowedApps = stringSetPreferencesKey("allowed_apps")
        val offline = booleanPreferencesKey("offline_mode")
        val autoConfirm = booleanPreferencesKey("auto_confirm_high")
        val biometric = booleanPreferencesKey("biometric_lock")
        val scans = intPreferencesKey("scans_this_month")
        val scanMonth = stringPreferencesKey("scan_month_key")
        val budgetAlerts = booleanPreferencesKey("budget_alerts")
        val premium = booleanPreferencesKey("premium")
        val premiumDebug = booleanPreferencesKey("premium_debug")
        val backupUri = stringPreferencesKey("auto_backup_uri")
        val backupDays = intPreferencesKey("auto_backup_days")
        val lastBackup = longPreferencesKey("last_auto_backup")
        val lastBackupError = stringPreferencesKey("last_auto_backup_error")
        val crashReports = booleanPreferencesKey("crash_reports")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p: Preferences ->
        Settings(
            onboarded = p[K.onboarded] ?: false,
            userName = p[K.userName] ?: "",
            goal = p[K.goal] ?: "",
            allowedApps = p[K.allowedApps] ?: NotificationApps.defaultSelected,
            offlineMode = p[K.offline] ?: true,
            autoConfirmHigh = p[K.autoConfirm] ?: false,
            biometricLock = p[K.biometric] ?: false,
            scansThisMonth = p[K.scans] ?: 0,
            scanMonthKey = p[K.scanMonth] ?: "",
            budgetAlerts = p[K.budgetAlerts] ?: true,
            premium = p[K.premium] ?: false,
            premiumDebug = p[K.premiumDebug] ?: false,
            autoBackupUri = p[K.backupUri],
            autoBackupDays = p[K.backupDays] ?: 0,
            lastAutoBackup = p[K.lastBackup] ?: 0L,
            lastAutoBackupError = p[K.lastBackupError],
            crashReports = p[K.crashReports] ?: true,
        )
    }

    suspend fun current(): Settings = settings.first()

    suspend fun finishOnboarding(name: String, goal: String, apps: Set<String>) {
        context.dataStore.edit {
            it[K.onboarded] = true
            it[K.userName] = name
            it[K.goal] = goal
            it[K.allowedApps] = apps
        }
    }

    suspend fun setAllowedApps(apps: Set<String>) = context.dataStore.edit { it[K.allowedApps] = apps }
    suspend fun setOffline(v: Boolean) = context.dataStore.edit { it[K.offline] = v }
    suspend fun setAutoConfirm(v: Boolean) = context.dataStore.edit { it[K.autoConfirm] = v }
    suspend fun setBiometric(v: Boolean) = context.dataStore.edit { it[K.biometric] = v }
    suspend fun setUserName(v: String) = context.dataStore.edit { it[K.userName] = v }
    suspend fun setBudgetAlerts(v: Boolean) = context.dataStore.edit { it[K.budgetAlerts] = v }
    suspend fun setPremium(v: Boolean) = context.dataStore.edit { it[K.premium] = v }
    suspend fun setPremiumDebug(v: Boolean) = context.dataStore.edit { it[K.premiumDebug] = v }
    suspend fun setCrashReports(v: Boolean) = context.dataStore.edit { it[K.crashReports] = v }
    suspend fun setAutoBackup(uri: String?, days: Int) = context.dataStore.edit {
        if (uri == null) it.remove(K.backupUri) else it[K.backupUri] = uri
        it[K.backupDays] = days
    }
    suspend fun markAutoBackup(time: Long, error: String?) = context.dataStore.edit {
        if (error == null) { it[K.lastBackup] = time; it.remove(K.lastBackupError) } else it[K.lastBackupError] = error
    }

    /** Menghitung kuota scan paket Gratis (30 per bulan). */
    suspend fun countScan(monthKey: String) = context.dataStore.edit {
        val same = it[K.scanMonth] == monthKey
        it[K.scanMonth] = monthKey
        it[K.scans] = if (same) (it[K.scans] ?: 0) + 1 else 1
    }

    suspend fun reset() = context.dataStore.edit { it.clear() }
}

/** Aplikasi bank dan e-wallet yang templat notifikasinya dikenali (usulan PRD). */
object NotificationApps {
    data class App(
        val pkg: String,
        val name: String,
        val short: String,
        val color: Long,
        /** Paket tambahan dari layanan yang sama (mis. aplikasi GoPay / ShopeePay mandiri, myBCA). */
        val extraPkgs: Set<String> = emptySet(),
    ) {
        fun matches(packageName: String): Boolean = pkg == packageName || packageName in extraPkgs
    }

    val all = listOf(
        App("com.gojek.app", "GoPay", "GP", 0xFF00AA13, setOf("com.gojek.gopay")),
        App("ovo.id", "OVO", "OV", 0xFF4C3494),
        App("id.dana", "DANA", "DA", 0xFF118EEA),
        App("com.shopee.id", "ShopeePay", "SP", 0xFFEE4D2D, setOf("com.shopeepay.id")),
        App("com.bca", "BCA", "BC", 0xFF0060AF, setOf("com.bca.mybca.omni.android")),
        App("id.bmri.livin", "livin' by Mandiri", "LV", 0xFF003D79),
        App("id.co.bri.brimo", "BRImo", "BR", 0xFF00529C),
        App("id.bni.wondr", "BNI / wondr", "BN", 0xFFF15A23, setOf("src.com.bni")),
        App("id.co.bankbkemobile.digitalbank", "SeaBank", "SB", 0xFFFF6B00),
        App("com.jago.digitalBanking", "Bank Jago", "JG", 0xFFFFA800),
        App("com.bcadigital.blu", "blu by BCA Digital", "BL", 0xFF00B4D8),
        App("com.bsm.activity2", "BSI / BYOND", "BS", 0xFF00A39D, setOf("com.bsi.byond")),
        App("com.telkom.mwallet", "LinkAja", "LA", 0xFFE31E24),
    )

    val defaultSelected: Set<String> = all.map { it.pkg }.toSet()

    fun byPackage(pkg: String): App? = all.firstOrNull { it.matches(pkg) }

    fun isAllowed(pkg: String, allowedApps: Set<String>): Boolean {
        if (pkg in allowedApps) return true
        val app = byPackage(pkg) ?: return false
        return app.pkg in allowedApps
    }
}
