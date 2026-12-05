package com.medicineapp.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * App language (English / Türkçe / العربية).
 * AppCompat stores the choice itself (see AppLocalesMetadataHolderService in the manifest)
 * and recreates the screens, so the change is instant and Arabic switches to right-to-left.
 */
object LocaleHelper {
    val supported = listOf("en", "tr", "ar")

    fun current(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        val tag = if (locales.isEmpty) java.util.Locale.getDefault().language
                  else locales[0]?.language ?: "en"
        return if (tag in supported) tag else "en"
    }

    /** Context in the app language, for places outside activities (notifications, workers). */
    fun localized(context: android.content.Context): android.content.Context {
        val tag = com.medicineapp.MediTrackApp.graph.prefs.language
            ?: AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language
            ?: return context
        val config = android.content.res.Configuration(context.resources.configuration)
        config.setLocale(java.util.Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config)
    }

    fun set(language: String) {
        com.medicineapp.MediTrackApp.graph.prefs.language = language
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
        // channel names are shown in system settings: rename them in the new language
        com.medicineapp.notifications.ReminderNotifier.createChannels(com.medicineapp.MediTrackApp.instance)
    }
}
