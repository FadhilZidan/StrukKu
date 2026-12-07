package id.struku.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.InsertChartOutlined
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.navigation.NavController
import id.struku.app.CrashLog
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.CategoryMark
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.Meter
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.animatedProgress
import id.struku.app.ui.theme.Mono
import id.struku.app.ui.theme.Serif
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.bottomBarSpace
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.Chip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.offset
import id.struku.app.ui.components.InkHeader
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.theme.SkType

/** Beranda (F-08): struk ringkasan bulan ini, draf yang menunggu, jalan pintas, dan rincian kategori. */
@Composable
fun HomeScreen(vm: MainViewModel, nav: NavController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val month by vm.thisMonth.collectAsStateWithLifecycle()
    val last by vm.lastMonth.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val now = remember { System.currentTimeMillis() }

    val expenses = month.filter { !it.isIncome }
    val spent = expenses.sumOf { it.amount }
    val income = month.filter { it.isIncome }.sumOf { it.amount }
    val budgetTotal = budgets.sumOf { it.limitAmount }
    val day = Dates.dayOfMonth(now)
    val daysInMonth = Dates.daysInMonth(now)
    val projected = if (day > 0) spent * daysInMonth / day else spent
    val byCat = expenses.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        .toList().sortedByDescending { it.second }.take(5)
    val daily = LongArray(daysInMonth).also { arr ->
        expenses.forEach { t -> val d = Dates.dayOfMonth(t.timestamp) - 1; if (d in arr.indices) arr[d] += t.amount }
    }
    val name = settings?.userName?.takeIf { it.isNotBlank() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Kepala nila berpola kawung; kartu ringkasan naik menimpa bagian bawahnya.
        InkHeader(overlap = 48.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        greeting(now) + if (name != null) ", $name" else "",
                        style = MaterialTheme.typography.labelMedium, color = Sk.OnInk2, maxLines = 1,
                    )
                    // Tanggal pendek supaya muat satu baris di layar sempit (dulu terpotong jadi ", hari").
                    Text(
                        Dates.dayMonth(now),
                        style = MaterialTheme.typography.headlineMedium, color = Sk.Surface, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Hari ke-$day dari ${Dates.daysInMonth(now)} · ${Dates.monthYear(now)}",
                        style = MaterialTheme.typography.labelMedium, color = Sk.OnInk2, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconBtn(Icons.Rounded.Search, "Cari transaksi", onClick = { nav.navigate(Routes.HISTORY) }, tint = Sk.Surface)
            }
        }
        Column(
            Modifier
                .offset(y = (-48).dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 48.dp + bottomBarSpace())
        ) {
            ReceiptCard(
                Modifier.fillMaxWidth(),
                top = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Keluar bulan ini", style = SkType.Label, modifier = Modifier.weight(1f))
                        if (drafts.isNotEmpty()) Chip("${drafts.size} draf", ChipTone.INFO)
                    }
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontSize = 20.sp, color = Sk.Ink2)) { append("Rp") }
                            append(Rupiah.plain(spent))
                        },
                        style = SkType.Amount,
                        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                    )
                    DailyBars(daily, day, Modifier.fillMaxWidth().height(40.dp))
                },
                bottom = {
                    if (budgetTotal > 0) {
                        val f = spent.toFloat() / budgetTotal
                        Row(Modifier.padding(bottom = 8.dp)) {
                            Text("Anggaran ${Rupiah.format(budgetTotal)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text("${(f * 100).toInt()}%", style = SkType.Meta.copy(color = Sk.Ink, fontWeight = FontWeight.SemiBold))
                        }
                        Meter(f)
                        Spacer(Modifier.height(14.dp))
                    }
                    LedgerRow("Pemasukan", if (income > 0) Rupiah.plain(income) else "-")
                    LedgerRow("Sisa", if (income > 0) Rupiah.plain((income - spent).coerceAtLeast(0)) else "-")
                    LedgerRow("Transaksi", "${month.size}")
                    if (budgetTotal == 0L) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Belum ada anggaran. Atur di tab Anggaran, atau tunggu saran otomatis setelah 2 minggu data.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
            )

            CrashBanner()

            if (drafts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth(), padding = 12.dp, onClick = { nav.navigate(Routes.INBOX) { launchSingleTop = true } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Sk.Stabilo),
                            contentAlignment = Alignment.Center,
                        ) { Text("${drafts.size}", fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sk.Ink) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Draf menunggu dicek", style = MaterialTheme.typography.titleSmall)
                            Text("Ketuk Benar atau geser ke kanan, sekitar 2 detik per draf", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Sk.Ink2)
                    }
                }
            }

            if (income > 0 && day >= 3) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Text("Perkiraan akhir bulan", style = SkType.Label)
                    Spacer(Modifier.height(6.dp))
                    val left = income - projected
                    Text(
                        if (left >= 0) "Tanggal $daysInMonth sisa uangmu sekitar ${Rupiah.short(left)}"
                        else "Dengan pola ini, pengeluaran melewati pemasukan sekitar ${Rupiah.short(-left)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (left >= 0) Sk.Ink else Sk.Red,
                    )
                    Text("Dihitung dari pola $day hari pertama", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Awal bulan: ajak melihat rekap bulan lalu.
            if (day <= 7 && last.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth(), fill = Sk.Ink, edge = Sk.Ink, onClick = { nav.navigate(Routes.WRAPPED) }) {
                    Text("Rekap ${Dates.month(Dates.monthRange(now, -1).first)}", style = SkType.Label.copy(color = Sk.Stabilo))
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Lihat ringkasan bulan lalu", style = MaterialTheme.typography.titleMedium, color = Sk.Surface, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Sk.Surface)
                    }
                }
            }

            SectionTitle("Jalan pintas")
            val premium = settings?.isPremium == true
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Shortcut(Icons.Rounded.Edit, "Catat cepat", Modifier.weight(1f)) { nav.navigate(Routes.TYPE) }
                    Shortcut(Icons.Rounded.QuestionAnswer, "Tanya", Modifier.weight(1f)) { nav.navigate(Routes.ASSISTANT) }
                    Shortcut(Icons.AutoMirrored.Rounded.CallSplit, "Split bill", Modifier.weight(1f)) {
                        // Buka struk terakhir yang punya rincian menu; kalau belum ada, scan dulu.
                        val t = month.filter { it.items.isNotBlank() && !it.isIncome }.maxByOrNull { it.timestamp }
                        if (t != null) nav.navigate(Routes.split(t.id))
                        else { vm.showToast("Scan struk makan bareng, lalu pilih Simpan & split bill"); nav.navigate(Routes.SCAN) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Shortcut(Icons.Rounded.InsertChartOutlined, "Rekap", Modifier.weight(1f)) { nav.navigate(Routes.WRAPPED) }
                    Shortcut(Icons.Rounded.EventRepeat, "Langganan", Modifier.weight(1f)) { nav.navigate(Routes.SUBSCRIPTIONS) }
                    Shortcut(Icons.Rounded.WorkspacePremium, if (premium) "Premium" else "Upgrade", Modifier.weight(1f)) { nav.navigate(Routes.PREMIUM) }
                }
            }

            SectionTitle("Ke mana uangmu pergi", trailing = if (byCat.isNotEmpty()) "${byCat.size} teratas" else null)
            if (byCat.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyReceiptsIllustration(Modifier.size(140.dp, 104.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Bulan ini masih kosong", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Scan struk pertamamu, atau muat data contoh untuk melihat Beranda terisi.",
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        GhostButton("Muat data contoh", onClick = { vm.loadDemoData() })
                    }
                }
            } else {
                Panel(Modifier.fillMaxWidth()) {
                    CategoryDonut(byCat, spent)
                    Spacer(Modifier.height(16.dp))
                    byCat.forEachIndexed { i, (catId, sum) ->
                        val c = Categories.byId(catId)
                        val f = if (spent > 0) sum.toFloat() / spent else 0f
                        if (i > 0) Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryMark(c.icon, c.color, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(c.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
                                    AmountText(Rupiah.plain(sum))
                                }
                                Spacer(Modifier.height(6.dp))
                                val grown = animatedProgress(f, durationMs = 500)
                                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Sk.Fill)) {
                                    Box(Modifier.fillMaxWidth(grown.coerceAtLeast(0.0001f)).height(4.dp).background(c.color))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shortcut(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Panel(modifier, padding = 12.dp, onClick = onClick, onClickLabel = label) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Sk.PenBg), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Sk.Pen, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), maxLines = 1)
    }
}

