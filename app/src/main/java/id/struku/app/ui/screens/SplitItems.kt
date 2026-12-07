package id.struku.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.Bill
import id.struku.app.domain.BillItem
import id.struku.app.domain.Dates
import id.struku.app.domain.ItemSplit
import id.struku.app.domain.Rupiah
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.Chip
import id.struku.app.ui.components.ChipTone
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.components.KawungMark
import id.struku.app.ui.components.LedgerRow
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.ReceiptCard
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.TextLink
import id.struku.app.ui.components.skFieldColors
import id.struku.app.ui.theme.Serif
import id.struku.app.ui.theme.Sk
import id.struku.app.ui.theme.SkType

/** Warna avatar: orang ke-0 (Kamu) nila, lainnya dari palet kategori Kawung. */
private val AvatarColors = listOf(
    Sk.Ink, Sk.Pen, Sk.Paid, Color(0xFF2F4A8A), Color(0xFF9C3B5A), Color(0xFF1F6E6A), Color(0xFF5B4B94), Sk.Amber,
)

fun avatarColor(i: Int): Color = AvatarColors[i.mod(AvatarColors.size)]

/**
 * Split bill per item: pilih orang, ketuk menu yang dia makan (satu menu bisa beberapa orang),
 * pajak/service dibagi proporsional, lalu kirim tagihan tiap orang lewat WhatsApp.
 */
