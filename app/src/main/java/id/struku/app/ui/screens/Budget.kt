package id.struku.app.ui.screens

import id.struku.app.ui.components.BigButton
import id.struku.app.ui.Routes
import id.struku.app.work.Notifier
import id.struku.app.domain.SubscriptionDetector
import id.struku.app.domain.BudgetAdvisor
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import id.struku.app.ui.components.animatedLong
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.domain.Categories
import id.struku.app.domain.Category
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.CategoryMark
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.skSwitchColors
import id.struku.app.ui.theme.SkType
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.Meter
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.bottomBarSpace

/** Anggaran per kategori (F-08). Peringatan kuning di 80%, merah di atas 100%. */
@Composable
fun BudgetScreen(vm: MainViewModel, nav: NavController) {
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val month by vm.thisMonth.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Category?>(null) }
    var picking by remember { mutableStateOf(false) }
    val now = remember { System.currentTimeMillis() }
    val daysLeft = Dates.daysInMonth(now) - Dates.dayOfMonth(now)

    val spentBy = month.filter { !it.isIncome }.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
    val withBudget = budgets.map { Categories.byId(it.category) to it.limitAmount }
    val premium = settings?.isPremium == true
    val freeLimitReached = !premium && withBudget.size >= 3 // paket Gratis: anggaran untuk 3 kategori
    val all by vm.allConfirmed.collectAsStateWithLifecycle()
    val suggestions = remember(all, budgets) { BudgetAdvisor.suggest(all, budgets.map { it.category }.toSet(), now) }
    val dataDays = remember(all) { BudgetAdvisor.dataDays(all.filter { !it.isIncome }, now) }
    val subs = remember(all) { SubscriptionDetector.detect(all, now) }
    val context = LocalContext.current
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.showToast("Izin notifikasi ditolak. Peringatan anggaran tidak akan muncul.")
    }
    fun askNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(context)) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Anggaran", subtitle = "${Dates.month(now)} · $daysLeft hari lagi",
            actions = { IconBtn(Icons.Rounded.Add, "Tambah anggaran", onClick = { picking = true }) },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = bottomBarSpace())
        ) {
            if (withBudget.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("Belum ada anggaran", style = SkType.Label)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (dataDays < BudgetAdvisor.MIN_DAYS) "Anggaran itu opsional. Setelah 2 minggu data terkumpul (sekarang $dataDays hari), StruKu akan menyarankan angkanya."
                        else "Anggaran itu opsional. Lihat saran dari polamu di bawah.",
                        style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2,
                    )
                    if (dataDays < BudgetAdvisor.MIN_DAYS) {
                        Spacer(Modifier.height(12.dp))
                        Meter(dataDays.toFloat() / BudgetAdvisor.MIN_DAYS, height = 6.dp)
                        Spacer(Modifier.height(4.dp))
                        Text("$dataDays/${BudgetAdvisor.MIN_DAYS} hari data", style = SkType.Meta)
                    }
                    Spacer(Modifier.height(14.dp))
                    GhostButton("Tambah anggaran", onClick = { picking = true }, icon = Icons.Rounded.Add)
                }
            } else {
                // Ringkasan seperti struk: total terpakai dari total batas, sisa, dan jatah aman per hari.
                val totalLimit = withBudget.sumOf { it.second }
                val totalSpent = withBudget.sumOf { (c, _) -> spentBy[c.id] ?: 0L }
                val left = (totalLimit - totalSpent).coerceAtLeast(0L)
                val shown = animatedLong(totalSpent, durationMs = 600)
                ReceiptCard(
                    Modifier.fillMaxWidth(),
                    top = {
                        Text("Terpakai dari anggaran", style = SkType.Label)
                        Spacer(Modifier.height(6.dp))
                        Text(Rupiah.format(shown), style = SkType.Amount)
                        Text("dari ${Rupiah.format(totalLimit)} untuk ${withBudget.size} kategori", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Meter(if (totalLimit == 0L) 0f else totalSpent.toFloat() / totalLimit, height = 8.dp)
                        Spacer(Modifier.height(4.dp))
                    },
                    bottom = {
                        LedgerRow("Sisa", Rupiah.format(left), valueColor = if (totalSpent > totalLimit) Sk.Red else Sk.Ink)
                        LedgerRow("Aman per hari", Rupiah.format(left / (daysLeft + 1).coerceAtLeast(1)))
                        LedgerRow("Sisa hari", "$daysLeft")
                    },
                )

                SectionTitle("Per kategori", trailing = "terpakai / batas")
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    withBudget.forEachIndexed { i, (c, limit) ->
                        val spent = spentBy[c.id] ?: 0L
                        val f = spent.toFloat() / limit
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable(role = Role.Button, onClickLabel = "Ubah anggaran ${c.label}") { editing = c }
                                .padding(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CategoryMark(c.icon, c.color, size = 36.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        "${Rupiah.short(spent)} / ${Rupiah.short(limit)}",
                                        style = SkType.Meta,
                                    )
                                }
                                when {
                                    f > 1f -> Chip("lewat", ChipTone.ALERT)
                                    f >= .8f -> Chip("${(f * 100).toInt()}%", ChipTone.LOW)
                                    else -> Chip("${(f * 100).toInt()}%", ChipTone.MID)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Meter(f, height = 6.dp)
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when {
                                        f > 1f -> "Lewat ${Rupiah.format(spent - limit)}"
                                        f >= .8f -> "Sisa ${Rupiah.format(limit - spent)}, hati-hati"
                                        else -> "Sisa ${Rupiah.format(limit - spent)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (f > 1f) Sk.Red else Sk.Ink2,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("Ubah", color = Sk.Pen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Saran anggaran otomatis setelah 2 minggu data
            if (suggestions.isNotEmpty()) {
                val pick = if (premium) suggestions else suggestions.take((3 - withBudget.size).coerceAtLeast(0))
                SectionTitle("Saran batas", trailing = "dari $dataDays hari data")
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    suggestions.take(5).forEachIndexed { i, sg ->
                        val c = Categories.byId(sg.category)
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CategoryMark(c.icon, c.color, size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("rata-rata ${Rupiah.short(sg.avgMonthly)} / bulan", style = MaterialTheme.typography.bodySmall)
                            }
                            AmountText(Rupiah.format(sg.limit))
                        }
                    }
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "Batas = rata-rata bulananmu dibulatkan ke atas, supaya realistis.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (pick.isNotEmpty()) {
                            BigButton(
                                if (pick.size == suggestions.size) "Terapkan semua" else "Terapkan ${pick.size} teratas",
                                onClick = { vm.applySuggestions(pick); askNotifPermission() },
                            )
                        } else {
                            GhostButton("Buka Premium untuk anggaran tanpa batas", onClick = { nav.navigate(Routes.PREMIUM) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            // Langganan rutin yang terdeteksi
            if (subs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth(), onClick = { nav.navigate(Routes.SUBSCRIPTIONS) }, onClickLabel = "Lihat langganan") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.EventRepeat, null, tint = Sk.Ink, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${subs.size} langganan rutin terdeteksi", style = MaterialTheme.typography.titleSmall)
                            Text("Sekitar ${Rupiah.format(subs.sumOf { it.monthlyCost })} per bulan · berikutnya ${subs.first().merchant}", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Sk.Ink2)
                    }
                }
            }

            // Catatan dari pola belanja (berbasis aturan, angka dihitung dari data).
            val hot = withBudget.map { (c, l) -> Triple(c, spentBy[c.id] ?: 0L, l) }.filter { it.second >= it.third * 8 / 10 }
            val coffee = month.filter { it.merchant.contains("kopi", true) || it.merchant.contains("coffee", true) }
            if (hot.isNotEmpty() || coffee.size >= 4) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.AmberBg) {
                    Text("Catatan bulan ini", style = SkType.Label.copy(color = Sk.Amber))
                    Spacer(Modifier.height(6.dp))
                    val parts = mutableListOf<String>()
                    hot.firstOrNull()?.let { (c, s, l) -> parts += "${c.label} sudah ${s * 100 / l}%." }
                    if (coffee.size >= 4) {
                        val total = coffee.sumOf { it.amount }
                        val perCup = total / coffee.size
                        val weeklySave = perCup * 2 * 4
                        parts += "Kamu menghabiskan ${Rupiah.short(total)} untuk kopi; dua hari tanpa kopi per minggu menghemat sekitar ${Rupiah.short(weeklySave)} sebulan."
                    }
                    Text(parts.joinToString(" "), style = MaterialTheme.typography.bodyMedium, color = Sk.Ink)
                }
            }
            if (withBudget.isNotEmpty() && settings != null) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, null, tint = Sk.Ink, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Ingatkan di 80% dan 100%", style = MaterialTheme.typography.titleSmall)
                            Text("Notifikasi sekali per kategori setiap bulan", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(settings!!.budgetAlerts, { v -> vm.setBudgetAlerts(v); if (v) askNotifPermission() }, colors = skSwitchColors())
                    }
                }
            }
            if (settings != null && freeLimitReached) {
                Text(
                    "Paket Gratis: anggaran untuk 3 kategori. Buka anggaran tanpa batas dengan Premium.",
                    style = MaterialTheme.typography.bodySmall, color = Sk.Pen, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { nav.navigate(Routes.PREMIUM) }.padding(12.dp),
                )
            }
        }
    }

    if (picking) {
        CategoryDialog(current = "", onDismiss = { picking = false }) { id ->
            val c = Categories.byId(id)
            if (freeLimitReached && budgets.none { it.category == id }) {
                vm.showToast("Paket Gratis dibatasi 3 kategori")
                nav.navigate(Routes.PREMIUM)
            } else editing = c
        }
    }
    editing?.let { c ->
        val current = budgets.firstOrNull { it.category == c.id }?.limitAmount
        TextEditDialog(
            "Anggaran ${c.label} (Rp, 0 = hapus)", current?.toString() ?: "", numeric = true,
            onDismiss = { editing = null },
        ) { v ->
            val limit = v.filter { it.isDigit() }.toLongOrNull() ?: 0L
            vm.setBudget(c.id, limit)
            if (limit > 0 && settings?.budgetAlerts != false) askNotifPermission()
        }
    }
}
