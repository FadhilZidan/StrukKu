package id.struku.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.South
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.struku.app.data.NotificationApps
import id.struku.app.domain.Categories
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.CategoryMark
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.DashedRule
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.SourceLogo
import id.struku.app.ui.components.skFieldColors
import id.struku.app.ui.theme.Mono
import id.struku.app.ui.theme.Serif
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.theme.SkType

/** Tiga kartu sambutan. Masing-masing ditemani contoh nyata, bukan ilustrasi dekoratif. */
private data class Welcome(val kicker: String, val title: String, val body: String)

private val welcomes = listOf(
    Welcome("Otomatis", "Bayar sekali. Tercatat sendiri.", "Foto struk, bagikan screenshot, atau biarkan StruKu membaca notifikasi pembayaran. Kamu tinggal menekan \"Benar\"."),
    Welcome("Privasi", "Datamu tetap di HP ini.", "Teks struk dibaca di perangkat. Tanpa login bank, tanpa akun. Database terenkripsi dan bisa dikunci sidik jari."),
    Welcome("Belajar", "Kategori ikut kebiasaanmu.", "Sekali kamu mengoreksi kategori sebuah toko, transaksi berikutnya dari toko itu ikut. Angka laporan selalu dihitung dari datamu sendiri."),
)

private data class Goal(val id: String, val icon: ImageVector, val title: String, val body: String)

private val goals = listOf(
    Goal("hemat", Icons.Rounded.Savings, "Berhemat", "Lihat pos boros dan dapat saran hemat dari polamu."),
    Goal("tahu", Icons.Rounded.Insights, "Tahu ke mana uang pergi", "Semua pembayaran QRIS, e-wallet, dan tunai di satu tempat."),
    Goal("keluarga", Icons.Rounded.FamilyRestroom, "Atur anggaran keluarga", "Batas per kategori dengan peringatan sebelum jebol."),
)

private const val STEP_PROFILE = 3
private const val STEP_GOAL = 4
private const val STEP_NOTIF = 5
private const val STEPS = 6

/**
 * Onboarding di bawah 2 menit: tiga kartu sambutan, isi profil, pilih tujuan,
 * izin notifikasi (bisa dilewati), lalu masuk Beranda.
 */
