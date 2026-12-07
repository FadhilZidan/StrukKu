package id.struku.app

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pencatat crash sederhana: bila aplikasi tertutup karena error, jejaknya disimpan di HP
 * (dan ke Crashlytics bila Firebase dipasang). Saat dibuka lagi, Beranda menawarkan untuk menyalin laporannya,
 * supaya penyebabnya bisa dicari tanpa adb.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private lateinit var dir: File
    private var app: Context? = null

    fun install(context: Context) {
        dir = context.filesDir
        app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { write("CRASH di thread ${thread.name}", e) }
            previous?.uncaughtException(thread, e)
        }
    }

    /** Error yang tertangkap (tidak menutup aplikasi) tetap dicatat agar bisa dilacak. */
    fun note(where: String, e: Throwable) {
        if (::dir.isInitialized) runCatching { write("Error tertangkap: $where", e) }
        // Bila Firebase dipasang, error tertangkap juga masuk Crashlytics (crash fatal dikirim otomatis).
        app?.let { id.struku.app.cloud.FirebaseSetup.record(it, e) }
    }

    fun read(): String? = if (::dir.isInitialized) File(dir, FILE).takeIf { it.exists() }?.readText() else null
    fun clear() { if (::dir.isInitialized) File(dir, FILE).delete() }

    /** Hapus laporan tersimpan bila berasal dari [where] (mis. "gemini") dan masalahnya sudah pulih. */
    fun clearNoted(where: String) {
        if (!::dir.isInitialized) return
        runCatching {
            val f = File(dir, FILE)
            if (f.exists() && f.useLines { it.firstOrNull() }?.startsWith("Error tertangkap: $where ") == true) f.delete()
        }
    }

    private fun write(title: String, e: Throwable) {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val head = "$title · $time\nStruKu ${BuildConfigInfo.version} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n"
        File(dir, FILE).writeText(head + sw.toString().take(12_000))
    }
}

/** Versi aplikasi tanpa bergantung pada BuildConfig (dinonaktifkan secara bawaan di AGP 8). */
object BuildConfigInfo {
    var version: String = "?"
}
