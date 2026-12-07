package id.struku.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.struku.app.ui.theme.Serif
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.theme.SkType

/*
 * Komponen dasar bahasa desain "Kawung". Kartu krem bersudut lembut di atas gading, kepala nila berpola
 * kawung, aksen soga. Tanpa kaca, gradien, cahaya, atau animasi berulang.
 */

/** Latar gading untuk semua layar. */
@Composable
fun PaperBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Sk.Paper), content = content)
}

/** Menggambar pola kawung: empat kelopak lonjong mengelilingi satu titik, diulang dalam kisi. */
fun DrawScope.kawung(color: Color, cell: Float, stroke: Float, offset: Offset = Offset.Zero) {
    val cols = (size.width / cell).toInt() + 2
    val rows = (size.height / cell).toInt() + 2
    val rx = cell * .16f
    val ry = cell * .225f
    for (r in -1 until rows) for (c in -1 until cols) {
        val cx = c * cell + cell / 2 + offset.x
        val cy = r * cell + cell / 2 + offset.y
        val st = Stroke(stroke)
        drawOval(color, Offset(cx - rx, cy - cell / 2 + 0.02f * cell), Size(rx * 2, ry * 2), style = st)
        drawOval(color, Offset(cx - rx, cy + cell / 2 - ry * 2 - 0.02f * cell), Size(rx * 2, ry * 2), style = st)
        drawOval(color, Offset(cx - cell / 2 + 0.02f * cell, cy - rx), Size(ry * 2, rx * 2), style = st)
        drawOval(color, Offset(cx + cell / 2 - ry * 2 - 0.02f * cell, cy - rx), Size(ry * 2, rx * 2), style = st)
        drawCircle(color, stroke * 1.2f, Offset(cx, cy))
    }
}

/** Pola kawung sebagai latar. */
@Composable
fun KawungPattern(modifier: Modifier = Modifier, color: Color = Sk.Motif, cell: Dp = 26.dp) {
    Canvas(modifier) { kawung(color, cell.toPx(), 1.2.dp.toPx()) }
}

/** Satu motif kawung kecil sebagai hiasan judul bagian. */
@Composable
fun KawungMark(modifier: Modifier = Modifier, color: Color = Sk.Pen, size: Dp = 12.dp) {
    Canvas(modifier.size(size)) {
        val c = this.size.minDimension
        val rx = c * .17f; val ry = c * .24f; val st = Stroke(1.4.dp.toPx())
        drawOval(color, Offset(c / 2 - rx, 0f), Size(rx * 2, ry * 2), style = st)
        drawOval(color, Offset(c / 2 - rx, c - ry * 2), Size(rx * 2, ry * 2), style = st)
        drawOval(color, Offset(0f, c / 2 - rx), Size(ry * 2, rx * 2), style = st)
        drawOval(color, Offset(c - ry * 2, c / 2 - rx), Size(ry * 2, rx * 2), style = st)
    }
}

/**
 * Kepala layar nila dengan pola kawung samar. Isi ditaruh di atasnya; [overlap] memberi ruang di bawah
 * supaya kartu berikutnya bisa "naik" menimpa kepala.
 */
@Composable
fun InkHeader(modifier: Modifier = Modifier, overlap: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().background(Sk.Ink)) {
        KawungPattern(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 16.dp + overlap), content = content)
    }
}

/** Kartu krem dengan garis rambut. [edge] untuk menandai status (mis. kunyit = perlu dicek). */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    fill: Color = Sk.Surface,
    edge: Color = Sk.Rule,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .let {
                if (onClick != null) {
                    val src = remember { MutableInteractionSource() }
                    it.clickable(interactionSource = src, indication = ripple(color = Sk.Ink), onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                } else it
            }
            .padding(padding),
        content = content,
    )
}

/** Garis pemisah tipis. */
@Composable
fun DashedRule(modifier: Modifier = Modifier, color: Color = Sk.Rule) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/**
 * Kartu ringkasan utama: kartu krem besar, dibagi garis tipis dengan satu motif kawung soga di tengahnya.
 * Dipakai untuk angka terpenting di sebuah layar.
 */
@Composable
fun ReceiptCard(
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(Sk.Surface)
            .border(1.dp, Sk.Rule, shape)
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp), content = top)
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(Sk.Rule))
            KawungMark(Modifier.padding(horizontal = 10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(Sk.Rule))
        }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp), content = bottom)
    }
}

/** Meter anggaran. Hijau daun aman, amber >= 80%, merah bata > 100%. */
@Composable
fun Meter(fraction: Float, modifier: Modifier = Modifier, height: Dp = 8.dp, track: Color = Sk.Fill) {
    val f = animatedProgress(fraction.coerceIn(0f, 1f), durationMs = 500)
    val color = meterColor(fraction)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(track)
    ) {
        Box(
            Modifier
                .fillMaxWidth(f.coerceAtLeast(0.0001f))
                .height(height)
                .clip(RoundedCornerShape(height / 2))
                .background(color)
        )
    }
}

fun meterColor(fraction: Float): Color = when {
    fraction > 1f -> Sk.Red
    fraction >= .8f -> Sk.Amber
    else -> Sk.Paid
}

enum class ChipTone { OK, MID, LOW, INFO, ALERT }

