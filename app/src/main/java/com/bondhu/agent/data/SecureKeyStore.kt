package com.bondhu.agent.data

import android.content.Context
import android.content.SharedPreferences
import com.bondhu.agent.data.provider.ProviderId

/**
 * API keys live in a private SharedPreferences file of the app.
 * Writes use commit(), so a key is on disk before the screen says "saved".
 * Keys are never written to logs and never shipped inside the APK.
 */
class SecureKeyStore(context: Context) {

    var initError: String? = null
        private set

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences? = try {
        appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    } catch (e: Exception) {
        initError = e.message ?: e.javaClass.simpleName
        null
    }

    fun key(provider: ProviderId): String {
        val store = prefs ?: return ""
        return try {
            store.getString(provider.id, "").orEmpty()
        } catch (e: Exception) {
            initError = e.message ?: e.javaClass.simpleName
            ""
        }
    }

    fun hasKey(provider: ProviderId): Boolean = key(provider).isNotBlank()

    fun setKey(provider: ProviderId, value: String): Boolean {
        val store = prefs ?: return false
        val clean = value.trim()
        if (clean.isEmpty()) return false
        return try {
            val ok = store.edit().putString(provider.id, clean).commit()
            if (!ok) initError = "The key could not be written to storage."
            ok
        } catch (e: Exception) {
            initError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    fun clear(provider: ProviderId): Boolean {
        val store = prefs ?: return false
        return try {
            store.edit().remove(provider.id).commit()
        } catch (e: Exception) {
            initError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    private companion object {
        const val FILE_NAME = "bondhu_secure_keys"
    }
}
