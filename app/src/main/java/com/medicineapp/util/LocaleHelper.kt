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

    fun set(language: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
    }
}
