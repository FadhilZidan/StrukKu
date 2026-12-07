package id.struku.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Penyimpanan rahasia kecil (misalnya kata sandi backup otomatis), dibungkus AES-GCM
 * dengan kunci di Android Keystore. Tidak pernah tersimpan polos dan tidak ikut backup.
 */
object SecretStore {
    private const val ALIAS = "struku_secret_key"
    private const val PREFS = "struku_secrets"

    fun put(context: Context, name: String, value: String?) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (value == null) { p.remove(name).remove("$name.iv").apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val enc = c.doFinal(value.toByteArray())
        p.putString(name, Base64.getEncoder().encodeToString(enc))
            .putString("$name.iv", Base64.getEncoder().encodeToString(c.iv))
            .apply()
    }

    fun get(context: Context, name: String): String? = runCatching {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val enc = p.getString(name, null) ?: return null
        val iv = p.getString("$name.iv", null) ?: return null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.getDecoder().decode(iv)))
        String(c.doFinal(Base64.getDecoder().decode(enc)))
    }.getOrNull()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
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
