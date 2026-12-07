package id.struku.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE status = 'DRAFT' ORDER BY timestamp DESC")
    fun observeDrafts(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'CONFIRMED' AND timestamp BETWEEN :from AND :to ORDER BY timestamp DESC")
    fun observeConfirmedBetween(from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'CONFIRMED' AND timestamp BETWEEN :from AND :to ORDER BY timestamp DESC")
    suspend fun confirmedBetween(from: Long, to: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE status = 'CONFIRMED' ORDER BY timestamp DESC")
    fun observeConfirmed(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'CONFIRMED' AND timestamp >= :from ORDER BY timestamp DESC")
    suspend fun confirmedSince(from: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun all(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun byId(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    /** Kandidat duplikat: nominal sama, bukan pemasukan, dalam jendela waktu tertentu. */
    @Query(
        "SELECT * FROM transactions WHERE amount = :amount AND isIncome = 0 " +
            "AND timestamp BETWEEN :from AND :to AND id != :excludeId ORDER BY ABS(timestamp - :around) LIMIT 1"
    )
    suspend fun findSameAmountNear(amount: Long, from: Long, to: Long, around: Long, excludeId: Long): TransactionEntity?

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Insert
    suspend fun insertAll(list: List<TransactionEntity>)

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE transactions SET duplicateOfId = NULL WHERE duplicateOfId = :id")
    suspend fun clearDuplicateLinksTo(id: Long)

    @Query("UPDATE transactions SET category = :category WHERE status = 'DRAFT' AND LOWER(merchant) = LOWER(:merchant)")
    suspend fun applyCategoryToDrafts(merchant: String, category: String)

    @Query("UPDATE transactions SET status = 'CONFIRMED' WHERE status = 'DRAFT' AND confidence >= :minConfidence AND duplicateOfId IS NULL")
    suspend fun autoConfirm(minConfidence: Float): Int

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun all(): List<BudgetEntity>

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE category = :category")
    suspend fun delete(category: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules WHERE merchantKey = :key")
    suspend fun find(key: String): MerchantRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(rule: MerchantRuleEntity)

    @Query("SELECT COUNT(*) FROM merchant_rules")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM merchant_rules")
    suspend fun all(): List<MerchantRuleEntity>

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}
