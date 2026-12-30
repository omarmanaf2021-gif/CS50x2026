package com.waraqati.app.online

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.waraqati.app.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Holds the key of the online service. No screen, log or error message ever contains it.
 * A key saved from the hidden admin page is encrypted with a hardware-backed key that cannot leave this phone;
 * otherwise the key that was baked in at build time (if any) is used.
 */
class KeyVault(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    val available get() = saved || BuildConfig.K1.isNotEmpty()
    val saved get() = prefs.contains(NAME)

    fun key(): String? = stored() ?: builtIn()

    fun save(value: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val data = c.iv + c.doFinal(value.trim().toByteArray())
        prefs.edit().putString(NAME, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
    }

    fun clear() = prefs.edit().remove(NAME).apply()

    private fun stored(): String? = prefs.getString(NAME, null)?.let {
        runCatching {
            val data = Base64.decode(it, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data, 0, 12)) }
            String(c.doFinal(data, 12, data.size - 12))
        }.getOrNull()
    }

    private fun builtIn(): String? {
        if (BuildConfig.K1.isEmpty()) return null
        val a = Base64.decode(BuildConfig.K1, Base64.NO_WRAP); val b = Base64.decode(BuildConfig.K2, Base64.NO_WRAP)
        return String(ByteArray(a.size) { (a[it].toInt() xor b[it].toInt()).toByte() })
    }

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private companion object { const val NAME = "c"; const val ALIAS = "waraqati" }
}
