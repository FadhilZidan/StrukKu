package id.struku.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Isi file backup (sebelum dienkripsi). Dipisah dari entity Room supaya format file stabil. */
@Serializable
data class BackupFile(
    val format: Int = 1,
    val createdAt: Long,
    val userName: String = "",
    val transactions: List<TxDto>,
    val budgets: List<BudgetDto>,
    val rules: List<RuleDto>,
)

@Serializable
data class TxDto(
    val amount: Long,
    val isIncome: Boolean,
    val merchant: String,
    val category: String,
    val timestamp: Long,
    val source: String,
    val status: String,
    val confidence: Float,
    val note: String = "",
    val paymentMethod: String? = null,
    val sourceApp: String? = null,
    val itemCount: Int = 0,
    val items: String = "",
)

@Serializable data class BudgetDto(val category: String, val limitAmount: Long)
@Serializable data class RuleDto(val merchantKey: String, val category: String, val updatedAt: Long)

object BackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(b: BackupFile): ByteArray = json.encodeToString(BackupFile.serializer(), b).toByteArray()
    fun decode(bytes: ByteArray): BackupFile = json.decodeFromString(BackupFile.serializer(), bytes.decodeToString())

    fun TransactionEntity.toDto() = TxDto(
        amount, isIncome, merchant, category, timestamp, source.name, status.name, confidence,
        note, paymentMethod, sourceApp, itemCount, items,
    )

    /** Duplikat yang belum diputuskan ikut dipulihkan sebagai draf biasa. */
    fun TxDto.toEntity() = TransactionEntity(
        amount = amount, isIncome = isIncome, merchant = merchant, category = category, timestamp = timestamp,
        source = runCatching { Source.valueOf(source) }.getOrDefault(Source.MANUAL),
        status = runCatching { Status.valueOf(status) }.getOrDefault(Status.DRAFT),
        confidence = confidence, note = note, paymentMethod = paymentMethod, sourceApp = sourceApp, itemCount = itemCount, items = items,
    )
}