@Composable
fun OnboardingScreen(vm: MainViewModel, onDone: (tryScan: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf(goals[1].id) }
    var apps by rememberSaveable { mutableStateOf(NotificationApps.defaultSelected.toList()) }
    var saving by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    BackHandler(enabled = step > 0) { step-- }

    fun goalTitle() = goals.first { it.id == goal }.title

    fun finish(openNotifSettings: Boolean) {
        if (saving) return
        saving = true
        vm.finishOnboarding(name, goalTitle(), apps.toSet()) {
            if (openNotifSettings) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            // Selesai daftar langsung ke Beranda; scan dibuka sendiri oleh pengguna.
            onDone(false)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        // Bilah atas: kembali + indikator langkah
        // Bilah atas: kembali, garis langkah tersegmen, dan nomor langkah mono.
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { step-- })
            else Spacer(Modifier.size(48.dp))
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.weight(1f).semantics { contentDescription = "Langkah ${step + 1} dari $STEPS" },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(STEPS) { i ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(if (i <= step) Sk.Pen else Sk.Fill))
                }
            }
            Spacer(Modifier.width(12.dp))
            Text("${step + 1}/$STEPS", style = SkType.Meta)
            Spacer(Modifier.width(8.dp))
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                // Geser pendek searah langkah, cukup untuk memberi tahu arah tanpa jadi tontonan.
                (slideInHorizontally(tween(220)) { it / 10 * dir } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(160)) { -it / 10 * dir } + fadeOut(tween(120)))
            },
            modifier = Modifier.weight(1f),
            label = "step",
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (s) {
                    in 0..2 -> WelcomeStep(s)
                    STEP_PROFILE -> ProfileStep(name, onName = { name = it.take(24) }, onDone = { focus.clearFocus(); step++ })
                    STEP_GOAL -> GoalStep(goal, name) { goal = it }
                    else -> NotifStep(apps.toSet()) { pkg -> apps = if (pkg in apps) apps - pkg else apps + pkg }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        when (step) {
            in 0..1 -> BigButton("Lanjut", onClick = { step++ })
            2 -> BigButton("Mulai", onClick = { step++ })
            STEP_PROFILE -> BigButton(if (name.isBlank()) "Lewati" else "Lanjut", onClick = { focus.clearFocus(); step++ })
            STEP_GOAL -> BigButton("Lanjut", onClick = { step++ })
            else -> BigButton(if (saving) "Menyimpan…" else "Izinkan akses notifikasi", enabled = !saving, onClick = { finish(openNotifSettings = true) })
        }
        val skip = when (step) {
            in 0..2 -> "Lewati perkenalan"
            STEP_NOTIF -> "Lewati, pakai scan struk saja"
            else -> null
        }
        Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
            if (skip != null) {
                Text(
                    skip,
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { if (step < STEP_PROFILE) step = STEP_PROFILE else finish(openNotifSettings = false) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    color = Sk.Ink2, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun StepHeader(kicker: String, title: String, body: String) {
    Spacer(Modifier.height(8.dp))
    Text(kicker, style = SkType.Label.copy(color = Sk.Pen))
    Spacer(Modifier.height(10.dp))
    Text(title, style = MaterialTheme.typography.headlineLarge)
    Spacer(Modifier.height(10.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, color = Sk.Ink2)
    Spacer(Modifier.height(22.dp))
}

@Composable
private fun WelcomeStep(index: Int) {
    val w = welcomes[index]
    StepHeader("${index + 1} dari 3 · ${w.kicker}", w.title, w.body)
    when (index) {
        0 -> NotifDemo()
        1 -> PrivacyDemo()
        else -> LearnDemo()
    }
}

/** Isi profil: pratinjau sapaan Beranda langsung berubah saat nama diketik. */
@Composable
private fun ProfileStep(name: String, onName: (String) -> Unit, onDone: () -> Unit) {
    StepHeader("Profil", "Mau dipanggil siapa?", "Nama ini hanya tampil di Beranda dan tersimpan di HP ini saja. Boleh dikosongkan.")

    Panel(Modifier.fillMaxWidth()) {
        Text("Pratinjau Beranda", style = SkType.Label)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(50)).background(Sk.Ink),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.trim().take(1).uppercase().ifBlank { "S" },
                    fontFamily = Serif, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Sk.Surface,
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                if (name.isBlank()) "Halo" else "Halo, ${name.trim()}",
                style = MaterialTheme.typography.titleLarge, maxLines = 1,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        placeholder = { Text("mis. Rina") },
        label = { Text("Nama panggilan") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { onDone() }),
        colors = skFieldColors(),
        supportingText = { Text("${name.length}/24", style = SkType.Meta) },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Pilih tujuan: daftar pilihan berupa kartu; yang dipilih bergaris nila dan bertanda centang. */
@Composable
private fun GoalStep(selectedId: String, name: String, onPick: (String) -> Unit) {
    StepHeader(
        "Tujuan",
        if (name.isBlank()) "Apa yang paling kamu butuhkan?" else "${name.trim()}, apa yang paling kamu butuhkan?",
        "StruKu menyesuaikan saran di Beranda. Bisa diubah kapan saja.",
    )
    goals.forEach { g ->
        val on = g.id == selectedId
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .heightIn(min = 80.dp)
                .clip(shape)
                .background(Sk.Surface)
                .border(if (on) 2.dp else 1.dp, if (on) Sk.Ink else Sk.Rule, shape)
                .clickable(role = Role.RadioButton) { onPick(g.id) }
                .semantics { this.selected = on }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(g.icon, null, tint = Sk.Ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(g.body, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Sk.Ink else Sk.Surface)
                    .border(1.5.dp, if (on) Sk.Ink else Sk.RuleStrong, RoundedCornerShape(50)),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Rounded.Check, null, tint = Sk.Surface, modifier = Modifier.size(16.dp)) }
        }
    }
}

@Composable
private fun NotifStep(apps: Set<String>, onToggle: (String) -> Unit) {
    StepHeader(
        "Otomatis",
        "Aplikasi yang boleh dibaca",
        "StruKu hanya membaca notifikasi pembayaran dari aplikasi yang kamu centang. Promo dan OTP diabaikan; isi notifikasi tidak dikirim ke server.",
    )
    Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
        NotificationApps.all.forEachIndexed { i, a ->
            val on = a.pkg in apps
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .clickable(role = Role.Checkbox) { onToggle(a.pkg) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SourceLogo(a.short)
                Spacer(Modifier.width(12.dp))
                Text(a.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Checkbox(
                    checked = on, onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = Sk.Ink, uncheckedColor = Sk.RuleStrong, checkmarkColor = Sk.Surface),
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        "Setelah menekan tombol di bawah, nyalakan \"StruKu\" di daftar Akses notifikasi, lalu kembali ke aplikasi.",
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Contoh nyata: notifikasi GoPay berubah jadi draf tanpa mengetik. */
@Composable
private fun NotifDemo() {
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SourceLogo("GP")
            Spacer(Modifier.width(12.dp))
            Column {
                Text("GoPay · baru saja", style = SkType.Label)
                Spacer(Modifier.height(2.dp))
                Text("Pembayaran Rp25.000 ke Kopi Kenangan berhasil", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.South, null, tint = Sk.Ink2, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("jadi draf, tanpa mengetik", style = SkType.Meta)
    }
    val makan = Categories.byId("makan")
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryMark(makan.icon, makan.color)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Kopi Kenangan", style = MaterialTheme.typography.titleSmall)
                Text("${makan.label} · 15.13", style = MaterialTheme.typography.bodySmall)
            }
            AmountText("Rp25.000")
        }
    }
}

/** Janji privasi ditulis seperti rincian struk. */
@Composable
private fun PrivacyDemo() {
    ReceiptCard(
        Modifier.fillMaxWidth(),
        top = {
            Text("Rincian privasi", style = SkType.Label)
            Spacer(Modifier.height(10.dp))
            LedgerRow("Baca struk", "di HP")
            LedgerRow("Login bank", "tidak")
            LedgerRow("Akun", "tidak perlu")
            LedgerRow("Database", "terenkripsi")
            Spacer(Modifier.height(4.dp))
        },
        bottom = {
            LedgerRow("Dikirim ke server", "0 foto", valueColor = Sk.Paid)
        },
    )
}

/** Contoh koreksi kategori yang menjadi aturan. */
@Composable
private fun LearnDemo() {
    val lain = Categories.byId("lainnya")
    val belanja = Categories.byId("belanja")
    Panel(Modifier.fillMaxWidth()) {
        Text("Indomaret · Rp48.500", style = SkType.Label)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(lain.label, style = MaterialTheme.typography.titleSmall.copy(textDecoration = TextDecoration.LineThrough), color = Sk.Ink2)
            Spacer(Modifier.width(10.dp))
            Text("→", fontFamily = Serif, color = Sk.Ink2)
            Spacer(Modifier.width(10.dp))
            CategoryMark(belanja.icon, belanja.color, size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(belanja.label, style = MaterialTheme.typography.titleSmall, color = Sk.Pen)
        }
        Spacer(Modifier.height(12.dp))
        DashedRule()
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("aturan disimpan", ChipTone.OK)
            Spacer(Modifier.width(8.dp))
            Text("Indomaret berikutnya langsung ${belanja.label}", style = MaterialTheme.typography.bodySmall)
        }
    }
}
