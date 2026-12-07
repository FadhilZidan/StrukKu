package id.struku.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.data.Source
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.HistoryFilter
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.theme.Sk
import androidx.compose.foundation.layout.navigationBarsPadding
import id.struku.app.ui.components.navBottom
import id.struku.app.ui.theme.SkType
import id.struku.app.ui.components.Pill
import id.struku.app.ui.components.CategoryMark
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.skFieldColors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.style.TextOverflow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Riwayat semua transaksi terkonfirmasi dengan pencarian dan filter. */
@Composable
fun HistoryScreen(vm: MainViewModel, nav: NavController) {
    val all by vm.allConfirmed.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(HistoryFilter.Kind.ALL.name) }

    val criteria = HistoryFilter.Criteria(query, category, source?.let { Source.valueOf(it) }, HistoryFilter.Kind.valueOf(kind))
    val shown = remember(all, criteria) { HistoryFilter.apply(all, criteria) }
    val groups = remember(shown) { HistoryFilter.byDay(shown) }
    val totalOut = shown.filter { !it.isIncome }.sumOf { it.amount }
    val totalIn = shown.filter { it.isIncome }.sumOf { it.amount }

    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Riwayat", subtitle = "${all.size} transaksi tercatat",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
        )
        OutlinedTextField(
            query, { query = it.take(40) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Cari merchant, catatan, atau nominal (mis. kopi 25rb)") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Sk.Ink2) },
            trailingIcon = {
                if (query.isNotEmpty()) IconBtn(Icons.Rounded.Close, "Hapus pencarian", onClick = { query = "" })
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = skFieldColors(),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill("Semua", kind == "ALL" && category == null && source == null, onClick = { kind = "ALL"; category = null; source = null })
            Pill("Pengeluaran", kind == "EXPENSE", onClick = { kind = if (kind == "EXPENSE") "ALL" else "EXPENSE" })
            Pill("Pemasukan", kind == "INCOME", onClick = { kind = if (kind == "INCOME") "ALL" else "INCOME" })
            Categories.expense.forEach { c ->
                Pill(c.label.substringBefore(" "), category == c.id, onClick = { category = if (category == c.id) null else c.id })
            }
            listOf(Source.NOTIF, Source.STRUK, Source.SCREENSHOT, Source.KETIK, Source.MANUAL).forEach { s ->
                Pill(s.label, source == s.name, onClick = { source = if (source == s.name) null else s.name })
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("${shown.size} hasil", style = SkType.Label, modifier = Modifier.weight(1f))
            Text(
                "keluar ${Rupiah.short(totalOut)}" + if (totalIn > 0) " · masuk ${Rupiah.short(totalIn)}" else "",
                style = SkType.Meta,
            )
        }
        if (shown.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyReceiptsIllustration(Modifier.size(140.dp, 110.dp))
                Spacer(Modifier.height(12.dp))
                Text(if (all.isEmpty()) "Belum ada transaksi" else "Tidak ada yang cocok", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (all.isEmpty()) "Transaksi yang kamu konfirmasi akan muncul di sini." else "Coba kata kunci lain atau hapus filter.",
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp + navBottom()),
        ) {
            groups.forEach { (dayTs, list) ->
                // Satu hari = satu lembar: kepala tanggal + total hari, baris dipisah garis rambut.
                item(key = "h$dayTs") {
                    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                        Text(dayLabel(dayTs), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(Rupiah.format(list.filter { !it.isIncome }.sumOf { it.amount }), style = SkType.Meta.copy(color = Sk.Ink))
                    }
                }
                itemsIndexed(list, key = { _, t -> t.id }) { i, t ->
                    val top = if (i == 0) 12.dp else 0.dp
                    val bottom = if (i == list.lastIndex) 12.dp else 0.dp
                    Column(
                        Modifier.animateItem()
                            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
                            .background(Sk.Surface)
                    ) {
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 66.dp), color = Sk.Rule)
                        TxRow(t) { nav.navigate(Routes.edit(t.id)) }
                    }
                }
            }
        }
    }
}

private val dayFmt = SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id", "ID"))

private fun dayLabel(ts: Long): String {
    val today = HistoryFilter.startOfDay(System.currentTimeMillis())
    return when (ts) {
        today -> "Hari ini"
        today - 24 * 3600_000L -> "Kemarin"
        else -> dayFmt.format(Date(ts)).replaceFirstChar { it.uppercase() }
    }
}

/** Satu baris transaksi: ikon kategori, merchant, sumber dan jam, nominal mono. Latar ditentukan pemanggil. */
@Composable
fun TxRow(t: TransactionEntity, onClick: () -> Unit) {
    val c = Categories.byId(t.category)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClickLabel = "Ubah ${t.merchant}", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryMark(c.icon, c.color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.merchant, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(c.label, t.sourceApp ?: t.source.label, Dates.time(t.timestamp)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (t.note.isNotBlank()) Text("“${t.note}”", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        AmountText(
            (if (t.isIncome) "+" else "") + Rupiah.format(t.amount),
            color = if (t.isIncome) Sk.Paid else Sk.Ink,
        )
    }
}