/** Muncul bila StruKu sempat tertutup karena error: laporan bisa disalin dan dikirim ke developer. */
@Composable
private fun CrashBanner() {
    var report by remember { mutableStateOf(CrashLog.read()) }
    val text = report ?: return
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    Spacer(Modifier.height(12.dp))
    Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.Amber.copy(alpha = .4f)) {
        Text(
            if (text.startsWith("CRASH")) "StruKu sempat tertutup karena error" else "Ada error yang tertangkap",
            style = MaterialTheme.typography.titleSmall, color = Sk.Amber,
        )
        Text(
            "Salin laporannya dan kirim ke developer supaya bisa diperbaiki. Isinya info teknis, bukan transaksimu.",
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Salin laporan", onClick = { clipboard.setText(AnnotatedString(text)) }, modifier = Modifier.weight(1f))
            GhostButton("Tutup", onClick = { CrashLog.clear(); report = null }, modifier = Modifier.weight(1f))
        }
    }
}

/** Batang pengeluaran harian. Hari paling boros berwarna merah, hari yang belum lewat berupa garis tipis. */
@Composable
private fun DailyBars(values: LongArray, today: Int, modifier: Modifier = Modifier) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val peak = values.indices.maxByOrNull { values[it] } ?: -1
    Canvas(modifier.semantics { contentDescription = "Pengeluaran harian bulan ini" }) {
        val n = values.size
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val h = if (i < today) (values[i].toFloat() / max * size.height).coerceAtLeast(2.dp.toPx()) else 2.dp.toPx()
            val color = when {
                i >= today -> Sk.Fill
                i == peak && values[i] > 0 -> Sk.Pen
                else -> Sk.Ink
            }
            drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(2.dp.toPx()))
        }
    }
}