/** Label status berbentuk pil. Warna tidak pernah jadi satu-satunya penanda: teksnya selalu menjelaskan. */
@Composable
fun Chip(text: String, tone: ChipTone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        ChipTone.OK -> Sk.PaidBg to Sk.Paid
        ChipTone.MID -> Sk.Fill to Sk.Ink
        ChipTone.LOW -> Sk.AmberBg to Sk.Amber
        ChipTone.INFO -> Sk.PenBg to Sk.Pen
        ChipTone.ALERT -> Sk.RedBg to Sk.Red
    }
    Text(
        text,
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        color = fg,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

fun confidenceTone(c: Float): ChipTone = when {
    c >= .95f -> ChipTone.OK
    c >= .8f -> ChipTone.MID
    else -> ChipTone.LOW
}

fun confidenceLabel(c: Float): String = when {
    c >= .95f -> "Yakin ${(c * 100).toInt()}%"
    c >= .8f -> "${(c * 100).toInt()}%"
    else -> "Cek · ${(c * 100).toInt()}%"
}

/** Tanda sumber: lingkaran 40dp berisi inisial atau ikon. */
@Composable
fun SourceLogo(text: String, @Suppress("UNUSED_PARAMETER") color: Color = Sk.Ink, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Sk.Fill),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = Sk.Ink, modifier = Modifier.size(20.dp))
        else Text(text, color = Sk.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
    }
}

/** Ikon kategori: lingkaran berwarna kategori, ikon krem. */
@Composable
fun CategoryMark(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Sk.Surface, modifier = Modifier.size(size * .5f)) }
}

/** Tombol ikon 48dp tanpa latar (target sentuh tetap 48dp). */
@Composable
fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Sk.Ink) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(interactionSource = src, indication = ripple(color = tint), onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp)) }
}

/** Tombol utama: nila penuh, tinggi 54dp. */
@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(16.dp)
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(src, .98f)
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .background(if (enabled) Sk.Ink else Sk.Fill)
            .clickable(interactionSource = src, indication = ripple(color = Sk.Surface), enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) Sk.Surface else Sk.Ink3, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

/** Tombol sekunder: krem dengan garis tegas, tinggi 48dp. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sk.Ink, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(16.dp)
    val src = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(src, .98f)
            .height(48.dp)
            .clip(shape)
            .background(Sk.Surface)
            .border(1.dp, Sk.RuleStrong, shape)
            .clickable(interactionSource = src, indication = ripple(color = Sk.Ink), role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
        }
        Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

/** Tautan teks soga dengan target sentuh 48dp. */
@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sk.Pen) {
    Text(
        text,
        modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp,
    )
}

/** Bilah judul layar: keterangan kecil di atas, judul serif, aksi di kanan. */
@Composable
fun AppBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = if (leading != null) 4.dp else 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
        }
        actions()
    }
}

/** Judul bagian: motif kawung soga kecil, judul tebal, keterangan di kanan. */
@Composable
fun SectionTitle(text: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        KawungMark(size = 11.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Text(trailing, style = SkType.Meta, maxLines = 1)
        }
    }
}

/** Nominal rupiah dengan angka sejajar. */
@Composable
fun AmountText(text: String, modifier: Modifier = Modifier, color: Color = Sk.Ink, size: Int = 15) {
    Text(text, modifier, style = SkType.AmountSmall.copy(fontSize = size.sp), color = color, maxLines = 1)
}

/** Pilihan filter berbentuk pil: terpilih = nila penuh, lainnya = krem bergaris. Tinggi minimum 44dp. */
@Composable
fun Pill(label: String, selected: Boolean, modifier: Modifier = Modifier, count: Int? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (selected) Sk.Ink else Sk.Surface)
            .border(1.dp, if (selected) Sk.Ink else Sk.RuleStrong, shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (selected) Sk.Surface else Sk.Ink, maxLines = 1)
        if (count != null && count > 0) {
            Spacer(Modifier.width(6.dp))
            Text("$count", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (selected) Sk.Stabilo else Sk.Pen)
        }
    }
}

/** Warna kolom isian: krem, garis tegas, fokus soga. */
@Composable
fun skFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Sk.Surface,
    unfocusedContainerColor = Sk.Surface,
    focusedBorderColor = Sk.Pen,
    unfocusedBorderColor = Sk.RuleStrong,
    focusedLabelColor = Sk.Pen,
    unfocusedLabelColor = Sk.Ink2,
    cursorColor = Sk.Pen,
    focusedTextColor = Sk.Ink,
    unfocusedTextColor = Sk.Ink,
    focusedPlaceholderColor = Sk.Ink3,
    unfocusedPlaceholderColor = Sk.Ink3,
)

/** Saklar: hidup = nila dengan jempol krem, mati = garis tegas. */
@Composable
fun skSwitchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = Sk.Surface,
    checkedTrackColor = Sk.Ink,
    checkedBorderColor = Sk.Ink,
    uncheckedThumbColor = Sk.Ink2,
    uncheckedTrackColor = Sk.Fill,
    uncheckedBorderColor = Sk.RuleStrong,
)

/** Baris rincian: label kiri, nilai tebal di kanan. */
@Composable
fun LedgerRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = Sk.Ink) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = Sk.Ink2, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.width(12.dp))
        Text(value, style = SkType.AmountSmall.copy(fontSize = 14.sp), color = valueColor, maxLines = 1)
    }
}

/** Tinggi navigasi bawah tanpa inset sistem: tonjolan tombol Scan 14 + garis 1 + baris tab ~70. */
val BottomBarHeight: Dp = 86.dp

/**
 * Ruang kosong di dasar layar tab supaya isi terakhir tidak tertimpa navigasi bawah:
 * tinggi navigasi + inset navigasi sistem (gesture atau tiga tombol) + jarak napas 20dp.
 */
@Composable
fun bottomBarSpace(): Dp =
    BottomBarHeight + androidx.compose.foundation.layout.WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding() + 20.dp

/** Inset navigasi sistem di dasar layar (untuk layar tanpa navigasi bawah StruKu). */
@Composable
fun navBottom(): Dp =
    androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
