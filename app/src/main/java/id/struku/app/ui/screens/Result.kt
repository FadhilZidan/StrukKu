package id.struku.app.ui.screens

import id.struku.app.ui.QUOTA_MESSAGE
import id.struku.app.ui.components.loop
import id.struku.app.ui.components.TornReceiptShape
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.ScanDraft
import id.struku.app.ui.ScanState
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.DashedRule
import id.struku.app.ui.components.CategoryMark
import androidx.compose.material3.HorizontalDivider
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.theme.SkType

/** Hasil scan: pratinjau struk dengan sorotan, kolom yang meragukan ditandai kuning. */
@Composable
fun ResultScreen(vm: MainViewModel, nav: NavController) {
    val scan by vm.scan.collectAsStateWithLifecycle()
    // Keluar dari layar ini (termasuk tombol kembali sistem) membuang draf scan yang belum disimpan.
    DisposableEffect(Unit) { onDispose { vm.resetScan() } }
    fun close() {
        if (!nav.popBackStack()) nav.navigate(Routes.HOME)
    }

    Column(Modifier.fillMaxSize()) {
        when (val s = scan) {
            ScanState.Idle, ScanState.Reading -> {
                AppBar("Hasil scan", leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = ::close) })
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PrintingReceipt()
                        Spacer(Modifier.height(18.dp))
                        Text("Membaca teks di HP…", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Foto tidak dikirim ke mana pun", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is ScanState.Failed -> {
                AppBar("Hasil scan", leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = ::close) })
                Column(Modifier.padding(16.dp)) {
                    Panel(Modifier.fillMaxWidth(), fill = Sk.RedBg, edge = Sk.RedBg) {
                        Text("Gagal membaca", style = SkType.Label.copy(color = Sk.Red))
                        Spacer(Modifier.height(6.dp))
                        Text(s.message, style = MaterialTheme.typography.bodyLarge, color = Sk.Ink)
                    }
                    Spacer(Modifier.height(16.dp))
                    if (s.message == QUOTA_MESSAGE) BigButton("Lihat Premium", onClick = { nav.navigate(Routes.PREMIUM) { popUpTo(Routes.RESULT) { inclusive = true } } })
                    else BigButton("Coba lagi", onClick = { nav.navigate(Routes.SCAN) { popUpTo(Routes.RESULT) { inclusive = true } } })
                }
            }
            is ScanState.Ready -> ResultContent(
                d = s.draft,
                onBack = { vm.resetScan(); close() },
                onUpdate = vm::updateScan,
                onSave = { confirm -> vm.saveScan(confirm); close() },
                onSplit = {
                    vm.saveScan(true) { id -> nav.navigate(Routes.split(id)) { popUpTo(Routes.RESULT) { inclusive = true } } }
                },
            )
        }
    }
}

@Composable
private fun ResultContent(
    d: ScanDraft,
    onBack: () -> Unit,
    onUpdate: ((ScanDraft) -> ScanDraft) -> Unit,
    onSave: (confirm: Boolean) -> Unit,
    onSplit: () -> Unit,
) {
    var editing by remember { mutableStateOf<String?>(null) }
    val doubtful = d.uncertain.size

    AppBar(
        "Hasil scan",
        leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = onBack) },
        actions = {
            if (doubtful > 0) Chip("Cek $doubtful kolom", ChipTone.LOW) else Chip("Semua jelas", ChipTone.OK)
        },
    )
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        // Pratinjau struk: kertas putih bergerigi, isi mono seperti cetakan kasir. Baris total dan nama toko
        // diberi sorotan kunyit supaya mudah dicocokkan dengan kolom di bawahnya.
        val paper = remember { TornReceiptShape(corner = 6f, teeth = 22, depthDp = 6f, topTorn = true) }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(paper)
                .background(Sk.Surface)
                .border(1.dp, Sk.Rule, paper)
                .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 24.dp)
        ) {
            Text("Pratinjau struk", style = SkType.Label)
            Spacer(Modifier.height(8.dp))
            DashedRule()
            Spacer(Modifier.height(8.dp))
            val totalStr = Rupiah.plain(d.amount)
            d.lines.take(14).forEach { line ->
                val highlight = line.contains(totalStr) && Regex("(?i)total").containsMatchIn(line) ||
                    line.uppercase().contains(d.merchant.uppercase().take(6))
                Text(
                    line,
                    Modifier
                        .background(if (highlight) Sk.Stabilo else Color.Transparent)
                        .padding(horizontal = 2.dp),
                    style = SkType.Receipt, color = Sk.Ink, maxLines = 1,
                )
            }
            if (d.lines.size > 14) Text("… ${d.lines.size - 14} baris lagi", style = SkType.Meta)
        }
        Spacer(Modifier.height(12.dp))

        if (d.matched != null) {
            Panel(Modifier.fillMaxWidth(), fill = Sk.PaidBg, edge = Sk.PaidBg) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Link, null, tint = Sk.Paid)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Cocok dengan notifikasi ${d.matched.sourceApp ?: ""} ${Dates.time(d.matched.timestamp)}. Disimpan sebagai satu transaksi.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        SectionTitle("Terbaca", trailing = if (doubtful > 0) "kuning = perlu dicek" else null)
        Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
            Field("Merchant", d.merchant, "merchant" in d.uncertain) { editing = "merchant" }
            Field("Tanggal", Dates.dayTime(d.timestamp), "tanggal" in d.uncertain) { editing = "tanggal" }
            Field("Total", Rupiah.format(d.amount), "total" in d.uncertain, mono = true) { editing = "total" }
            Field(
                "Item",
                if (d.itemCount == 0) "Tidak terbaca"
                else if (d.itemsSum != d.amount) "${d.itemCount} item, selisih ${Rupiah.format(kotlin.math.abs(d.amount - d.itemsSum))}"
                else "${d.itemCount} item, cocok dengan total",
                "item" in d.uncertain, action = if ("item" in d.uncertain) "Ketuk cek" else null,
            ) { editing = "total" }
            Field(
                "Kategori",
                Categories.byId(d.category).label,
                false,
                action = if (d.categoryFromRule) "aturanmu" else "saran",
            ) { editing = "kategori" }
            if (d.paymentMethod != null) Field("Bayar", d.paymentMethod, false) {}
        }
        Spacer(Modifier.height(14.dp))
        BigButton("Benar, simpan", onClick = { onSave(true) })
        Spacer(Modifier.height(8.dp))
        GhostButton("Simpan ke kotak masuk dulu", onClick = { onSave(false) }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        GhostButton(
            "Simpan & split bill per menu", onClick = onSplit, color = Sk.Pen,
            icon = Icons.AutoMirrored.Rounded.CallSplit, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = Sk.Ink2, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "Foto tetap di HP. Dibaca dalam ${"%.1f".format(d.durationMs / 1000f).replace('.', ',')} detik.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.navigationBarsPadding())
    }

    when (editing) {
        "merchant" -> TextEditDialog("Merchant", d.merchant, onDismiss = { editing = null }) { v ->
            onUpdate { it.copy(merchant = v, uncertain = it.uncertain - "merchant") }
        }
        "total" -> TextEditDialog("Total (Rp)", d.amount.toString(), numeric = true, onDismiss = { editing = null }) { v ->
            val amt = v.filter { it.isDigit() }.toLongOrNull() ?: d.amount
            onUpdate { it.copy(amount = amt, uncertain = it.uncertain - "total" - "item") }
        }
        "tanggal" -> {
            // Pemilih tanggal lengkap belum dibuat; untuk MVP tanggal bisa diset ke sekarang.
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text("Tanggal transaksi") },
                text = { Text("Tanggal terbaca: ${Dates.dayTime(d.timestamp)}. Pakai waktu sekarang?") },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdate { it.copy(timestamp = System.currentTimeMillis(), uncertain = it.uncertain - "tanggal") }
                        editing = null
                    }) { Text("Pakai sekarang") }
                },
                dismissButton = {
                    TextButton(onClick = { onUpdate { it.copy(uncertain = it.uncertain - "tanggal") }; editing = null }) { Text("Sudah benar") }
                },
            )
        }
        "kategori" -> CategoryDialog(d.category, onDismiss = { editing = null }) { c -> onUpdate { it.copy(category = c) } }
    }
}