private fun greeting(ts: Long): String {
    val h = java.util.Calendar.getInstance().apply { timeInMillis = ts }.get(java.util.Calendar.HOUR_OF_DAY)
    return when (h) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }
}

/** Donat kategori: potongan datar dengan celah tipis, total di tengah. */
@Composable
private fun CategoryDonut(byCat: List<Pair<String, Long>>, spent: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Diagram kategori pengeluaran" }) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(Sk.Fill, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                val total = spent.coerceAtLeast(1L).toFloat()
                for ((catId, sum) in byCat) {
                    val sweep = 360f * sum / total
                    drawArc(
                        Categories.byId(catId).color, start + 1f, (sweep - 2f).coerceAtLeast(0.5f), false,
                        Offset(inset, inset), arcSize, style = Stroke(stroke),
                    )
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${byCat.size} kategori", style = SkType.Label.copy(fontSize = 11.sp))
                Text(Rupiah.short(spent), style = SkType.AmountSmall)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            byCat.take(5).forEach { (catId, sum) ->
                val c = Categories.byId(catId)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(c.color))
                    Spacer(Modifier.width(8.dp))
                    Text(c.label.substringBefore(" &"), fontSize = 13.sp, maxLines = 1, modifier = Modifier.width(96.dp))
                    Text("${if (spent > 0) sum * 100 / spent else 0}%", style = SkType.Meta)
                }
            }
        }
    }
}

/** Ilustrasi kosong: dua struk bergaris nila, satu baris disorot kunyit. Statis. */
@Composable
fun EmptyReceiptsIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val line = 1.5.dp.toPx()
        fun receipt(cx: Float, cy: Float, rw: Float, rh: Float, rot: Float, highlight: Boolean) {
            rotate(rot, Offset(cx, cy)) {
                val left = cx - rw / 2
                val top = cy - rh / 2
                val path = Path().apply {
                    moveTo(left, top)
                    lineTo(left + rw, top)
                    lineTo(left + rw, top + rh)
                    val teeth = 6
                    val step = rw / teeth
                    for (i in teeth downTo 1) {
                        lineTo(left + i * step - step / 2, top + rh - 5.dp.toPx())
                        lineTo(left + (i - 1) * step, top + rh)
                    }
                    close()
                }
                drawPath(path, Sk.Surface)
                drawPath(path, Sk.Ink, style = Stroke(line))
                for (k in 0..3) {
                    val y = top + rh * (.2f + k * .17f)
                    if (highlight && k == 3) {
                        drawRect(Sk.Stabilo, Offset(left + rw * .14f, y - 3.dp.toPx()), Size(rw * .72f, 8.dp.toPx()))
                    }
                    drawLine(
                        Sk.Ink2, Offset(left + rw * .18f, y), Offset(left + rw * (if (k == 1) .55f else .8f), y),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
        }
        receipt(w * .38f, h * .52f, w * .34f, h * .72f, -8f, false)
        receipt(w * .60f, h * .48f, w * .36f, h * .78f, 5f, true)
    }
}
