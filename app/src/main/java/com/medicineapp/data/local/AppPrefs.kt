package com.medicineapp.data.local

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** App-wide settings that do not depend on who is signed in. */
class AppPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("meditrack_app", Context.MODE_PRIVATE)

    var onboardingSeen: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING, value).apply()

    var serverUrl: String
        get() = prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(value) = prefs.edit().putString(KEY_SERVER_URL, normalizeUrl(value)).apply()

    /** One of AppCompatDelegate.MODE_NIGHT_* */
    var themeMode: Int
        get() = prefs.getInt(KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit().putInt(KEY_THEME, value).apply()

    /** Chosen app language ("en"/"tr"/"ar"), or null = phone language. Used by notifications. */
    var language: String?
        get() = prefs.getString(KEY_LANGUAGE, null)
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    companion object {
        private const val KEY_LANGUAGE = "language"
        const val DEFAULT_SERVER_URL = "http://192.168.1.104:8000/"
        private const val KEY_ONBOARDING = "onboarding_seen"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_THEME = "theme_mode"

        fun normalizeUrl(url: String): String {
            val trimmed = url.trim()
            return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        }
    }
}
