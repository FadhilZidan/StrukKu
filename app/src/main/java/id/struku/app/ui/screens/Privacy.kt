package id.struku.app.ui.screens

import id.struku.app.ui.FREE_SCANS
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Schedule
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import id.struku.app.data.NotificationApps
import id.struku.app.security.AppLock
import id.struku.app.security.findActivity
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.saveable.rememberSaveable
import id.struku.app.BuildConfig
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import id.struku.app.domain.Dates
import id.struku.app.notif.PaymentNotificationListener
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.components.skFieldColors
import id.struku.app.ui.components.skSwitchColors
import id.struku.app.ui.theme.SkType
import id.struku.app.cloud.FirebaseSetup
import id.struku.app.cloud.Gemini
import id.struku.app.ui.components.GhostButton
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.material3.RadioButtonDefaults
import id.struku.app.ui.components.Meter
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.bottomBarSpace

/** Privasi & data (F-09): offline penuh, kunci, ekspor CSV, hapus semua data. */
@Composable
fun PrivacyScreen(vm: MainViewModel, nav: NavController) {
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val rules by vm.ruleCount.collectAsStateWithLifecycle()
    val settings = s ?: return
    var confirmWipe by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }
    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var pendingAutoUri by remember { mutableStateOf<Uri?>(null) }
    var autoDays by remember(settings.autoBackupDays) { mutableStateOf(settings.autoBackupDays.takeIf { it > 0 } ?: 1) }
    var chooseFreq by remember { mutableStateOf(false) }
    val autoSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        pendingAutoUri = uri
    }
    var listenerOn by remember { mutableStateOf(PaymentNotificationListener.isEnabled(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { listenerOn = PaymentNotificationListener.isEnabled(context) }
    }
    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        pendingBackupUri = uri
    }
    val backupOpener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestoreUri = uri
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(context, uri)
    }
    val scans = if (settings.scanMonthKey == Dates.monthKey(System.currentTimeMillis())) settings.scansThisMonth else 0

    Column(Modifier.fillMaxSize()) {
        AppBar("Privasi & data", subtitle = "Datamu hanya ada di HP ini")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = bottomBarSpace())) {
            val aiOn = !settings.offlineMode && vm.cloudReady
            // Ringkasan dalam bahasa sehari-hari; istilah teknis ada di bagian Lanjutan.
            ReceiptCard(
                Modifier.fillMaxWidth(),
                top = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = Sk.Paid, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Datamu aman", style = SkType.Label.copy(color = Sk.Paid))
                    }
                    Spacer(Modifier.height(10.dp))
                    LedgerRow("Disimpan di", "HP ini saja")
                    LedgerRow("Isi catatan", "dikunci (terenkripsi)")
                    LedgerRow("Foto struk", "dibaca di HP, tidak diunggah")
                    LedgerRow("Login bank", "tidak perlu", valueColor = Sk.Paid)
                    Spacer(Modifier.height(4.dp))
                },
                bottom = {
                    LedgerRow("Kunci aplikasi", if (settings.biometricLock) "nyala" else "mati", valueColor = if (settings.biometricLock) Sk.Paid else Sk.Ink2)
                    LedgerRow("Bantuan AI internet", if (aiOn) "nyala" else "mati")
                    LedgerRow("Catat dari notifikasi", if (listenerOn) "nyala" else "belum diizinkan", valueColor = if (listenerOn) Sk.Ink else Sk.Amber)
                },
            )

            SectionTitle("Catat otomatis")
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                LinkRow(
                    Icons.Rounded.Notifications, "Catat dari notifikasi pembayaran",
                    if (listenerOn) "Nyala. Pembayaran GoPay, DANA, QRIS, dll. masuk sendiri ke Kotak masuk"
                    else "Belum diizinkan. Ketuk untuk mengizinkan di pengaturan HP",
                ) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                LinkRow(
                    Icons.Rounded.Apps, "Aplikasi yang dicatat",
                    NotificationApps.all.filter { it.pkg in settings.allowedApps }.joinToString { it.name }.ifBlank { "Belum ada yang dipilih" },
                ) { pickApps = true }
                ToggleRow(
                    Icons.Rounded.Science, "Simpan langsung kalau sudah jelas",
                    "Transaksi yang hampir pasti benar tidak perlu dicek lagi di Kotak masuk",
                    settings.autoConfirmHigh, vm::setAutoConfirm,
                )
                Text(
                    if (rules == 0) "Setiap kali kamu membetulkan kategori, StruKu mengingatnya untuk transaksi berikutnya."
                    else "StruKu sudah hafal $rules kategori toko dari koreksimu.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp),
                )
            }

            SectionTitle("Bantuan AI")
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                ToggleRow(
                    Icons.Rounded.AutoAwesome, "Pakai bantuan AI lewat internet",
                    when {
                        !vm.cloudReady -> "Belum tersedia di versi aplikasi ini. Semua tetap diproses di HP."
                        aiOn -> "Membantu membaca struk yang kurang jelas dan menjawab Tanya StruKu. Nomor HP, rekening, dan kartu disamarkan dulu."
                        else -> "Mati. Semua diproses di HP tanpa internet."
                    },
                    aiOn,
                ) { on -> vm.setOffline(!on) }
            }

            SectionTitle("Keamanan")
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                ToggleRow(
                    Icons.Rounded.Fingerprint, "Kunci dengan sidik jari / PIN", "Diminta setiap kali StruKu dibuka",
                    settings.biometricLock,
                ) { v ->
                    val activity = context.findActivity()
                    val reason = AppLock.unavailableReason(context)
                    when {
                        activity == null -> Unit
                        reason != null && v -> vm.showToast(reason)
                        // Nyalakan atau matikan hanya setelah pemilik HP membuktikan dirinya.
                        else -> AppLock.prompt(
                            activity, if (v) "Aktifkan kunci StruKu" else "Matikan kunci StruKu",
                            onSuccess = { vm.setBiometric(v); vm.showToast(if (v) "Kunci aktif" else "Kunci dimatikan") },
                        )
                    }
                }
            }

            SectionTitle("Data")
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                LinkRow(Icons.Rounded.Download, "Unduh semua transaksi", "File tabel yang bisa dibuka di Excel atau Google Sheets") {
                    exporter.launch("struku-${Dates.monthKey(System.currentTimeMillis())}.csv")
                }
                LinkRow(Icons.Rounded.CloudUpload, "Cadangkan data", "Simpan salinan berkata sandi, misalnya ke Google Drive") {
                    backupSaver.launch("struku-backup-${Dates.csv(System.currentTimeMillis()).take(10)}.struku")
                }
                LinkRow(
                    Icons.Rounded.Schedule, "Cadangkan otomatis",
                    when {
                        settings.autoBackupDays == 0 || settings.autoBackupUri == null -> "Mati. Ketuk untuk mengatur jadwal"
                        settings.lastAutoBackupError != null -> "Cadangan terakhir gagal. Ketuk untuk mengatur ulang"
                        settings.lastAutoBackup > 0 -> "${if (settings.autoBackupDays == 1) "Setiap hari" else "Setiap minggu"} · terakhir ${Dates.dayTime(settings.lastAutoBackup)}"
                        else -> if (settings.autoBackupDays == 1) "Setiap hari · belum ada cadangan" else "Setiap minggu · belum ada cadangan"
                    },
                    tint = if (settings.lastAutoBackupError != null) Sk.Amber else Sk.Ink,
                ) { chooseFreq = true }
                LinkRow(Icons.Rounded.Restore, "Pulihkan dari cadangan", "Catatan di HP ini diganti isi cadangan") {
                    backupOpener.launch(arrayOf("*/*"))
                }
                LinkRow(Icons.Rounded.DeleteForever, "Hapus semua data", "Transaksi, anggaran, dan pengaturan dihapus dari HP ini", tint = Sk.Red) {
                    confirmWipe = true
                }
            }

            // ---------- Lanjutan: detail teknis, disembunyikan secara bawaan ----------
            var advanced by rememberSaveable { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = if (advanced) "Tutup lanjutan" else "Buka lanjutan") { advanced = !advanced }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lanjutan", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(if (advanced) "Tutup" else "Lihat detail teknis", style = SkType.Meta.copy(color = Sk.Pen))
            }
            if (advanced) {
                Panel(Modifier.fillMaxWidth()) {
                    LedgerRow("Enkripsi database", "SQLCipher (AES-256)")
                    LedgerRow("Penyimpanan kunci", "Android Keystore")
                    LedgerRow("Baca teks struk", "ML Kit, di perangkat")
                    LedgerRow("AI cloud", if (aiOn) "Gemini via Firebase" else "mati")
                    if (aiOn) {
                        LedgerRow("Model AI", Gemini.lastModel ?: FirebaseSetup.geminiModel())
                        Gemini.lastFailure?.let { LedgerRow("Panggilan AI terakhir", "gagal · ${it.name.lowercase().replace('_', ' ')}", valueColor = Sk.Amber) }
                    }
                    if (vm.cloudReady) LedgerRow("App Check", FirebaseSetup.appCheckMode.label)
                }
                if (vm.cloudReady) {
                    Spacer(Modifier.height(10.dp))
                    Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                        ToggleRow(
                            Icons.Rounded.BugReport, "Kirim laporan error", "Membantu kami memperbaiki bug. Isi transaksi tidak ikut terkirim.",
                            settings.crashReports, vm::setCrashReports,
                        )
                    }
                    if (FirebaseSetup.isDebuggable(context)) {
                        Spacer(Modifier.height(10.dp))
                        AppCheckDevPanel(onRestartNeeded = { vm.showToast("Tutup lalu buka lagi StruKu supaya perubahan berlaku") })
                    }
                }
            }

            if (settings.isPremium) {
                SectionTitle("Premium", trailing = if (settings.premiumDebug && !settings.premium) "mode uji" else "aktif")
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    LinkRow(Icons.Rounded.WorkspacePremium, "StruKu Premium", "Scan dan anggaran tanpa batas") { nav.navigate(Routes.PREMIUM) }
                }
            } else {
                SectionTitle("Paket Gratis", trailing = "scan bulan ini $scans / $FREE_SCANS")
                Meter(scans / FREE_SCANS.toFloat(), track = Sk.Rule)
                Spacer(Modifier.height(10.dp))
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    LinkRow(Icons.Rounded.WorkspacePremium, "Upgrade ke Premium", "Scan dan anggaran tanpa batas", tint = Sk.Pen) { nav.navigate(Routes.PREMIUM) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickApps) {
        AppPickerDialog(settings.allowedApps, onDismiss = { pickApps = false }) { vm.setAllowedApps(it) }
    }
    pendingBackupUri?.let { uri ->
        PasswordDialog(
            title = "Kata sandi backup", confirm = true,
            body = "File backup dienkripsi dengan kata sandi ini. Simpan baik-baik: tanpa kata sandi, backup tidak bisa dibuka.",
            onDismiss = { pendingBackupUri = null },
        ) { pw -> vm.exportBackup(context, uri, pw) }
    }
    pendingRestoreUri?.let { uri ->
        PasswordDialog(
            title = "Pulihkan backup", confirm = false,
            body = "Masukkan kata sandi backup. Semua data di HP ini akan diganti isi backup.",
            onDismiss = { pendingRestoreUri = null },
        ) { pw -> vm.importBackup(context, uri, pw) }
    }

    if (chooseFreq) {
        val on = settings.autoBackupDays > 0 && settings.autoBackupUri != null
        AlertDialog(
            onDismissRequest = { chooseFreq = false },
            title = { Text("Backup otomatis") },
            text = {
                Column {
                    Text(
                        "StruKu menulis ulang satu file backup terenkripsi sesuai jadwal. Pilih folder Google Drive di jendela simpan agar backup otomatis terunggah oleh aplikasi Drive.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    listOf(1 to "Setiap hari", 7 to "Setiap minggu").forEach { (d, label) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton) { autoDays = d }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(autoDays == d, { autoDays = d }, colors = RadioButtonDefaults.colors(selectedColor = Sk.Ink, unselectedColor = Sk.RuleStrong))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    chooseFreq = false
                    if (on && settings.autoBackupDays != autoDays) vm.setAutoBackupDays(autoDays)
                    else if (on) vm.backupNow()
                    else autoSaver.launch("struku-backup-otomatis.struku")
                }) { Text(if (!on) "Pilih tujuan" else if (settings.autoBackupDays != autoDays) "Ubah jadwal" else "Backup sekarang") }
            },
            dismissButton = {
                if (on) TextButton(onClick = { chooseFreq = false; vm.setAutoBackupDays(0) }) { Text("Matikan", color = Sk.Red) }
                else TextButton(onClick = { chooseFreq = false }) { Text("Batal") }
            },
        )
    }
    pendingAutoUri?.let { uri ->
        PasswordDialog(
            title = "Kata sandi backup otomatis", confirm = true,
            body = "Dipakai untuk mengenkripsi setiap backup otomatis. Disimpan aman di HP ini. Catat kata sandinya: kamu butuh ini untuk memulihkan di HP lain.",
            onDismiss = { pendingAutoUri = null },
        ) { pw -> vm.configureAutoBackup(context, uri, pw, autoDays) }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Hapus semua data?") },
            text = { Text("Semua transaksi, anggaran, dan aturan merchant di HP ini akan dihapus permanen. Ekspor CSV dulu bila perlu.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    vm.wipeAll()
                    nav.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } }
                }) { Text("Hapus", color = Sk.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, sub: String, tint: Color = Sk.Ink, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tint)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Sk.Ink2, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Sk.Ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, colors = skSwitchColors())
    }
}

