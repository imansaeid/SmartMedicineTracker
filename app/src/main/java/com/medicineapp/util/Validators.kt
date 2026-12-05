package com.medicineapp.util

import android.util.Patterns

object Validators {
    fun isEmail(value: String) = Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches()
    fun isPassword(value: String) = value.length >= 8
    /** Optional field: empty is fine, otherwise 7–15 digits (spaces, +, - allowed). */
    fun isPhoneOrEmpty(value: String): Boolean {
        val digits = value.filter { it.isDigit() }
        return value.isBlank() || digits.length in 7..15
    }
    fun isServerUrl(value: String) =
        (value.startsWith("http://") || value.startsWith("https://")) &&
            Patterns.WEB_URL.matcher(value.trim()).matches()
}
