package id.struku.app.data

import androidx.room.withTransaction
import id.struku.app.domain.Categories
import id.struku.app.domain.Categorizer
import id.struku.app.domain.Dates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class Repository(private val db: AppDatabase) {
    private val tx = db.transactions()
    private val rules = db.rules()

    val drafts: Flow<List<TransactionEntity>> = tx.observeDrafts()
    val budgets: Flow<List<BudgetEntity>> = db.budgets().observeAll()
    val ruleCount: Flow<Int> = rules.observeCount()
    val confirmed: Flow<List<TransactionEntity>> = tx.observeConfirmed()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun confirmedInMonth(offset: Int = 0): Flow<List<TransactionEntity>> =
        flowOf(Dates.monthRange(System.currentTimeMillis(), offset)).flatMapLatest {
            tx.observeConfirmedBetween(it.first, it.last)
        }

    suspend fun confirmedInMonthOnce(offset: Int): List<TransactionEntity> {
        val r = Dates.monthRange(System.currentTimeMillis(), offset)
        return tx.confirmedBetween(r.first, r.last)
    }

    fun observe(id: Long): Flow<TransactionEntity?> = tx.observeById(id)
    suspend fun get(id: Long): TransactionEntity? = tx.byId(id)
    suspend fun all(): List<TransactionEntity> = tx.all()
    suspend fun confirmedSince(from: Long): List<TransactionEntity> = tx.confirmedSince(from)
    suspend fun budgetsOnce(): List<BudgetEntity> = db.budgets().all()

    /** Kategori: aturan merchant dulu, lalu kata kunci. Mengembalikan (id kategori, dari aturan?). */
    suspend fun categorize(merchant: String, hint: String = ""): Pair<String, Boolean> {
        rules.find(Categorizer.merchantKey(merchant))?.let { return it.category to true }
        val (cat, _) = Categorizer.guess("$merchant $hint")
        return cat.id to false
    }

    suspend fun findDuplicate(amount: Long, timestamp: Long, excludeId: Long = -1): TransactionEntity? =
        tx.findSameAmountNear(amount, timestamp - DUP_WINDOW, timestamp + DUP_WINDOW, timestamp, excludeId)

    /**
     * Menyimpan draf baru dan menandai kemungkinan duplikat (F-06): nominal sama, selisih < 15 menit.
     */
    suspend fun addDraft(draft: TransactionEntity, autoConfirmHigh: Boolean = false): Long {
        val dup = if (!draft.isIncome) findDuplicate(draft.amount, draft.timestamp) else null
        val status = if (autoConfirmHigh && dup == null && draft.confidence >= 0.95f) Status.CONFIRMED else draft.status
        return tx.insert(draft.copy(duplicateOfId = dup?.id, status = status))
    }

    suspend fun addConfirmed(t: TransactionEntity): Long = tx.insert(t.copy(status = Status.CONFIRMED))

    /** Konfirmasi draf. Bila kategori diubah pengguna, simpan sebagai aturan merchant. */
    suspend fun confirm(t: TransactionEntity, learnFrom: TransactionEntity? = null) {
        tx.update(t.copy(status = Status.CONFIRMED, duplicateOfId = null))
        if (learnFrom != null && learnFrom.category != t.category && !t.isIncome) learn(t.merchant, t.category)
    }

    suspend fun update(t: TransactionEntity) = tx.update(t)

    /** Mengembalikan transaksi yang baru dihapus (tombol Urungkan). */
    suspend fun restore(t: TransactionEntity) { tx.insert(t) }

    suspend fun learn(merchant: String, category: String) {
        rules.put(MerchantRuleEntity(Categorizer.merchantKey(merchant), category))
        tx.applyCategoryToDrafts(merchant, category)
    }

    /** Gabung duplikat: pertahankan transaksi lama, ambil info yang lebih lengkap dari draf baru. */
    suspend fun mergeDuplicate(draft: TransactionEntity) {
        val original = draft.duplicateOfId?.let { tx.byId(it) } ?: return
        val richer = if (draft.source == Source.STRUK || draft.source == Source.SCREENSHOT) draft else original
        tx.update(
            original.copy(
                merchant = richer.merchant,
                category = richer.category,
                itemCount = maxOf(original.itemCount, draft.itemCount),
                paymentMethod = original.paymentMethod ?: draft.paymentMethod,
                note = listOf(original.note, "Digabung dengan ${draft.source.label}").filter { it.isNotBlank() }.joinToString(" · "),
            )
        )
        tx.delete(draft.id)
    }

    suspend fun splitDuplicate(draft: TransactionEntity) = tx.update(draft.copy(duplicateOfId = null))

    suspend fun delete(id: Long) {
        tx.clearDuplicateLinksTo(id)
        tx.delete(id)
    }

    suspend fun setBudget(category: String, limit: Long) {
        if (limit <= 0) db.budgets().delete(category) else db.budgets().upsert(BudgetEntity(category, limit))
    }

    suspend fun wipeAll() {
        tx.deleteAll(); db.budgets().deleteAll(); rules.deleteAll()
    }

    /** Isi backup terenkripsi (F-09). */
    suspend fun backupSnapshot(userName: String): BackupFile = BackupFile(
        createdAt = System.currentTimeMillis(),
        userName = userName,
        transactions = tx.all().map { with(BackupCodec) { it.toDto() } },
        budgets = db.budgets().all().map { BudgetDto(it.category, it.limitAmount) },
        rules = rules.all().map { RuleDto(it.merchantKey, it.category, it.updatedAt) },
    )

    /** Pulihkan backup: data di HP ini diganti isi backup. */
    suspend fun restore(b: BackupFile) {
        db.withTransaction {
            tx.deleteAll(); db.budgets().deleteAll(); rules.deleteAll()
            tx.insertAll(b.transactions.map { with(BackupCodec) { it.toEntity() } })
            b.budgets.forEach { db.budgets().upsert(BudgetEntity(it.category, it.limitAmount)) }
            b.rules.forEach { rules.put(MerchantRuleEntity(it.merchantKey, it.category, it.updatedAt)) }
        }
    }

    /** Ekspor CSV (F-09). */
    suspend fun exportCsv(): String {
        val sb = StringBuilder("tanggal,jenis,merchant,kategori,nominal,sumber,status,metode,catatan\n")
        for (t in tx.all()) {
            fun q(s: String?) = "\"" + (s ?: "").replace("\"", "\"\"") + "\""
            sb.append(Dates.csv(t.timestamp)).append(',')
                .append(if (t.isIncome) "pemasukan" else "pengeluaran").append(',')
                .append(q(t.merchant)).append(',')
                .append(q(Categories.byId(t.category).label)).append(',')
                .append(t.amount).append(',')
                .append(t.source.label).append(',')
                .append(if (t.status == Status.CONFIRMED) "terkonfirmasi" else "draf").append(',')
                .append(q(t.paymentMethod)).append(',')
                .append(q(t.note)).append('\n')
        }
        return sb.toString()
    }

    companion object {
        const val DUP_WINDOW = 15 * 60 * 1000L
    }
}