@Composable
private fun AppPickerDialog(current: Set<String>, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var picked by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aplikasi yang boleh dibaca") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Hanya notifikasi pembayaran dari aplikasi yang dicentang yang dibaca. Promo dan OTP selalu diabaikan.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                NotificationApps.all.forEach { a ->
                    val on = a.pkg in picked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Checkbox) { picked = if (on) picked - a.pkg else picked + a.pkg }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Sk.Ink, uncheckedColor = Sk.RuleStrong, checkmarkColor = Sk.Surface))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(picked); onDismiss() }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun PasswordDialog(title: String, body: String, confirm: Boolean, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val valid = pw.length >= 8 && (!confirm || pw == pw2)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(body, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    pw, { pw = it }, label = { Text("Kata sandi (min. 8 karakter)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = skFieldColors(),
                )
                if (confirm) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        pw2, { pw2 = it }, label = { Text("Ulangi kata sandi") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = pw2.isNotEmpty() && pw2 != pw,
                        colors = skFieldColors(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onOk(pw); onDismiss() }) { Text(if (confirm) "Simpan backup" else "Pulihkan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}


/**
 * Khusus build debug: pengaturan App Check. Ada tiga cara supaya AI cloud jalan dari build debug:
 * token acak (daftarkan sekali per instalasi), token tetap dari local.properties (daftar sekali selamanya),
 * atau App Check dimatikan di klien dan Firebase AI Logic diset Unenforced di console.
 */
@Composable
private fun AppCheckDevPanel(onRestartNeeded: () -> Unit) {
    val context = LocalContext.current
    var off by remember { mutableStateOf(FirebaseSetup.devAppCheckOff(context)) }
    val mode = FirebaseSetup.appCheckMode
    val token by produceState<String?>(initialValue = null, mode) {
        if (mode == FirebaseSetup.AppCheckMode.OFF) return@produceState
        repeat(20) {
            value = withContext(Dispatchers.IO) { FirebaseSetup.readDebugToken(context) }
            if (value != null) return@produceState
            delay(1_500)
        }
    }
    Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.AmberBg) {
        Text("Khusus build debug · App Check", style = SkType.Label.copy(color = Sk.Amber))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pakai App Check", style = MaterialTheme.typography.titleSmall)
                Text("Sekarang: ${mode.label}", style = MaterialTheme.typography.bodySmall)
            }
            Switch(!off, { on ->
                off = !on
                FirebaseSetup.setDevAppCheckOff(context, !on)
                onRestartNeeded()
            }, colors = skSwitchColors(), enabled = BuildConfig.APP_CHECK)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Tanpa daftar token: matikan sakelar ini, lalu di Firebase Console > App Check > tab APIs > Firebase AI Logic pilih \"Unenforced\". " +
                "Atau supaya cukup daftar sekali selamanya: tulis struku.appCheckDebugToken=<token di bawah> di local.properties, lalu build ulang.",
            style = MaterialTheme.typography.bodySmall, color = Sk.Ink,
        )
        if (!BuildConfig.APP_CHECK) {
            Spacer(Modifier.height(6.dp))
            Text("App Check dimatikan lewat struku.appCheck=off di local.properties.", style = SkType.Meta.copy(color = Sk.Ink))
        }
        if (mode != FirebaseSetup.AppCheckMode.OFF) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Daftarkan token ini di Firebase Console > App Check > Apps > menu titik tiga > Manage debug tokens.",
                style = MaterialTheme.typography.bodySmall, color = Sk.Ink,
            )
            Spacer(Modifier.height(8.dp))
            val t = token
            if (t == null) {
                Text(
                    FirebaseSetup.debugTokenError?.let { "Token belum tersedia: $it" } ?: "Menyiapkan token…",
                    style = SkType.Meta.copy(color = Sk.Ink),
                )
            } else {
                Text(
                    t,
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Sk.Surface).padding(10.dp),
                    style = SkType.Receipt.copy(color = Sk.Ink),
                )
                Spacer(Modifier.height(10.dp))
                GhostButton("Salin token", onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("App Check debug token", t))
                    Toast.makeText(context, "Token disalin", Toast.LENGTH_SHORT).show()
                }, icon = Icons.Rounded.ContentCopy, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