@Composable
fun SplitItemsScreen(vm: MainViewModel, nav: NavController, id: Long) {
    var tx by remember { mutableStateOf<TransactionEntity?>(null) }
    LaunchedEffect(id) { tx = vm.getTx(id) }
    val t = tx ?: return
    var bill by remember(t.id) {
        mutableStateOf(ItemSplit.decode(t.items) ?: Bill(emptyList(), total = t.amount))
    }
    var active by remember(t.id) { mutableStateOf(if (bill.people.size > 1) 1 else 0) }
    var settled by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<SplitDialog?>(null) }
    val context = LocalContext.current
    val date = remember(t.timestamp) { Dates.dayMonth(t.timestamp) }
    val shares = remember(bill) { ItemSplit.compute(bill) }
    val start = remember(t.id) { bill }

    // Pilihan orang & menu disimpan saat keluar, supaya bisa dilanjutkan nanti.
    val latest by rememberUpdatedState(bill)
    DisposableEffect(t.id) {
        onDispose { if (!settled && latest != start) vm.saveBill(t, latest) }
    }

    Column(Modifier.fillMaxSize()) {
        AppBar(
            "Split bill", subtitle = "${t.merchant} · $date",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // ---------- Orang ----------
            SectionTitle("Siapa saja?", trailing = "${bill.people.size} orang")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                bill.people.forEachIndexed { i, name ->
                    PersonPick(name, i, selected = i == active, onClick = {
                        if (i == active && i > 0) dialog = SplitDialog.Person(i) else active = i
                    })
                }
                AddPerson { dialog = SplitDialog.NewPerson }
            }
            Text(
                if (bill.people.size < 2) "Tambah teman yang ikut makan dulu."
                else "Pilih ${bill.people[active]}, lalu ketuk menu yang dia pesan. Menu tanpa avatar dibagi rata ke semua.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
            )

            // ---------- Menu ----------
            SectionTitle("Menu di struk", trailing = if (bill.items.isEmpty()) null else "${bill.items.size} item")
            if (bill.items.isEmpty()) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("Rincian menu belum ada", style = SkType.Label)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Transaksi ini tidak punya baris menu (misalnya dari notifikasi). Tambahkan menunya, atau biarkan kosong untuk bagi rata ${Rupiah.format(bill.grandTotal)}.",
                        style = MaterialTheme.typography.bodyMedium, color = Sk.Ink2,
                    )
                }
            } else {
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    bill.items.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = Sk.Rule)
                        ItemRow(
                            item, bill.people, active,
                            onToggle = {
                                val who = item.people.toMutableSet()
                                if (!who.add(active)) who.remove(active)
                                bill = bill.copy(items = bill.items.toMutableList().also { it[i] = item.copy(people = who.sorted()) })
                            },
                            onLongEdit = { dialog = SplitDialog.Item(i) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (bill.items.isNotEmpty() && bill.people.size > 1) {
                    TextLink("Semua menu ke ${bill.people[active]}", onClick = {
                        bill = bill.copy(items = bill.items.map { it.copy(people = listOf(active)) })
                    })
                }
                TextLink("+ Tambah menu", onClick = { dialog = SplitDialog.Item(-1) })
            }

            // ---------- Ringkasan struk ----------
            val extra = bill.grandTotal - bill.itemsSum - bill.tax - bill.service + bill.discount
            ReceiptCard(
                Modifier.fillMaxWidth(),
                top = {
                    Text("Total struk", style = SkType.Label)
                    Spacer(Modifier.height(6.dp))
                    Text(Rupiah.format(bill.grandTotal), style = SkType.Amount)
                    Spacer(Modifier.height(4.dp))
                },
                bottom = {
                    LedgerRow("Subtotal menu", Rupiah.format(bill.itemsSum))
                    EditableRow("Pajak (PB1/PPN)", bill.tax) { dialog = SplitDialog.Amount("tax") }
                    EditableRow("Service", bill.service) { dialog = SplitDialog.Amount("service") }
                    if (bill.discount > 0) EditableRow("Diskon", -bill.discount) { dialog = SplitDialog.Amount("discount") }
                    if (bill.items.isNotEmpty() && extra != 0L) LedgerRow("Pembulatan / selisih", Rupiah.format(extra), valueColor = Sk.Amber)
                    Text(
                        "Pajak dan service dibagi sesuai besar pesanan tiap orang.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
                    )
                },
            )

            // ---------- Per orang ----------
            SectionTitle("Total per orang")
            shares.forEach { s ->
                ShareCard(
                    s, onSend = if (s.person == 0) null else {
                        { shareText(context, ItemSplit.message(bill, s, t.merchant, date), whatsapp = true) }
                    },
                )
                Spacer(Modifier.height(10.dp))
            }
            if (bill.people.size > 1) {
                GhostButton(
                    "Kirim ringkasan ke grup", icon = Icons.Rounded.Groups, modifier = Modifier.fillMaxWidth(),
                    onClick = { shareText(context, ItemSplit.summary(bill, shares, t.merchant, date), whatsapp = true) },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        HorizontalDivider(color = Sk.Rule)
        Column(Modifier.background(Sk.Surface).padding(16.dp).navigationBarsPadding()) {
            val mine = shares.firstOrNull()?.total ?: bill.grandTotal
            BigButton(
                if (bill.people.size > 1) "Catat bagianku ${Rupiah.format(mine)}" else "Tambah teman dulu",
                enabled = bill.people.size > 1,
                onClick = {
                    settled = true
                    vm.settleItemSplit(t, bill)
                    // Layar edit di belakang memegang nominal lama; tutup sekalian supaya tidak tertimpa.
                    if (!nav.popBackStack(Routes.EDIT, inclusive = true)) nav.popBackStack()
                },
            )
        }
    }

    when (val d = dialog) {
        null -> {}
        SplitDialog.NewPerson -> TextEditDialog("Nama teman", "", onDismiss = { dialog = null }) { v ->
            val name = v.trim().take(24)
            if (name.isNotEmpty()) {
                bill = bill.copy(people = bill.people + name)
                active = bill.people.lastIndex
            }
        }
        is SplitDialog.Person -> PersonDialog(
            bill.people[d.index],
            onDismiss = { dialog = null },
            onRename = { n -> bill = bill.copy(people = bill.people.toMutableList().also { it[d.index] = n.take(24) }) },
            onRemove = {
                bill = removePerson(bill, d.index)
                active = 0
            },
        )
        is SplitDialog.Item -> ItemDialog(
            bill.items.getOrNull(d.index),
            onDismiss = { dialog = null },
            onSave = { item ->
                bill = bill.copy(
                    items = if (d.index < 0) bill.items + item
                    else bill.items.toMutableList().also { it[d.index] = item.copy(people = it[d.index].people) },
                )
            },
            onDelete = if (d.index < 0) null else {
                { bill = bill.copy(items = bill.items.toMutableList().also { it.removeAt(d.index) }) }
            },
        )
        is SplitDialog.Amount -> {
            val cur = when (d.field) { "tax" -> bill.tax; "service" -> bill.service; else -> bill.discount }
            val title = when (d.field) { "tax" -> "Pajak (Rp)"; "service" -> "Service (Rp)"; else -> "Diskon (Rp)" }
            TextEditDialog(title, cur.toString(), numeric = true, onDismiss = { dialog = null }) { v ->
                val n = v.filter { it.isDigit() }.toLongOrNull() ?: 0
                // Total struk ikut menyesuaikan supaya subtotal + pajak + service − diskon tetap pas.
                val b = when (d.field) { "tax" -> bill.copy(tax = n); "service" -> bill.copy(service = n); else -> bill.copy(discount = n) }
                bill = b.copy(total = 0)
            }
        }
    }
}

private sealed interface SplitDialog {
    data object NewPerson : SplitDialog
    data class Person(val index: Int) : SplitDialog
    data class Item(val index: Int) : SplitDialog
    data class Amount(val field: String) : SplitDialog
}

/** Hapus orang dan geser indeks orang sesudahnya. */
private fun removePerson(bill: Bill, index: Int): Bill = bill.copy(
    people = bill.people.filterIndexed { i, _ -> i != index },
    items = bill.items.map { item ->
        item.copy(people = item.people.filter { it != index }.map { if (it > index) it - 1 else it })
    },
)

@Composable
fun Avatar(name: String, index: Int, size: Dp = 40.dp, ring: Boolean = false) {
    val c = avatarColor(index)
    Box(
        Modifier
            .size(size)
            .then(if (ring) Modifier.border(2.dp, Sk.Stabilo, CircleShape).padding(3.dp) else Modifier)
            .clip(CircleShape)
            .background(c),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            color = Sk.Surface, fontFamily = Serif, fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * .42f).sp,
        )
    }
}