/**
 * Satu baris kolom hasil scan. Kolom yang meragukan diberi blok kunyit di belakang nilainya
 * plus teks "cek", jadi tidak hanya mengandalkan warna.
 */
@Composable
private fun Field(label: String, value: String, doubtful: Boolean, action: String? = null, mono: Boolean = false, onClick: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClickLabel = "Ubah $label", onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = SkType.Label, modifier = Modifier.width(84.dp))
            Box(Modifier.weight(1f)) {
                Text(
                    value,
                    Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (doubtful) Sk.Stabilo else Color.Transparent)
                        .padding(horizontal = if (doubtful) 4.dp else 0.dp),
                    style = if (mono) SkType.AmountSmall else MaterialTheme.typography.titleSmall,
                    color = Sk.Ink,
                )
            }
            when {
                action != null -> Chip(action, if (doubtful) ChipTone.LOW else ChipTone.MID)
                doubtful -> Chip("cek", ChipTone.LOW)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
    }
}

@Composable
fun TextEditDialog(title: String, initial: String, numeric: Boolean = false, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                v, { v = it }, singleLine = true,
                keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            )
        },
        confirmButton = { TextButton(onClick = { onSave(v.trim()); onDismiss() }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
fun CategoryDialog(current: String, includeIncome: Boolean = false, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih kategori") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (if (includeIncome) Categories.all else Categories.expense).forEach { c ->
                    val on = c.id == current
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Sk.PenBg else Color.Transparent)
                            .border(1.dp, if (on) Sk.Pen else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) { onPick(c.id); onDismiss() }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryMark(c.icon, c.color, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(c.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (on) Text("dipilih", style = SkType.Meta.copy(color = Sk.Pen))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}


/**
 * Loader selama OCR: struk kecil yang keluar dari mulut printer. Ini satu-satunya animasi berulang di
 * alur scan dan hanya tampil selama teks dibaca (diam bila animasi sistem dimatikan).
 */
@Composable
private fun PrintingReceipt() {
    val t by loop(1_600, label = "print", still = .7f)
    val shape = remember { TornReceiptShape(corner = 4f, teeth = 9, depthDp = 4f) }
    Box(Modifier.size(width = 120.dp, height = 140.dp), contentAlignment = Alignment.TopCenter) {
        // Mulut printer
        Box(Modifier.size(width = 120.dp, height = 12.dp).clip(RoundedCornerShape(6.dp)).background(Sk.Ink))
        Column(
            Modifier
                .padding(top = 6.dp)
                .size(width = 92.dp, height = (24 + 100 * t).dp)
                .clip(shape)
                .background(Sk.Surface)
                .border(1.dp, Sk.Rule, shape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(.9f, .6f, .75f, .5f, .8f, .4f, .7f).forEach { f ->
                Box(Modifier.fillMaxWidth(f).height(4.dp).background(Sk.RuleStrong))
            }
        }
    }
}
