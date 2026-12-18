package vn.jarvis.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("jarvis.v1", null) as? SecretKey) ?: KeyGenerator
            .getInstance(KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder("jarvis.v1", PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                    .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
    }
    fun seal(label: String, plain: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key)
        updateAAD(label.toByteArray())
        Base64.encodeToString(iv + doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }
    fun open(label: String, value: String): String = Cipher.getInstance("AES/GCM/NoPadding").run {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        updateAAD(label.toByteArray())
        doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }
    fun get(name: String) = prefs.getString(name, null)?.let { open(name, it) }.orEmpty()
    fun put(name: String, value: String) {
        prefs.edit().putString(name, if (value.isEmpty()) null else seal(name, value)).apply()
    }
}
