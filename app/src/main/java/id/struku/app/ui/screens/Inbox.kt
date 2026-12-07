package id.struku.app.ui.screens

import id.struku.app.ui.theme.Mono
import id.struku.app.ui.theme.SkType
import id.struku.app.ui.components.AmountText
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.Pill
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import id.struku.app.data.NotificationApps
import id.struku.app.data.Source
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.SourceLogo
import id.struku.app.ui.components.confidenceLabel
import id.struku.app.ui.components.confidenceTone
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.components.bottomBarSpace

@Composable
fun InboxScreen(vm: MainViewModel, nav: NavController) {
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = drafts.filter { filter == null || it.source.name == filter }
    val byId = drafts.associateBy { it.id }
    val confident = drafts.count { it.confidence >= .95f && it.duplicateOfId == null }

    Column(Modifier.fillMaxSize()) {
        AppBar(
            title = "Kotak masuk",
            subtitle = when {
                drafts.isEmpty() -> "Tidak ada draf"
                drafts.any { it.source == Source.NOTIF } ->
                    "${drafts.size} draf · ${drafts.count { it.source == Source.NOTIF }} dari notifikasi, 0 ketukan"
                else -> "${drafts.size} draf · geser ke kanan bila benar"
            },
        )
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill("Semua", filter == null, count = drafts.size) { filter = null }
            val sources = buildList {
                add(Source.NOTIF); add(Source.STRUK); add(Source.SCREENSHOT); add(Source.KETIK)
                if (drafts.any { it.source == Source.MANUAL }) add(Source.MANUAL)
            }
            sources.forEach { s ->
                Pill(s.label, filter == s.name, count = drafts.count { it.source == s }) { filter = s.name }
            }
        }
        if (confident > 1) {
            // Aksi massal dijelaskan dengan kata, bukan ikon misterius di pojok.
            Panel(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                fill = Sk.PaidBg, edge = Sk.Paid.copy(alpha = .35f), padding = 4.dp,
                onClick = { vm.confirmAllConfident() }, onClickLabel = "Konfirmasi $confident draf yang yakin",
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DoneAll, null, tint = Sk.Paid, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Konfirmasi $confident draf yang yakin (di atas 95%)", style = MaterialTheme.typography.titleSmall, color = Sk.Paid)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (shown.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyReceiptsIllustration(Modifier.size(150.dp, 112.dp))
                Spacer(Modifier.height(14.dp))
                Text("Semua beres", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Draf dari notifikasi, struk, screenshot, dan ketik bebas akan muncul di sini.",
                    style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                GhostButton("Ketik transaksi", onClick = { nav.navigate(Routes.TYPE) }, icon = Icons.Rounded.Edit)
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomBarSpace()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(shown, key = { it.id }) { t ->
                Box(Modifier.animateItem()) {
                    if (t.duplicateOfId != null) {
                        val original by produceState(byId[t.duplicateOfId], t.duplicateOfId) {
                            value = t.duplicateOfId?.let { vm.getTx(it) }
                        }
                        DuplicateCard(t, original, onMerge = { vm.mergeDuplicate(t) }, onSplit = { vm.splitDuplicate(t) })
                    } else {
                        SwipeDraft(t, onConfirm = { vm.confirmDraft(t) }, onEdit = { nav.navigate(Routes.edit(t.id)) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeDraft(t: TransactionEntity, onConfirm: () -> Unit, onEdit: () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.StartToEnd) { onConfirm(); true } else false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            // Di bawah kartu: cap hijau "Benar" yang terlihat saat kartu digeser.
            Row(
                Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Sk.Paid).padding(start = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Sk.Surface)
                Spacer(Modifier.width(8.dp))
                Text("Benar", color = Sk.Surface, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
        },
    ) {
        DraftCard(t, onConfirm, onEdit)
    }
}

@Composable
fun DraftCard(t: TransactionEntity, onConfirm: () -> Unit, onEdit: () -> Unit) {
    val cat = Categories.byId(t.category)
    val app = NotificationApps.all.firstOrNull { it.name == t.sourceApp }
    val shape = RoundedCornerShape(14.dp)
    val doubtful = t.confidence < .8f
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Sk.Surface)
            .border(1.dp, if (doubtful) Sk.Amber.copy(alpha = .5f) else Sk.Rule, shape)
            .clickable(onClickLabel = "Edit draf", onClick = onEdit)
            .semantics {
                customActions = listOf(CustomAccessibilityAction("Benar, simpan ${t.merchant}") { onConfirm(); true })
            }
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceLogo(
            text = app?.short ?: t.source.short,
            icon = if (app == null) cat.icon else null,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${t.sourceApp ?: t.source.label} · ${Dates.time(t.timestamp)}",
                style = SkType.Label,
            )
            Text(t.merchant, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Chip(cat.label.substringBefore(" &"), ChipTone.MID)
                Chip(confidenceLabel(t.confidence), confidenceTone(t.confidence))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            AmountText(
                (if (t.isIncome) "+" else "") + Rupiah.plain(t.amount),
                color = if (t.isIncome) Sk.Paid else Sk.Ink, size = 16,
            )
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClickLabel = "Benar, simpan ${t.merchant}", onClick = onConfirm),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(50)).border(1.5.dp, Sk.Paid, RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Check, "Benar, simpan ${t.merchant}", tint = Sk.Paid, modifier = Modifier.size(18.dp)) }
            }
        }
    }
}

/** Kartu duplikat: dua sumber berdampingan, pilih Gabung atau Pisah (F-06). */
@Composable
private fun DuplicateCard(t: TransactionEntity, original: TransactionEntity?, onMerge: () -> Unit, onSplit: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.Amber.copy(alpha = .45f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Kemungkinan duplikat", style = SkType.Label.copy(color = Sk.Amber), modifier = Modifier.weight(1f))
            AmountText(Rupiah.plain(t.amount))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DupSide(original, Modifier.weight(1f))
            DupSide(t, Modifier.weight(1f))
        }
        Text(
            "Nominal sama dalam 15 menit. Gabung bila ini satu pembelian.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Gabung", onClick = onMerge, modifier = Modifier.weight(1f))
            GhostButton("Pisah", onClick = onSplit, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DupSide(t: TransactionEntity?, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Sk.Surface).border(1.dp, Sk.Rule, RoundedCornerShape(14.dp)).padding(10.dp)) {
        if (t == null) {
            Text("Sudah dikonfirmasi", style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Text("${t.sourceApp ?: t.source.label} · ${Dates.time(t.timestamp)}", style = SkType.Label)
        Text(t.merchant, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    }
}
