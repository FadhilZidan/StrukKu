package id.struku.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import id.struku.app.security.AppLock
import id.struku.app.work.Notifier
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.StruKuRoot
import id.struku.app.ui.theme.StruKuTheme
import kotlinx.coroutines.launch

/** FragmentActivity (turunan ComponentActivity) dibutuhkan oleh BiometricPrompt. */
class MainActivity : FragmentActivity() {
    private val vm: MainViewModel by viewModels()

    /** true selama dialog sidik jari/PIN tampil, supaya tidak mengunci ulang saat dialog menutup. */
    private var authenticating = false
    /** Waktu aplikasi terakhir ke latar belakang; 0 = baru dibuka, -1 = sedang di depan. */
    private var backgroundSince = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Latar aplikasi terang (gading), jadi ikon bilah status dan navigasi memakai warna gelap.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        setContent { StruKuTheme { StruKuRoot(vm, onUnlock = ::unlock) } }
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onStart() {
        super.onStart()
        // Kunci saat baru dibuka, atau setelah lebih dari 30 detik di latar belakang. Jeda ini supaya
        // kembali dari kamera, Document Scanner, atau jendela simpan file tidak langsung terkunci.
        val away = when (backgroundSince) {
            0L -> Long.MAX_VALUE // baru dibuka
            -1L -> 0L // tidak pernah benar-benar ke latar belakang (misalnya dialog PIN)
            else -> System.currentTimeMillis() - backgroundSince
        }
        backgroundSince = -1L
        if (away > LOCK_AFTER_MS) {
            lifecycleScope.launch {
                if (StruKuApp.instance.prefs.current().biometricLock) vm.setLocked(true)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!authenticating && !isChangingConfigurations) backgroundSince = System.currentTimeMillis()
    }

    /** Kunci aplikasi: tampilkan dialog sidik jari/PIN. */
    fun unlock() {
        if (authenticating) return
        authenticating = true
        try {
            AppLock.prompt(
                this, "Buka StruKu",
                onSuccess = { authenticating = false; vm.setLocked(false) },
                onError = { authenticating = false },
            )
        } catch (e: Exception) {
            // Mis. dipanggil saat activity sedang disimpan; tombol "Buka kunci" tetap bisa ditekan.
            authenticating = false
            CrashLog.note("unlock", e)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** F-03: gambar yang dibagikan dari galeri atau aplikasi lain. */
    private fun handleShare(intent: Intent?) {
        intent ?: return
        // Dari widget, tile Quick Settings, atau notifikasi anggaran.
        intent.getStringExtra(Notifier.EXTRA_ROUTE)?.let { vm.openRoute(it); intent.removeExtra(Notifier.EXTRA_ROUTE); return }
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.streamUri())
            Intent.ACTION_SEND_MULTIPLE -> intent.streamUris()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) vm.handleShared(this, uris)
    }

    private companion object {
        const val LOCK_AFTER_MS = 30_000L
    }

    @Suppress("DEPRECATION")
    private fun Intent.streamUri(): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun Intent.streamUris(): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)) ?: emptyList()
}
