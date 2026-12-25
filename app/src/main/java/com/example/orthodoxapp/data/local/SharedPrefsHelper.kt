package com.example.orthodoxapp.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * Shared Preferences Helper
 * Stores authentication tokens and session identifiers in Keystore-backed EncryptedSharedPreferences,
 * while keeping non-sensitive UI preferences (e.g., dark mode) in standard preferences.
 */
class SharedPrefsHelper(context: Context) {

    private val appContext = context.applicationContext
    private val uiPrefs: SharedPreferences =
        appContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences by lazy {
        createEncryptedPrefsWithRecovery().also { encrypted ->
            migrateLegacyAuthData(encrypted)
        }
    }

    companion object {
        private const val LEGACY_PREFS_NAME = "OrthodoxAppPrefs"
        private const val SECURE_PREFS_NAME = "OrthodoxAppSecurePrefs"
        private const val KEY_AUTH_TOKEN = "AUTH_TOKEN"
        private const val KEY_USER_ID = "USER_ID"
        private const val KEY_ROLE_ID = "ROLE_ID"
        private const val KEY_SESSION_METADATA = "SESSION_METADATA_JSON"
        private const val KEY_IS_DARK_MODE = "IS_DARK_MODE"
        private const val KEY_LANGUAGE_CODE = "APP_LANGUAGE_CODE"
        private const val KEY_USE_LOCAL_SERVER = "USE_LOCAL_SERVER"
        private const val KEY_LOCAL_SERVER_URL = "LOCAL_SERVER_URL"
    }

    private fun createEncryptedPrefsWithRecovery(): SharedPreferences {
        return try {
            buildEncryptedPrefs()
        } catch (_: GeneralSecurityException) {
            appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
            buildEncryptedPrefs()
        } catch (_: IOException) {
            appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
            buildEncryptedPrefs()
        }
    }

    private fun buildEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun migrateLegacyAuthData(encrypted: SharedPreferences) {
        val legacyToken = uiPrefs.getString(KEY_AUTH_TOKEN, null)
        val legacyUserId = uiPrefs.getLong(KEY_USER_ID, -1L)
        val legacyRoleId = uiPrefs.getLong(KEY_ROLE_ID, -1L)

        if (legacyToken == null && legacyUserId == -1L && legacyRoleId == -1L) {
            return
        }

        val editor = encrypted.edit()
        if (legacyToken != null) editor.putString(KEY_AUTH_TOKEN, legacyToken)
        if (legacyUserId != -1L) editor.putLong(KEY_USER_ID, legacyUserId)
        if (legacyRoleId != -1L) editor.putLong(KEY_ROLE_ID, legacyRoleId)

        if (editor.commit()) {
            val verified = legacyToken == null || encrypted.getString(KEY_AUTH_TOKEN, null) == legacyToken
            if (verified) {
                uiPrefs.edit()
                    .remove(KEY_AUTH_TOKEN)
                    .remove(KEY_USER_ID)
                    .remove(KEY_ROLE_ID)
                    .apply()
            }
        }
    }

    fun saveAuthToken(token: String) {
        securePrefs.edit().putString(KEY_AUTH_TOKEN, token).apply()
    }

    fun getAuthToken(): String? = securePrefs.getString(KEY_AUTH_TOKEN, null)

    fun clearAuthToken() {
        securePrefs.edit().remove(KEY_AUTH_TOKEN).apply()
    }

    fun saveUserId(userId: Long) {
        securePrefs.edit().putLong(KEY_USER_ID, userId).apply()
    }

    fun getUserId(): Long = securePrefs.getLong(KEY_USER_ID, -1L)

    fun saveRoleId(roleId: Long) {
        securePrefs.edit().putLong(KEY_ROLE_ID, roleId).apply()
    }

    fun getRoleId(): Long = securePrefs.getLong(KEY_ROLE_ID, -1L)

    fun saveSessionMetadata(json: String) {
        securePrefs.edit().putString(KEY_SESSION_METADATA, json).apply()
    }

    fun getSessionMetadata(): String? = securePrefs.getString(KEY_SESSION_METADATA, null)

    fun saveDarkModePref(isDarkMode: Boolean) {
        uiPrefs.edit().putBoolean(KEY_IS_DARK_MODE, isDarkMode).apply()
    }

    fun isDarkMode(): Boolean = uiPrefs.getBoolean(KEY_IS_DARK_MODE, false)

    fun saveLanguageCode(languageCode: String) {
        uiPrefs.edit().putString(KEY_LANGUAGE_CODE, languageCode).apply()
    }

    fun getLanguageCode(): String = uiPrefs.getString(KEY_LANGUAGE_CODE, "EN") ?: "EN"

    fun setUseLocalServer(enabled: Boolean) {
        uiPrefs.edit().putBoolean(KEY_USE_LOCAL_SERVER, enabled).apply()
    }

    fun isUseLocalServer(): Boolean = uiPrefs.getBoolean(KEY_USE_LOCAL_SERVER, false)

    fun saveLocalServerUrl(url: String) {
        uiPrefs.edit().putString(KEY_LOCAL_SERVER_URL, url.trim()).apply()
    }

    fun getLocalServerUrl(): String = uiPrefs.getString(KEY_LOCAL_SERVER_URL, "") ?: ""

    fun clearAll() {
        securePrefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_ROLE_ID)
            .remove(KEY_SESSION_METADATA)
            .apply()

        uiPrefs.edit()
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_ROLE_ID)
            .remove(KEY_SESSION_METADATA)
            .apply()
    }
}
