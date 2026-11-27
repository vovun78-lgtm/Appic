package com.example.appic.utils.cloud

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

object CloudCredentials {

    private const val TAG = "CloudCredentials"
    private const val FILE = "appic_cloud"

    private const val KEY_PROVIDER = "provider"
    private const val KEY_URL = "url"
    private const val KEY_LOGIN = "login"
    private const val KEY_PASSWORD = "password"
    private const val KEY_FOLDER = "folder"
    private const val KEY_AUTO = "auto"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val KEY_LAST_REMOTE = "last_remote"
    private const val KEY_DEVICE = "device_id"

    const val DEFAULT_FOLDER = "Appic"

    private fun prefs(context: Context): SharedPreferences {
        val app = context.applicationContext
        return try {
            val key = MasterKey.Builder(app)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                app, FILE, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.w(TAG, "Шифрование недоступно, используем обычное хранилище", e)
            app.getSharedPreferences(FILE + "_plain", Context.MODE_PRIVATE)
        }
    }

    fun save(
        context: Context, providerId: String, url: String,
        login: String, password: String, folder: String
    ) {
        prefs(context).edit()
            .putString(KEY_PROVIDER, providerId)
            .putString(KEY_URL, url)
            .putString(KEY_LOGIN, login)
            .putString(KEY_PASSWORD, password)
            .putString(KEY_FOLDER, folder)
            .apply()
    }

    fun isConfigured(context: Context): Boolean =
        login(context).isNotEmpty() && password(context).isNotEmpty() && baseUrl(context).isNotEmpty()

    fun providerId(context: Context): String =
        prefs(context).getString(KEY_PROVIDER, CloudProvider.YANDEX) ?: CloudProvider.YANDEX

    fun baseUrl(context: Context): String = prefs(context).getString(KEY_URL, "") ?: ""
    fun login(context: Context): String = prefs(context).getString(KEY_LOGIN, "") ?: ""
    fun password(context: Context): String = prefs(context).getString(KEY_PASSWORD, "") ?: ""

    fun folder(context: Context): String {
        val f = prefs(context).getString(KEY_FOLDER, DEFAULT_FOLDER) ?: DEFAULT_FOLDER
        return f.trim('/').ifEmpty { DEFAULT_FOLDER }
    }

    fun isAutoSync(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO, false)

    fun setAutoSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).apply()
    }

    fun lastSync(context: Context): Long = prefs(context).getLong(KEY_LAST_SYNC, 0L)

    fun setLastSync(context: Context, ts: Long) {
        prefs(context).edit().putLong(KEY_LAST_SYNC, ts).apply()
    }

    fun lastRemoteName(context: Context): String =
        prefs(context).getString(KEY_LAST_REMOTE, "") ?: ""

    fun setLastRemoteName(context: Context, name: String) {
        prefs(context).edit().putString(KEY_LAST_REMOTE, name).apply()
    }

    fun deviceId(context: Context): String {
        val p = prefs(context)
        val existing = p.getString(KEY_DEVICE, null)
        if (!existing.isNullOrEmpty()) return existing
        val id = UUID.randomUUID().toString().substring(0, 8)
        p.edit().putString(KEY_DEVICE, id).apply()
        return id
    }

    fun clear(context: Context) {
        val device = deviceId(context)
        prefs(context).edit().clear().putString(KEY_DEVICE, device).apply()
    }

    fun client(context: Context): WebDavClient? {
        if (!isConfigured(context)) return null
        return WebDavClient(baseUrl(context), login(context), password(context))
    }
}