package com.bondhu.agent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.bondhu.agent.data.provider.ProviderId

/**
 * API keys live in EncryptedSharedPreferences, backed by a key in the Android Keystore.
 * Keys are never written to logs and never shipped inside the APK.
 */
class SecureKeyStore(context: Context) {

    var initError: String? = null
        private set

    private val prefs: SharedPreferences? = try {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "bondhu_secure_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        initError = e.message ?: e.javaClass.simpleName
        null
    }

    fun key(provider: ProviderId): String = try {
        prefs?.getString(provider.id, "") ?: ""
    } catch (e: Exception) {
        initError = e.message ?: e.javaClass.simpleName
        ""
    }

    fun hasKey(provider: ProviderId): Boolean = key(provider).isNotBlank()

    fun setKey(provider: ProviderId, value: String): Boolean {
        val store = prefs ?: return false
        return try {
            store.edit().putString(provider.id, value.trim()).apply()
            true
        } catch (e: Exception) {
            initError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    fun clear(provider: ProviderId) {
        prefs?.edit()?.remove(provider.id)?.apply()
    }
}
