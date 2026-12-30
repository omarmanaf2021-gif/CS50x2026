package com.waraqati.app

import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The welcome pages and the four-digit code. The code is never stored, only a salted hash of it. */
class Lock(private val prefs: SharedPreferences) {
    var welcomed by mutableStateOf(prefs.getBoolean("welcomed", false)); private set
    var hasPin by mutableStateOf(prefs.contains(HASH)); private set
    /** True once the exams may be shown in this run of the app. */
    var opened by mutableStateOf(welcomed && !hasPin); private set
    /** Covers an app that was open before. */
    var covered by mutableStateOf(false); private set
    private var leftAt = 0L; private var errand = false

    fun finishWelcome() { prefs.edit().putBoolean("welcomed", true).apply(); welcomed = true; opened = true }
    fun open() { opened = true; covered = false }

    suspend fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }; val h = hash(pin, salt)
        prefs.edit().putString(SALT, b64(salt)).putString(HASH, b64(h)).remove(MISSES).remove(UNTIL).apply(); hasPin = true
    }
    fun removePin() { prefs.edit().remove(SALT).remove(HASH).remove(MISSES).remove(UNTIL).apply(); hasPin = false; covered = false }

    /** Milliseconds until another try is allowed. */
    fun wait(): Long = (prefs.getLong(UNTIL, 0) - System.currentTimeMillis()).coerceIn(0, penalty(prefs.getInt(MISSES, 0)))

    suspend fun check(pin: String): Boolean {
        if (wait() > 0) return false
        val salt = Base64.decode(prefs.getString(SALT, "")!!, Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(hash(pin, salt), Base64.decode(prefs.getString(HASH, "")!!, Base64.NO_WRAP))
        if (ok) prefs.edit().remove(MISSES).remove(UNTIL).apply()
        else { val n = prefs.getInt(MISSES, 0) + 1; prefs.edit().putInt(MISSES, n).putLong(UNTIL, System.currentTimeMillis() + penalty(n)).commit() }
        return ok
    }
    /** From the fifth miss on: 30 s, 1 min, 2 min ... up to 15 min. */
    private fun penalty(misses: Int) = if (misses < 5) 0L else (30_000L shl (misses - 5).coerceAtMost(5)).coerceAtMost(900_000L)

    /** The camera or a file picker was opened from here: coming back soon should not ask for the code. */
    fun errand() { errand = true }
    fun left() { leftAt = SystemClock.elapsedRealtime() }
    fun returned() {
        if (leftAt == 0L) return
        val away = SystemClock.elapsedRealtime() - leftAt; val allowed = if (errand) 300_000L else 30_000L; errand = false; leftAt = 0
        if (hasPin && opened && away > allowed) covered = true
    }

    private suspend fun hash(pin: String, salt: ByteArray): ByteArray = withContext(Dispatchers.Default) {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded
    }
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private companion object { const val HASH = "h"; const val SALT = "s"; const val MISSES = "n"; const val UNTIL = "u" }
}
