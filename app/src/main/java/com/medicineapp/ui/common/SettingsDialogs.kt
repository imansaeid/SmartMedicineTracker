package com.medicineapp.ui.common

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.util.LocaleHelper

object SettingsDialogs {

    fun languageLabel(context: Context): String = context.getString(
        when (LocaleHelper.current()) { "tr" -> R.string.language_tr; "ar" -> R.string.language_ar; else -> R.string.language_en }
    )

    fun themeLabel(context: Context): String = context.getString(
        when (MediTrackApp.graph.prefs.themeMode) {
            AppCompatDelegate.MODE_NIGHT_NO -> R.string.theme_light
            AppCompatDelegate.MODE_NIGHT_YES -> R.string.theme_dark
            else -> R.string.theme_system
        }
    )

    /** English / Türkçe / العربية — applied instantly, Arabic flips the layout to right-to-left. */
    fun chooseLanguage(context: Context) {
        val codes = LocaleHelper.supported
        val labels = arrayOf(
            context.getString(R.string.language_en),
            context.getString(R.string.language_tr),
            context.getString(R.string.language_ar)
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(labels, codes.indexOf(LocaleHelper.current())) { dialog, which ->
                dialog.dismiss()
                if (codes[which] != LocaleHelper.current()) LocaleHelper.set(codes[which])
            }
            .show()
    }

    fun chooseTheme(context: Context) {
        val modes = intArrayOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
            AppCompatDelegate.MODE_NIGHT_NO,
            AppCompatDelegate.MODE_NIGHT_YES
        )
        val labels = arrayOf(
            context.getString(R.string.theme_system),
            context.getString(R.string.theme_light),
            context.getString(R.string.theme_dark)
        )
        val prefs = MediTrackApp.graph.prefs
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.settings_theme)
            .setSingleChoiceItems(labels, modes.indexOf(prefs.themeMode).coerceAtLeast(0)) { dialog, which ->
                dialog.dismiss()
                prefs.themeMode = modes[which]
                AppCompatDelegate.setDefaultNightMode(modes[which])
            }
            .show()
    }

    fun confirmLogout(context: Context, onConfirm: () -> Unit) {
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.logout_confirm_title)
            .setMessage(R.string.logout_confirm_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.logout) { _, _ -> onConfirm() }
            .show()
    }
}
