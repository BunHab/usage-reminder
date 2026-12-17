package com.vizzy.usagereminder.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the OAuth credential blob encrypted with an AES/GCM key that never leaves the
 * Android Keystore. The encrypted blob lives in private SharedPreferences.
 */
class AuthStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun load(): StoredCredential? = synchronized(lock) {
        val blob = prefs.getString(KEY_BLOB, null) ?: return null
        try {
            val bytes = Base64.decode(blob, Base64.NO_WRAP)
            if (bytes.size <= IV_LENGTH) return null
            val iv = bytes.copyOfRange(0, IV_LENGTH)
            val ciphertext = bytes.copyOfRange(IV_LENGTH, bytes.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            credentialFromJson(JSONObject(String(plain, Charsets.UTF_8)))
        } catch (_: Exception) {
            // Key was invalidated or data is corrupt: drop it so the user can sign in again.
            prefs.edit().remove(KEY_BLOB).apply()
            null
        }
    }

    fun save(credential: StoredCredential) = synchronized(lock) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val plaintext = credentialToJson(credential).toString().toByteArray(Charsets.UTF_8)
        val ciphertext = cipher.doFinal(plaintext)
        val combined = cipher.iv + ciphertext
        prefs.edit()
            .putString(KEY_BLOB, Base64.encodeToString(combined, Base64.NO_WRAP))
            .apply()
    }

    fun clear() = synchronized(lock) {
        prefs.edit().remove(KEY_BLOB).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun credentialToJson(c: StoredCredential): JSONObject = JSONObject().apply {
        put("accessToken", c.accessToken)
        put("refreshToken", c.refreshToken)
        put("expiresAtMs", c.expiresAtMs)
        c.accountId?.let { put("accountId", it) }
        c.email?.let { put("email", it) }
        c.planType?.let { put("planType", it) }
    }

    private fun credentialFromJson(json: JSONObject): StoredCredential? {
        val access = json.optStringOrNull("accessToken") ?: return null
        val refresh = json.optStringOrNull("refreshToken") ?: return null
        if (!json.has("expiresAtMs")) return null
        return StoredCredential(
            accessToken = access,
            refreshToken = refresh,
            expiresAtMs = json.longOrNull("expiresAtMs") ?: return null,
            accountId = json.optStringOrNull("accountId"),
            email = json.optStringOrNull("email"),
            planType = json.optStringOrNull("planType"),
        )
    }

    private companion object {
        const val PREFS_NAME = "auth_state"
        const val KEY_BLOB = "credential_blob"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "usage_reminder_auth_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
    }
}
