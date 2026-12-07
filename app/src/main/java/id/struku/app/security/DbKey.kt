package id.struku.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Passphrase acak 32 byte untuk SQLCipher (F-09). Passphrase disimpan terbungkus (AES-GCM)
 * oleh kunci yang hanya ada di Android Keystore, jadi tidak pernah tersimpan dalam bentuk polos.
 */
object DbKey {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "struku_db_wrap_key"
    private const val PREFS = "struku_db_key"
    private const val K_WRAPPED = "wrapped"
    private const val K_IV = "iv"

    fun passphrase(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = wrapKey()
        val wrapped = prefs.getString(K_WRAPPED, null)
        val iv = prefs.getString(K_IV, null)
        if (wrapped != null && iv != null) {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.getDecoder().decode(iv)))
            return c.doFinal(Base64.getDecoder().decode(wrapped))
        }
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val enc = c.doFinal(raw)
        prefs.edit()
            .putString(K_WRAPPED, Base64.getEncoder().encodeToString(enc))
            .putString(K_IV, Base64.getEncoder().encodeToString(c.iv))
            .commit()
        return raw
    }

    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }
}