@Composable
private fun PersonPick(name: String, index: Int, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClickLabel = "Pilih $name", onClick = onClick)
            .semantics { stateDescription = if (selected) "dipilih" else "tidak dipilih" }
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Avatar(name, index, size = 52.dp, ring = selected)
        Spacer(Modifier.height(6.dp))
        Text(
            name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) Sk.Ink else Sk.Ink2, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun AddPerson(onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = "Tambah teman", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(Sk.Fill).border(1.dp, Sk.RuleStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PersonAdd, null, tint = Sk.Ink) }
        Spacer(Modifier.height(6.dp))
        Text("Tambah", style = MaterialTheme.typography.labelMedium, color = Sk.Ink2)
    }
}

@Composable
private fun ItemRow(item: BillItem, people: List<String>, active: Int, onToggle: () -> Unit, onLongEdit: () -> Unit) {
    val mine = active in item.people
    val bg by animateColorAsState(if (mine) Sk.PenBg else Color.Transparent, label = "item")
    val who = item.people.filter { it in people.indices }
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(role = Role.Checkbox, onClickLabel = if (mine) "Lepas dari ${people[active]}" else "Berikan ke ${people[active]}", onClick = onToggle)
            .semantics {
                contentDescription = "${item.name}, ${Rupiah.format(item.price)}, " +
                    if (who.isEmpty()) "dibagi rata" else who.joinToString(", ") { people[it] }
            }
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                (if (item.qty > 1) "${item.qty}× " else "") + item.name,
                style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            if (who.isEmpty()) Chip("Dibagi rata", ChipTone.MID)
            else Row {
                who.forEachIndexed { k, p ->
                    Box(Modifier.offset(x = (-8 * k).dp)) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Sk.Surface).padding(2.dp)) { Avatar(people[p], p, size = 22.dp) }
                    }
                }
                if (who.size > 1) Text(
                    "bagi ${who.size}", style = SkType.Meta,
                    modifier = Modifier.align(Alignment.CenterVertically).offset(x = (-8 * (who.size - 1) + 6).dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(Rupiah.format(item.price), style = SkType.AmountSmall)
            Text(
                "ubah", style = SkType.Meta.copy(color = Sk.Pen),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Ubah ${item.name}", onClick = onLongEdit)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun EditableRow(label: String, value: Long, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Ubah ${label.lowercase()}", onClick = onClick)) {
        LedgerRow(label, Rupiah.format(value) + "  ✎")
    }
}

