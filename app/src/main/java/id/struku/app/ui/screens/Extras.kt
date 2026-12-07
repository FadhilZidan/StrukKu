package id.struku.app.ui.screens

import android.content.pm.ApplicationInfo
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Share
import id.struku.app.share.RecapImage
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Bolt
import id.struku.app.ui.components.CategoryMark
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.billing.Billing
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.domain.SubscriptionDetector
import id.struku.app.domain.Wrapped
import id.struku.app.security.findActivity
import id.struku.app.ui.FREE_SCANS
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.DashedRule
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.animatedLong
import id.struku.app.ui.components.skSwitchColors
import id.struku.app.ui.theme.Mono
import id.struku.app.ui.theme.Serif
import id.struku.app.ui.theme.Sk
import androidx.compose.foundation.layout.navigationBarsPadding
import id.struku.app.ui.components.navBottom
import id.struku.app.ui.components.KawungPattern
import id.struku.app.ui.theme.SkType
import kotlinx.coroutines.launch

// ===================== Langganan rutin =====================

/** Langganan dan tagihan rutin yang terdeteksi dari polamu. */
@Composable
fun SubscriptionsScreen(vm: MainViewModel, nav: NavController) {
    val all by vm.allConfirmed.collectAsStateWithLifecycle()
    val now = remember { System.currentTimeMillis() }
    val subs = remember(all) { SubscriptionDetector.detect(all, now) }
    val monthly = subs.sumOf { it.monthlyCost }
    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Langganan rutin", subtitle = "Terdeteksi otomatis dari polamu",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp + navBottom())) {
            ReceiptCard(
                Modifier.fillMaxWidth(),
                top = {
                    Text("Tagihan rutin per bulan", style = SkType.Label)
                    Spacer(Modifier.height(6.dp))
                    Text(Rupiah.format(animatedLong(monthly, 600)), style = SkType.Amount)
                    Spacer(Modifier.height(4.dp))
                },
                bottom = {
                    LedgerRow("Pembayaran rutin", "${subs.size}")
                    subs.groupBy { it.kind }.toList().sortedByDescending { (_, l) -> l.sumOf { it.monthlyCost } }.forEach { (k, l) ->
                        LedgerRow(k.label, Rupiah.format(l.sumOf { it.monthlyCost }), valueColor = if (k == SubscriptionDetector.Kind.PAYLATER) Sk.Red else Sk.Ink)
                    }
                    LedgerRow("Setahun", Rupiah.format(monthly * 12))
                },
            )
            if (subs.isEmpty()) {
                Spacer(Modifier.height(12.dp))
                Panel(Modifier.fillMaxWidth()) {
                    Text("Belum ada pola rutin", style = SkType.Label)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "StruKu mengenali langganan setelah merchant yang sama ditagih dengan nominal mirip minimal 2 kali, misalnya Netflix tiap bulan.",
                        style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2,
                    )
                }
            } else {
                SectionTitle("Daftar", trailing = "urut jatuh tempo")
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    subs.forEachIndexed { i, s ->
                        val days = ((s.nextDue - now) / (24 * 3600_000L)).toInt()
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SubscriptionIcon(s.kind)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.merchant, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        "${s.kind.label} · ${s.periodLabel} · " + if (s.estimated) "baru ${s.count} kali" else "${s.count} kali tercatat",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                AmountText(Rupiah.format(s.amount))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.padding(start = 48.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip(
                                    when {
                                        days < 0 -> "lewat ${-days} hari"
                                        days == 0 -> "ditagih hari ini"
                                        days == 1 -> "ditagih besok"
                                        else -> "${Dates.dayMonth(s.nextDue)} · $days hari lagi"
                                    },
                                    when {
                                        days < 0 -> ChipTone.ALERT
                                        days <= 3 -> ChipTone.LOW
                                        else -> ChipTone.MID
                                    },
                                )
                                if (s.kind == SubscriptionDetector.Kind.PAYLATER) Chip("utang berjalan", ChipTone.ALERT)
                                if (s.estimated) Chip("perkiraan", ChipTone.INFO)
                            }
                        }
                    }
                }
            }
            Text(
                "Langganan yang jarang dipakai adalah cara termudah untuk berhemat.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
        }
    }
}

