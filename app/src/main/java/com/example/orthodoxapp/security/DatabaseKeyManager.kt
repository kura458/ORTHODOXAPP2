package com.example.orthodoxapp.security

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/**
 * Manages the SQLCipher passphrase for Room using Android Keystore-backed EncryptedSharedPreferences.
 * Never hardcodes or logs the database encryption key.
 */
object DatabaseKeyManager {
    private const val PREFS_NAME = "tewahedo_db_key_prefs"
    private const val KEY_DB_PASSPHRASE = "sqlcipher_passphrase_v1"

    fun getOrCreatePassphrase(context: Context): ByteArray {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        val prefs = EncryptedSharedPreferences.create(
            appContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        val existing = prefs.getString(KEY_DB_PASSPHRASE, null)
        if (!existing.isNullOrBlank()) {
            return Base64.decode(existing, Base64.NO_WRAP)
        }

        val randomKey = ByteArray(32)
        SecureRandom().nextBytes(randomKey)
        prefs.edit()
            .putString(KEY_DB_PASSPHRASE, Base64.encodeToString(randomKey, Base64.NO_WRAP))
            .apply()
        return randomKey
    }
}
