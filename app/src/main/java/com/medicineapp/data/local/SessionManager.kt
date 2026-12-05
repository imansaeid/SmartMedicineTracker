package com.medicineapp.data.local

import android.content.Context

/** The signed-in user: JWT token, id, name and the profile fields the server does not store yet. */
class SessionManager(context: Context) {

    private val prefs = context.getSharedPreferences("meditrack_session", Context.MODE_PRIVATE)

    val token: String? get() = prefs.getString(KEY_TOKEN, null)
    val userId: Int get() = prefs.getInt(KEY_USER_ID, -1)
    val isLoggedIn: Boolean get() = token != null

    var name: String
        get() = prefs.getString(KEY_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_NAME, value).apply()

    var email: String
        get() = prefs.getString(KEY_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    // ── Profile details kept on the device until the backend stores them ──
    var phone: String
        get() = prefs.getString(KEY_PHONE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PHONE, value).apply()

    /** "female" | "male" | "" */
    var gender: String
        get() = prefs.getString(KEY_GENDER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GENDER, value).apply()

    /** 0 = not set */
    var birthYear: Int
        get() = prefs.getInt(KEY_BIRTH_YEAR, 0)
        set(value) = prefs.edit().putInt(KEY_BIRTH_YEAR, value).apply()

    /** The user answered the conditions / allergies question (an empty list then means "none"). */
    var conditionsReviewed: Boolean
        get() = prefs.getBoolean("conditions_reviewed", false)
        set(value) = prefs.edit().putBoolean("conditions_reviewed", value).apply()

    var allergiesReviewed: Boolean
        get() = prefs.getBoolean("allergies_reviewed", false)
        set(value) = prefs.edit().putBoolean("allergies_reviewed", value).apply()

    /** cm, 0 = not set */
    var heightCm: Int
        get() = prefs.getInt(KEY_HEIGHT, 0)
        set(value) = prefs.edit().putInt(KEY_HEIGHT, value).apply()

    /** kg, 0 = not set */
    var weightKg: Float
        get() = prefs.getFloat(KEY_WEIGHT, 0f)
        set(value) = prefs.edit().putFloat(KEY_WEIGHT, value).apply()

    fun saveLogin(token: String, userId: Int, name: String, email: String) {
        // Profile details on this phone belong to one account: drop them when someone else signs in
        if (prefs.getInt(KEY_OWNER, -1) != userId) {
            prefs.edit().clear().putInt(KEY_OWNER, userId).apply()
        }
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putInt(KEY_USER_ID, userId)
            .putString(KEY_NAME, name)
            .putString(KEY_EMAIL, email)
            .apply()
    }

    /** Sign out: forget the token, keep this account's on-phone profile details for the next sign-in. */
    fun clear() = prefs.edit().remove(KEY_TOKEN).remove(KEY_USER_ID).apply()

    private companion object {
        const val KEY_TOKEN = "jwt_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
        const val KEY_PHONE = "phone"
        const val KEY_GENDER = "gender"
        const val KEY_BIRTH_YEAR = "birth_year"
        const val KEY_HEIGHT = "height_cm"
        const val KEY_WEIGHT = "weight_kg"
        const val KEY_OWNER = "profile_owner"
    }
}