/** Ikon bulat per jenis langganan, warna dari palet Kawung. */
@Composable
private fun SubscriptionIcon(kind: SubscriptionDetector.Kind) {
    val (icon, color) = when (kind) {
        SubscriptionDetector.Kind.STREAMING -> Icons.Rounded.LiveTv to Color(0xFF9C3B5A)
        SubscriptionDetector.Kind.MUSIC -> Icons.Rounded.MusicNote to Sk.Paid
        SubscriptionDetector.Kind.PAYLATER -> Icons.Rounded.CreditCard to Sk.Red
        SubscriptionDetector.Kind.APP -> Icons.Rounded.Cloud to Color(0xFF2F4A8A)
        SubscriptionDetector.Kind.BILL -> Icons.Rounded.Bolt to Sk.Amber
        SubscriptionDetector.Kind.OTHER -> Icons.Rounded.EventRepeat to Sk.Ink
    }
    CategoryMark(icon, color, size = 36.dp)
}

// ===================== Premium =====================

@Composable
fun PremiumScreen(vm: MainViewModel, nav: NavController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val state by vm.billing.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val debuggable = remember { (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    val s = settings ?: return

    Column(Modifier.fillMaxSize()) {
        AppBar("StruKu Premium", leading = { IconBtn(Icons.Rounded.Close, "Tutup", onClick = { nav.popBackStack() }) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp + navBottom())) {
            Text(if (s.isPremium) "Paket aktif" else "Paket", style = SkType.Label)
            Spacer(Modifier.height(8.dp))
            Text(
                if (s.isPremium) "Premium aktif. Terima kasih sudah mendukung." else "Catat tanpa batas.",
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Fitur inti tetap gratis. Premium membuka batasnya dan membantu StruKu tetap tanpa iklan.",
                style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2,
            )
            SectionTitle("Gratis vs Premium")
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                Perk(Icons.Rounded.DocumentScanner, "Scan struk", "$FREE_SCANS / bulan", "tanpa batas")
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                Perk(Icons.Rounded.AllInclusive, "Anggaran", "3 kategori", "semua")
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                Perk(Icons.Rounded.QuestionAnswer, "Tanya StruKu", "AI + offline", "AI + offline")
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                Perk(Icons.Rounded.Savings, "Iklan & jual data", "tidak ada", "tidak ada")
            }
            Text(
                "Tanya StruKu memakai Gemini untuk memahami pertanyaan bebas bila mode offline dimatikan, gratis untuk semua. Angkanya tetap dihitung dari data di HP.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.height(18.dp))
            when {
                s.premium -> Chip("langganan aktif di Google Play", ChipTone.OK)
                else -> when (val st = state) {
                    Billing.State.Loading -> Text("Menghubungi Google Play…", style = SkType.Meta)
                    is Billing.State.Ready -> {
                        BigButton("Langganan ${st.price} / ${st.period}", onClick = { context.findActivity()?.let { vm.buyPremium(it) } })
                        Text(
                            "Ditagih lewat Google Play. Batalkan kapan saja di Play Store > Pembayaran & langganan.",
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                    is Billing.State.Unavailable -> Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.AmberBg) {
                        Text("Pembelian belum tersedia", style = SkType.Label.copy(color = Sk.Amber))
                        Spacer(Modifier.height(4.dp))
                        Text(st.reason, style = MaterialTheme.typography.bodyMedium, color = Sk.Ink)
                    }
                }
            }
            if (debuggable) {
                SectionTitle("Khusus developer")
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Mode uji Premium", style = MaterialTheme.typography.titleSmall)
                            Text("Hanya muncul di build debug. Aktifkan fitur Premium tanpa membeli.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(s.premiumDebug, vm::setPremiumDebug, colors = skSwitchColors())
                    }
                }
            }
        }
    }
}

/** Satu baris perbandingan: fitur, batas Gratis (abu), dan Premium (nila + centang). */
@Composable
private fun Perk(icon: ImageVector, title: String, free: String, premium: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Sk.Ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text("Gratis: $free", style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.Check, null, tint = Sk.Paid, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(premium, style = SkType.Meta.copy(color = Sk.Ink, fontWeight = FontWeight.SemiBold))
    }
}

// ===================== Rekap bulanan "Wrapped" =====================

/** Rekap bulanan seperti cerita: geser untuk halaman berikutnya. */
@Composable
fun WrappedScreen(vm: MainViewModel, nav: NavController) {
    val thisMonth by vm.thisMonth.collectAsStateWithLifecycle()
    val lastMonth by vm.lastMonth.collectAsStateWithLifecycle()
    val all by vm.allConfirmed.collectAsStateWithLifecycle()
    val now = remember { System.currentTimeMillis() }
    // Awal bulan: tampilkan rekap bulan lalu; selebihnya bulan berjalan.
    var which by remember { mutableIntStateOf(if (Dates.dayOfMonth(now) <= 7 && lastMonth.isNotEmpty()) -1 else 0) }
    val recap = remember(thisMonth, lastMonth, all, which) {
        if (which == 0) Wrapped.compute(thisMonth, lastMonth, now)
        else {
            val r2 = Dates.monthRange(now, -2)
            Wrapped.compute(lastMonth, all.filter { it.timestamp in r2 }, Dates.monthRange(now, -1).first)
        }
    }
    val pages = 5
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        // Indikator halaman: garis tersegmen, tanpa animasi pengisian.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(pages) { i ->
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(if (i <= pager.currentPage) Sk.Pen else Sk.Fill))
            }
        }
        AppBar(
            "Rekap ${Dates.month(recap.monthTs)}",
            subtitle = if (which == 0) "Bulan berjalan" else "Bulan lalu",
            leading = { IconBtn(Icons.Rounded.Close, "Tutup", onClick = { nav.popBackStack() }) },
            actions = {
                Text(
                    if (which == 0) "Bulan lalu" else "Bulan ini",
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) {
                        which = if (which == 0) -1 else 0
                        scope.launch { pager.scrollToPage(0) }
                    }.padding(horizontal = 12.dp, vertical = 12.dp),
                    color = Sk.Pen, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
            },
        )
        if (recap.count == 0) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyReceiptsIllustration(Modifier.size(150.dp, 118.dp))
                Spacer(Modifier.height(12.dp))
                Text("Belum ada cerita untuk bulan ini", style = MaterialTheme.typography.titleMedium)
                Text("Konfirmasi beberapa transaksi dulu, lalu kembali ke sini.", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
            return@Column
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val tone = storyTones[page % storyTones.size]
            Story(tone, number = page + 1, of = pages) {
                when (page) {
                    0 -> {
                        Kicker("Bulan ini kamu adalah", tone)
                        Big(Wrapped.persona(recap), tone)
                        Body("${recap.count} transaksi dalam ${recap.activeDays} hari. Semua tercatat tanpa repot.", tone)
                    }
                    1 -> {
                        Kicker("Total pengeluaran", tone)
                        Big(Rupiah.format(animatedLong(recap.total, 900)), tone, mono = true)
                        Body(
                            recap.vsLastMonthPct?.let { p ->
                                if (p >= 0) "Naik $p% dari bulan sebelumnya." else "Turun ${-p}% dari bulan sebelumnya."
                            } ?: "Bulan pertama yang tercatat.",
                            tone,
                        )
                    }
                    2 -> {
                        val c = Categories.byId(recap.topCategory ?: "lainnya")
                        Kicker("Paling banyak ke", tone)
                        Big(c.label, tone)
                        Body("${Rupiah.format(recap.topCategoryAmount)}, atau ${if (recap.total > 0) recap.topCategoryAmount * 100 / recap.total else 0}% dari semua pengeluaran.", tone)
                        Spacer(Modifier.height(18.dp))
                        recap.byCategory.take(4).forEach { (cat, sum) ->
                            val cc = Categories.byId(cat)
                            val f = if (recap.total > 0) sum.toFloat() / recap.total else 0f
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(cc.label.substringBefore(" "), Modifier.width(92.dp), color = tone.fg, fontSize = 13.sp, maxLines = 1)
                                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50)).background(Sk.Fill)) {
                                    Box(Modifier.fillMaxWidth(f.coerceAtLeast(.0001f)).height(10.dp).clip(RoundedCornerShape(50)).background(cc.color))
                                }
                                Text("${(f * 100).toInt()}%", Modifier.width(44.dp), color = tone.fg, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End)
                            }
                        }
                    }
                    3 -> {
                        Kicker("Tempat favoritmu", tone)
                        Big(recap.topMerchant?.let { "$it ${recap.topMerchantCount}×" } ?: "-", tone)
                        Body("${recap.topMerchantCount} kali mampir, total ${Rupiah.format(recap.topMerchantAmount)}.", tone)
                        recap.biggest?.let {
                            Spacer(Modifier.height(18.dp))
                            DashedRule(color = tone.rule)
                            Spacer(Modifier.height(14.dp))
                            Kicker("Belanja terbesar", tone)
                            Spacer(Modifier.height(4.dp))
                            Body("${it.merchant}, ${Rupiah.format(it.amount)} pada ${Dates.dayTime(it.timestamp)}.", tone)
                        }
                    }
                    else -> {
                        Kicker(if (recap.income > 0) "Sisa dari pemasukan" else "Hari paling boros", tone)
                        if (recap.income > 0) {
                            Big((if (recap.saved < 0) "-" else "") + Rupiah.format(kotlin.math.abs(recap.saved)), tone, mono = true)
                            Body(if (recap.saved >= 0) "Kamu menyisihkan ${recap.saved * 100 / recap.income}% pemasukan." else "Pengeluaran melewati pemasukan. Coba atur anggaran di tab Anggaran.", tone)
                        } else {
                            Big(recap.busiestDay?.let { Dates.dayMonth(it) } ?: "-", tone, mono = true)
                            Body("Habis ${Rupiah.format(recap.busiestDayAmount)} dalam sehari.", tone)
                        }
                        Spacer(Modifier.height(24.dp))
                        Box(
                            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(tone.fg)
                                .clickable(role = Role.Button) { nav.popBackStack() },
                            contentAlignment = Alignment.Center,
                        ) { Text("Selesai", color = tone.bg, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                    }
                }
            }
        }
        val context = LocalContext.current
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (pager.currentPage < pages - 1) "Geser untuk lanjut" else "Semua angka dihitung dari data di HP ini",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
            )
            Row(
                Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Sk.Stabilo)
                    .clickable(role = Role.Button, onClickLabel = "Bagikan gambar rekap") {
                        runCatching { RecapImage.share(context, recap) }
                            .onFailure { vm.showToast("Gagal membuat gambar rekap") }
                    }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Share, null, tint = Sk.Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Bagikan ke story", color = Sk.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

