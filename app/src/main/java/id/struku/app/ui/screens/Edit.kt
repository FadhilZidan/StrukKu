package id.struku.app.ui.screens

import id.struku.app.domain.Rupiah
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import id.struku.app.domain.Categories
import id.struku.app.domain.Dates
import id.struku.app.ui.MainViewModel
import id.struku.app.ui.Routes
import id.struku.app.ui.components.AppBar
import id.struku.app.ui.components.BigButton
import id.struku.app.ui.components.Panel
import id.struku.app.ui.components.SectionTitle
import id.struku.app.ui.components.CategoryMark
import id.struku.app.ui.components.skFieldColors
import id.struku.app.ui.components.skSwitchColors
import id.struku.app.ui.theme.SkType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.struku.app.ui.components.GhostButton
import id.struku.app.ui.components.IconBtn
import id.struku.app.ui.theme.Sk

/** Ketuk draf untuk mengoreksi. Koreksi kategori menjadi aturan merchant (F-05). */
@Composable
fun EditScreen(vm: MainViewModel, nav: NavController, id: Long) {
    var original by remember { mutableStateOf<TransactionEntity?>(null) }
    LaunchedEffect(id) { original = vm.getTx(id) }
    val o = original ?: return

    var merchant by remember(o.id) { mutableStateOf(o.merchant) }
    var amount by remember(o.id) { mutableStateOf(o.amount.toString()) }
    var category by remember(o.id) { mutableStateOf(o.category) }
    var income by remember(o.id) { mutableStateOf(o.isIncome) }
    var note by remember(o.id) { mutableStateOf(o.note) }
    var picking by remember { mutableStateOf(false) }
    val doubtful = o.uncertainFields.split(",").filter { it.isNotBlank() }.toSet()

    fun edited() = o.copy(
        merchant = merchant.trim().ifBlank { o.merchant },
        amount = amount.filter { it.isDigit() }.toLongOrNull() ?: o.amount,
        category = if (income) Categories.PEMASUKAN.id else if (category == Categories.PEMASUKAN.id) Categories.LAINNYA.id else category,
        isIncome = income,
        note = note.trim(),
    )

    Column(Modifier.fillMaxSize()) {
        AppBar(
            if (o.status == Status.DRAFT) "Cek draf" else "Transaksi",
            subtitle = "${o.sourceApp ?: o.source.label} · ${Dates.dayTime(o.timestamp)}",
            leading = { IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", onClick = { nav.popBackStack() }) },
            actions = {
                IconBtn(Icons.Rounded.Delete, "Hapus", tint = Sk.Red, onClick = { vm.deleteTx(o); nav.popBackStack() })
            },
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (doubtful.isNotEmpty()) {
                Panel(Modifier.fillMaxWidth(), fill = Sk.AmberBg, edge = Sk.AmberBg, padding = 12.dp) {
                    Text("Perlu dicek", style = SkType.Label.copy(color = Sk.Amber))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Kolom yang belum yakin: ${doubtful.joinToString(", ")}. Periksa lalu simpan.",
                        style = MaterialTheme.typography.bodyMedium, color = Sk.Ink,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            SectionTitle("Rincian")
            OutlinedTextField(
                merchant, { merchant = it }, label = { Text("Merchant / keterangan") }, singleLine = true,
                colors = skFieldColors(), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                amount, { amount = it.filter { c -> c.isDigit() } }, label = { Text("Nominal (Rp)") }, singleLine = true,
                textStyle = SkType.AmountSmall.copy(fontSize = 20.sp),
                supportingText = {
                    val v = amount.toLongOrNull()
                    if (v != null) Text(Rupiah.format(v), style = SkType.Meta)
                },
                colors = skFieldColors(), shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Pemasukan", style = MaterialTheme.typography.titleSmall)
                        Text(if (income) "Uang masuk, tidak dihitung ke anggaran" else "Pengeluaran", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(income, { income = it }, colors = skSwitchColors())
                }
            }
            if (!income) {
                SectionTitle("Kategori")
                val c = Categories.byId(category)
                Panel(Modifier.fillMaxWidth(), padding = 12.dp, onClick = { picking = true }, onClickLabel = "Ganti kategori") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryMark(c.icon, c.color)
                        Spacer(Modifier.width(12.dp))
                        Text(c.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("Ganti", color = Sk.Pen, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                if (category != o.category) {
                    Text(
                        "Koreksi ini disimpan sebagai aturan: transaksi berikutnya dari \"${merchant.trim()}\" otomatis masuk ${c.label}.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            SectionTitle("Catatan")
            OutlinedTextField(
                note, { note = it }, placeholder = { Text("Opsional") },
                colors = skFieldColors(), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
            )
            if (!income) {
                Spacer(Modifier.height(14.dp))
                GhostButton(
                    if (o.items.isNotBlank()) "Split bill per menu" else "Bagi tagihan dengan teman",
                    onClick = {
                        // Perubahan di layar ini disimpan dulu supaya split memakai data terbaru.
                        val e = edited()
                        if (e != o) vm.saveEdit(o, e, confirm = o.status == Status.CONFIRMED)
                        nav.navigate(Routes.split(o.id))
                    },
                    color = Sk.Pen, icon = Icons.AutoMirrored.Rounded.CallSplit, modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        HorizontalDivider(color = Sk.Rule)
        Column(Modifier.background(Sk.Surface).padding(16.dp).navigationBarsPadding()) {
            BigButton(if (o.status == Status.DRAFT) "Benar, simpan" else "Simpan", onClick = {
                vm.saveEdit(o, edited(), confirm = true); nav.popBackStack()
            })
            if (o.status == Status.DRAFT) {
                Spacer(Modifier.height(8.dp))
                GhostButton("Simpan tanpa konfirmasi", onClick = { vm.saveEdit(o, edited(), confirm = false); nav.popBackStack() }, modifier = Modifier.fillMaxWidth())
            }
        }
    }

    if (picking) CategoryDialog(category, onDismiss = { picking = false }) { category = it }
}
