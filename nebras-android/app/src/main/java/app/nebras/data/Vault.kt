package app.nebras.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.nebras.BuildConfig
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/** Encrypts small secrets with an AES key that never leaves the Android Keystore. */
private object Sealer {
    private const val ALIAS = "nebras.vault"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    fun seal(plain: ByteArray): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain), Base64.NO_WRAP)
    }

    fun open(sealed: String): ByteArray? = runCatching {
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        c.doFinal(raw, 12, raw.size - 12)
    }.getOrNull()
}

sealed interface PinCheck {
    data object Ok : PinCheck
    data class Wrong(val triesLeft: Int) : PinCheck
    data class Locked(val seconds: Int) : PinCheck
}

/** Holds the API key override, the PIN digest and preferences. The key has no getter used by any screen. */
class Vault(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("vault", Context.MODE_PRIVATE)

    // --- API key ---
    val usesCustomKey get() = prefs.contains("key")
    val hasKey get() = usesCustomKey || BuildConfig.SEED_A.isNotEmpty()

    internal fun apiKey(): String? {
        prefs.getString("key", null)?.let { s -> Sealer.open(s)?.let { return String(it) } }
        val a = Base64.decode(BuildConfig.SEED_A, Base64.NO_WRAP)
        val b = Base64.decode(BuildConfig.SEED_B, Base64.NO_WRAP)
        return if (a.isEmpty()) null else String(ByteArray(a.size) { (a[it].toInt() xor b[it].toInt()).toByte() })
    }

    fun replaceKey(value: String) = prefs.edit().putString("key", Sealer.seal(value.trim().toByteArray())).apply()
    fun restoreBuiltInKey() = prefs.edit().remove("key").apply()

    // --- PIN ---
    val hasPin get() = prefs.contains("pin")

    private fun digest(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString("pin", Sealer.seal(salt + digest(pin, salt)))
            .remove("fails").remove("until").commit()
    }

    fun lockedSeconds(): Int =
        ((prefs.getLong("until", 0) - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)

    fun checkPin(pin: String): PinCheck {
        lockedSeconds().let { if (it > 0) return PinCheck.Locked(it) }
        val raw = prefs.getString("pin", null)?.let(Sealer::open)
        if (raw != null && MessageDigest.isEqual(raw.copyOfRange(16, raw.size), digest(pin, raw.copyOf(16)))) {
            prefs.edit().remove("fails").remove("until").apply()
            return PinCheck.Ok
        }
        val fails = prefs.getInt("fails", 0) + 1
        val wait = lockSecondsAfter(fails)
        // commit(): the count must survive the app being killed right after a wrong try.
        prefs.edit().putInt("fails", fails).apply {
            if (wait > 0) putLong("until", System.currentTimeMillis() + wait * 1000L)
        }.commit()
        return if (wait > 0) PinCheck.Locked(wait) else PinCheck.Wrong(FREE_TRIES - fails)
    }

    // --- Preferences ---
    var model: String
        get() = prefs.getString("model", null) ?: "claude-opus-5-6"
        set(v) = prefs.edit().putString("model", v).apply()
    var depth: Depth
        get() = Depth.entries.getOrElse(prefs.getInt("depth", Depth.Careful.ordinal)) { Depth.Careful }
        set(v) = prefs.edit().putInt("depth", v.ordinal).apply()
    var web: Boolean
        get() = prefs.getBoolean("web", true)
        set(v) = prefs.edit().putBoolean("web", v).apply()
    var lastWorlds: List<Int>
        get() = prefs.getString("worlds", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        set(v) = prefs.edit().putString("worlds", v.joinToString(",")).apply()

    /** Removes the PIN and its counters; the owner's key and model stay. */
    fun forgetPin() = prefs.edit().remove("pin").remove("fails").remove("until").commit()

    companion object {
        const val FREE_TRIES = 5
        /** 5 wrong tries lock for 30 s, and each further one doubles that up to an hour. */
        fun lockSecondsAfter(fails: Int): Int =
            if (fails < FREE_TRIES) 0 else (30L shl (fails - FREE_TRIES).coerceAtMost(7)).coerceAtMost(3600).toInt()
    }
}

enum class Depth(val label: String, val hint: String) {
    Quick("سريع", "ردود فورية للأسئلة البسيطة"),
    Balanced("متوازن", "تفكير معتدل وتكلفة أقل"),
    Careful("متأنٍّ", "تفكير أعمق قبل كل إجابة"),
}
