package id.struku.app.domain

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Warna kategori: warna bumi yang tetap terbaca (kontras >= 4,5:1) di atas gading. */
data class Category(val id: String, val label: String, val color: Color, val icon: ImageVector)

object Categories {
    val MAKAN = Category("makan", "Makan & minum", Color(0xFF9A4F24), Icons.Rounded.Restaurant)
    val BELANJA = Category("belanja", "Belanja harian", Color(0xFF2F4A8A), Icons.Rounded.ShoppingBasket)
    val TRANSPORT = Category("transport", "Transportasi", Color(0xFF1F6E6A), Icons.Rounded.DirectionsCar)
    val TAGIHAN = Category("tagihan", "Tagihan & langganan", Color(0xFF8A5A00), Icons.Rounded.Receipt)
    val HIBURAN = Category("hiburan", "Hiburan", Color(0xFF9C3B5A), Icons.Rounded.Movie)
    val KESEHATAN = Category("kesehatan", "Kesehatan", Color(0xFF5C6E1E), Icons.Rounded.LocalHospital)
    val PENDIDIKAN = Category("pendidikan", "Pendidikan", Color(0xFF5B4B94), Icons.Rounded.School)
    val LAINNYA = Category("lainnya", "Lainnya", Color(0xFF6A6458), Icons.Rounded.Category)
    val PEMASUKAN = Category("pemasukan", "Pemasukan", Color(0xFF2F6B47), Icons.Rounded.Payments)

    val expense = listOf(MAKAN, BELANJA, TRANSPORT, TAGIHAN, HIBURAN, KESEHATAN, PENDIDIKAN, LAINNYA)
    val all = expense + PEMASUKAN

    fun byId(id: String): Category = all.firstOrNull { it.id == id } ?: LAINNYA
}
