package id.struku.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dari jalur mana sebuah transaksi masuk. */
enum class Source(val label: String, val short: String) {
    NOTIF("Notifikasi", "NT"),
    STRUK("Struk", "ST"),
    SCREENSHOT("Screenshot", "SS"),
    KETIK("Ketik", "KT"),
    MANUAL("Manual", "MN"),
}

enum class Status { DRAFT, CONFIRMED }

@Entity(
    tableName = "transactions",
    indices = [Index("timestamp"), Index("status")]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Nominal dalam rupiah penuh, selalu positif. */
    val amount: Long,
    val isIncome: Boolean = false,
    val merchant: String,
    val category: String,
    val timestamp: Long,
    val source: Source,
    val status: Status = Status.DRAFT,
    /** Keyakinan ekstraksi 0..1. Chip hijau > 0,95, abu 0,8..0,95, kuning < 0,8. */
    val confidence: Float = 1f,
    val note: String = "",
    val paymentMethod: String? = null,
    /** Nama aplikasi sumber notifikasi, misalnya "GoPay". */
    val sourceApp: String? = null,
    val itemCount: Int = 0,
    /** Kolom yang meragukan, dipisah koma: merchant,tanggal,total,item. */
    val uncertainFields: String = "",
    /** Bila tidak null, transaksi ini kemungkinan duplikat dari transaksi dengan id tersebut. */
    val duplicateOfId: Long? = null,
    /** Rincian item struk untuk split bill per item, JSON dari [id.struku.app.domain.ItemSplit.encode]. Kosong bila tidak ada. */
    @ColumnInfo(defaultValue = "") val items: String = "",
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val category: String,
    val limitAmount: Long,
)

/** Aturan merchant hasil belajar dari koreksi pengguna (F-05). */
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val merchantKey: String,
    val category: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
