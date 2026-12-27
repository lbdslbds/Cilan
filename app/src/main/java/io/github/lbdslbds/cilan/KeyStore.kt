package io.github.lbdslbds.cilan

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The access key never enters saved instance state, a URL, or the build. */
class Access(context: Context) {
    private val prefs = context.getSharedPreferences("collins", Context.MODE_PRIVATE)
    private val alias = "cilan.collins.aes"
    private val algorithm = "AES/GCM/NoPadding"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun generate(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return generator.generateKey()
    }
    val code get() = prefs.getString("dictionary", null)
    fun select(code: String) { prefs.edit().putString("dictionary", code).apply() }

    fun save(key: String, code: String) {
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.ENCRYPT_MODE, store().getKey(alias, null) as? SecretKey ?: generate())
        val payload = cipher.iv + cipher.doFinal(key.toByteArray())
        check(cipher.iv.size == 12)
        check(prefs.edit().putString("payload", Base64.encodeToString(payload, Base64.NO_WRAP))
            .putString("dictionary", code).commit())
    }

    fun read(): String {
        val bytes = Base64.decode(checkNotNull(prefs.getString("payload", null)), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(algorithm)
        cipher.init(Cipher.DECRYPT_MODE, store().getKey(alias, null), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    fun forget() {
        check(prefs.edit().clear().commit())
        store().deleteEntry(alias)
    }
}
