package id.struku.app.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Enkripsi file backup dengan kata sandi pengguna: PBKDF2-HMAC-SHA256 (210.000 iterasi) lalu AES-256-GCM.
 * Format: "STRUKU1" | salt 16 byte | iv 12 byte | ciphertext+tag.
 * Kata sandi tidak disimpan di mana pun; tanpa kata sandi file tidak bisa dibuka, termasuk oleh StruKu.
 */
object BackupCrypto {
    private val MAGIC = "STRUKU1".toByteArray()
    private const val ITER = 210_000

    class WrongPasswordException : Exception("Kata sandi salah atau file rusak")
    class NotABackupException : Exception("Ini bukan file backup StruKu")

    fun encrypt(plain: ByteArray, password: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        val ct = c.doFinal(plain)
        return ByteBuffer.allocate(MAGIC.size + salt.size + iv.size + ct.size)
            .put(MAGIC).put(salt).put(iv).put(ct).array()
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (data.size < MAGIC.size + 28 || !data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackupException()
        val buf = ByteBuffer.wrap(data, MAGIC.size, data.size - MAGIC.size)
        val salt = ByteArray(16).also { buf.get(it) }
        val iv = ByteArray(12).also { buf.get(it) }
        val ct = ByteArray(buf.remaining()).also { buf.get(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        return try { c.doFinal(ct) } catch (e: AEADBadTagException) { throw WrongPasswordException() }
    }

    private fun key(password: CharArray, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = f.generateSecret(PBEKeySpec(password, salt, ITER, 256)).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
