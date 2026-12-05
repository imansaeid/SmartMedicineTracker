package com.medicineapp.notifications

import android.content.Context
import com.medicineapp.data.models.DoseLog
import java.time.LocalDate

/**
 * Local record of doses the user answered on this phone (from a notification or the app).
 * - Lets the app show the answer immediately, even offline, until the server has it.
 * - Stops the auto-missed worker and duplicate notifications for a dose that is already answered.
 */
class DoseStore(context: Context) {
    private val prefs = context.getSharedPreferences("dose_store", Context.MODE_PRIVATE)

    private fun key(medicineId: Int, scheduled: String) = "$medicineId|$scheduled"

    fun mark(medicineId: Int, scheduled: String, taken: Boolean, synced: Boolean = false) {
        prefs.edit().putString(key(medicineId, scheduled), "${if (taken) 1 else 0}|${if (synced) 1 else 0}").apply()
        prune()
    }

    fun setSynced(medicineId: Int, scheduled: String) {
        val v = prefs.getString(key(medicineId, scheduled), null) ?: return
        prefs.edit().putString(key(medicineId, scheduled), v.substringBefore("|") + "|1").apply()
    }

    fun remove(medicineId: Int, scheduled: String) = prefs.edit().remove(key(medicineId, scheduled)).apply()

    /** null = not answered on this phone */
    fun answer(medicineId: Int, scheduled: String): Boolean? =
        prefs.getString(key(medicineId, scheduled), null)?.startsWith("1")

    /** Answers not yet confirmed by the server, as DoseLog rows the plan builder can merge. */
    fun pendingLogs(): List<DoseLog> = prefs.all.mapNotNull { (k, v) ->
        if (k.startsWith("fired|") || v !is String || v.endsWith("|1")) return@mapNotNull null
        val id = k.substringBefore("|").toIntOrNull() ?: return@mapNotNull null
        DoseLog(-1, 0, id, k.substringAfter("|"), v.startsWith("1"), null)
    }

    // ── FCM / alarm dedupe ──────────────────────────
    fun markFired(medicineId: Int, name: String) {
        prefs.edit()
            .putLong("fired|id|$medicineId", System.currentTimeMillis())
            .putLong("fired|name|${name.lowercase()}", System.currentTimeMillis())
            .apply()
    }

    fun firedRecently(medicineId: Int?, name: String?, windowMs: Long = 5 * 60_000L): Boolean {
        val now = System.currentTimeMillis()
        val byId = medicineId?.let { prefs.getLong("fired|id|$it", 0) } ?: 0
        val byName = name?.let { n ->
            prefs.all.filterKeys { it.startsWith("fired|name|") && n.lowercase().contains(it.removePrefix("fired|name|")) }
                .values.mapNotNull { it as? Long }.maxOrNull()
        } ?: 0
        return now - maxOf(byId, byName) < windowMs
    }

    /** Keeps the store small: drops answers older than 3 days that are synced. */
    private fun prune() {
        val limit = LocalDate.now().minusDays(3).toString()
        val old = prefs.all.filter { (k, v) ->
            !k.startsWith("fired|") && v is String && v.endsWith("|1") && k.substringAfter("|") < limit
        }.keys
        if (old.isNotEmpty()) prefs.edit().apply { old.forEach { remove(it) } }.apply()
    }
}