@Composable
private fun ShareCard(s: ItemSplit.Share, onSend: (() -> Unit)?) {
    Panel(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(s.name, s.person, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (s.portions.isEmpty()) "Belum ada menu" else "${s.portions.size} menu · pajak & service ${Rupiah.format(s.extra)}",
                    style = SkType.Meta, maxLines = 1,
                )
            }
            Text(Rupiah.format(s.total), style = SkType.Amount.copy(fontSize = 22.sp), color = if (s.person == 0) Sk.Ink else Sk.Pen)
        }
        if (s.portions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            s.portions.forEach { p ->
                Row(Modifier.fillMaxWidth().padding(start = 52.dp, top = 2.dp)) {
                    KawungMark(Modifier.align(Alignment.CenterVertically), color = Sk.RuleStrong, size = 7.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        p.name + if (p.sharedWith > 1) " (bagi ${p.sharedWith})" else "",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(Rupiah.format(p.amount), style = SkType.Meta)
                }
            }
        }
        if (onSend != null) {
            Spacer(Modifier.height(12.dp))
            WhatsAppButton("Kirim ke WhatsApp", onSend)
        }
    }
}

/** Tombol hijau tua (Paid) supaya terasa "kirim", tetap dalam palet Kawung. */
@Composable
private fun WhatsAppButton(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Sk.Paid)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Sk.Surface, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Sk.Surface, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun PersonDialog(name: String, onDismiss: () -> Unit, onRename: (String) -> Unit, onRemove: () -> Unit) {
    var v by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah teman") },
        text = {
            OutlinedTextField(v, { v = it }, singleLine = true, label = { Text("Nama") }, colors = skFieldColors(), shape = RoundedCornerShape(14.dp))
        },
        confirmButton = { TextButton(onClick = { if (v.isNotBlank()) onRename(v.trim()); onDismiss() }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = { onRemove(); onDismiss() }) { Text("Hapus", color = Sk.Red) } },
    )
}

@Composable
private fun ItemDialog(item: BillItem?, onDismiss: () -> Unit, onSave: (BillItem) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var price by remember { mutableStateOf(item?.price?.toString() ?: "") }
    var qty by remember { mutableStateOf((item?.qty ?: 1).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "Tambah menu" else "Ubah menu") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nama menu") }, colors = skFieldColors(), shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.height(8.dp))
                Row {
                    OutlinedTextField(
                        qty, { qty = it.filter { c -> c.isDigit() }.take(2) }, singleLine = true, label = { Text("Jml") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = skFieldColors(), shape = RoundedCornerShape(14.dp), modifier = Modifier.width(76.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        price, { price = it.filter { c -> c.isDigit() } }, singleLine = true, label = { Text("Harga total (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = skFieldColors(), shape = RoundedCornerShape(14.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = price.toLongOrNull() ?: 0
                if (name.isNotBlank() && p > 0) onSave(BillItem(name.trim(), p, (qty.toIntOrNull() ?: 1).coerceIn(1, 99), item?.people ?: emptyList()))
                onDismiss()
            }) { Text("Simpan") }
        },
        dismissButton = {
            if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }) { Text("Hapus", color = Sk.Red) }
            else TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

/** Kirim teks ke WhatsApp; bila tidak terpasang, pakai lembar bagikan Android. */
fun shareText(context: Context, text: String, whatsapp: Boolean) {
    val base = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    if (whatsapp) {
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                context.startActivity(Intent(base).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) { }
        }
    }
    context.startActivity(Intent.createChooser(base, "Kirim tagihan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