/** Warna lembar cerita: bergantian nila, soga, dan gading. Semua pasangan teks lolos kontras 4,5:1. */
private data class StoryTone(val bg: Color, val fg: Color, val fg2: Color, val rule: Color)

private val InkTone = StoryTone(Sk.Ink, Sk.Surface, Sk.OnInk2, Sk.Motif)
private val PaperTone = StoryTone(Sk.Surface, Sk.Ink, Sk.Ink2, Sk.Rule)
private val SogaTone = StoryTone(Sk.Pen, Sk.Surface, Color(0xFFF6E3D3), Color(0xFFB0653A))
private val storyTones = listOf(InkTone, SogaTone, PaperTone, PaperTone, InkTone)

@Composable
private fun Story(tone: StoryTone, number: Int, of: Int, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(tone.bg)
            .border(1.dp, if (tone == PaperTone) Sk.Rule else tone.bg, shape),
    ) {
        // Lembar nila dan soga diberi pola kawung samar, lembar gading polos.
        if (tone != PaperTone) KawungPattern(Modifier.matchParentSize(), color = tone.rule, cell = 34.dp)
        Box(Modifier.fillMaxSize().padding(28.dp)) {
        Text(
            "Rekap StruKu · $number dari $of",
            Modifier.align(Alignment.TopStart),
            style = SkType.Label.copy(color = tone.fg2),
        )
        Column(Modifier.align(Alignment.CenterStart)) { content() }
        }
    }
}

@Composable private fun Kicker(t: String, tone: StoryTone) = Text(t, style = SkType.Label.copy(color = tone.fg2, fontSize = 12.sp))
@Composable private fun Big(t: String, tone: StoryTone, mono: Boolean = false) = Text(
    t, color = tone.fg,
    style = if (mono) SkType.Amount else MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 40.sp),
    modifier = Modifier.padding(vertical = 10.dp),
)
@Composable private fun Body(t: String, tone: StoryTone) = Text(t, color = tone.fg2, fontSize = 17.sp, lineHeight = 24.sp)
