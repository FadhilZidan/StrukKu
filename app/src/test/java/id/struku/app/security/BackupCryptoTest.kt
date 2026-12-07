package id.struku.app.security

import id.struku.app.data.BackupCodec
import id.struku.app.data.BackupCodec.toDto
import id.struku.app.data.BackupCodec.toEntity
import id.struku.app.data.BackupFile
import id.struku.app.data.BudgetDto
import id.struku.app.data.RuleDto
import id.struku.app.data.Source
import id.struku.app.data.Status
import id.struku.app.data.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BackupCryptoTest {
    private val tx = TransactionEntity(
        id = 7, amount = 87_400, merchant = "Indomaret", category = "belanja", timestamp = 1_800_000_000_000,
        source = Source.STRUK, status = Status.CONFIRMED, confidence = .97f, paymentMethod = "QRIS", itemCount = 6,
    )
    private val file = BackupFile(
        createdAt = 1, userName = "Rina", transactions = listOf(tx.toDto()),
        budgets = listOf(BudgetDto("makan", 1_500_000)), rules = listOf(RuleDto("indomaret", "belanja", 2)),
    )

    @Test fun roundTrip() {
        val enc = BackupCrypto.encrypt(BackupCodec.encode(file), "rahasia123".toCharArray())
        assertNotEquals(-1, enc.indexOf(0)) // sekadar memastikan berisi biner
        val back = BackupCodec.decode(BackupCrypto.decrypt(enc, "rahasia123".toCharArray()))
        assertEquals(file, back)
        assertEquals(tx.copy(id = 0), back.transactions.single().toEntity())
    }

    @Test(expected = BackupCrypto.WrongPasswordException::class)
    fun wrongPassword() {
        val enc = BackupCrypto.encrypt(BackupCodec.encode(file), "rahasia123".toCharArray())
        BackupCrypto.decrypt(enc, "salah".toCharArray())
    }

    @Test(expected = BackupCrypto.NotABackupException::class)
    fun notABackup() {
        BackupCrypto.decrypt("halo dunia, ini bukan backup".toByteArray(), "x".toCharArray())
    }

    private fun ByteArray.indexOf(b: Byte) = indices.firstOrNull { this[it] == b } ?: 0
}
