package com.edayaz.tv

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local parental-control credential store.
 * PIN and recovery answer are stored as salted PBKDF2 hashes, never as clear text.
 */
internal object TvProtectionStore {
    private const val PREFS = "edayaz-tv-protection"
    private const val ITERATIONS = 160_000
    private const val KEY_LENGTH = 256

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun derive(value: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun saveHash(context: Context, prefix: String, value: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(value, salt)
        prefs(context).edit()
            .putString("${prefix}_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("${prefix}_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    private fun verifyHash(context: Context, prefix: String, value: String): Boolean {
        val p = prefs(context)
        val salt = p.getString("${prefix}_salt", null) ?: return false
        val expected = p.getString("${prefix}_hash", null) ?: return false
        return runCatching {
            MessageDigest.isEqual(
                Base64.decode(expected, Base64.NO_WRAP),
                derive(value, Base64.decode(salt, Base64.NO_WRAP))
            )
        }.getOrDefault(false)
    }

    fun hasPin(context: Context) = prefs(context).contains("pin_hash")
    fun setPin(context: Context, pin: String) {
        require(pin.matches(Regex("[0-9]{4}"))) { "PIN dört rakam olmalı." }
        saveHash(context, "pin", pin)
    }
    fun verifyPin(context: Context, pin: String) = verifyHash(context, "pin", pin)

    fun setRecovery(context: Context, question: String, answer: String) {
        require(question.trim().length >= 5 && answer.trim().length >= 2)
        prefs(context).edit().putString("recovery_question", question.trim()).apply()
        saveHash(context, "recovery", answer.trim().lowercase(java.util.Locale("tr", "TR")))
    }
    fun recoveryQuestion(context: Context) = prefs(context).getString("recovery_question", null)
    fun verifyRecovery(context: Context, answer: String) =
        verifyHash(context, "recovery", answer.trim().lowercase(java.util.Locale.ROOT))

    fun lockedUrls(context: Context): Set<String> =
        prefs(context).getStringSet("locked_channel_urls", emptySet())?.toSet() ?: emptySet()

    fun saveLockedUrls(context: Context, urls: Set<String>) {
        prefs(context).edit().putStringSet("locked_channel_urls", urls.toSet()).apply()
    }
}
