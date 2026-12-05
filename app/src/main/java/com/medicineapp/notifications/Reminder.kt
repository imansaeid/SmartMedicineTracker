package com.medicineapp.notifications

import android.content.Intent
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Everything needed to show / act on one dose reminder. Travels in Intent extras and Worker data. */
data class Reminder(
    val medicineId: Int,
    val doseIndex: Int,
    val name: String,
    /** "HH:mm" */
    val time: String,
    /** Already-translated meal instruction, or "" */
    val instruction: String,
    /** "yyyy-MM-ddTHH:mm:00" of the dose this reminder is about (null = next occurrence of [time]) */
    val scheduledTime: String? = null
) {
    val requestCode get() = medicineId * 10 + doseIndex
    val notificationId get() = requestCode

    fun localTime(): LocalTime? = runCatching { LocalTime.parse(time) }.getOrNull()

    fun scheduledFor(date: LocalDate): String =
        date.atTime(localTime() ?: LocalTime.MIDNIGHT).format(SERVER)

    fun putInto(intent: Intent): Intent = intent.apply {
        putExtra(EXTRA_ID, medicineId)
        putExtra(EXTRA_INDEX, doseIndex)
        putExtra(EXTRA_NAME, name)
        putExtra(EXTRA_TIME, time)
        putExtra(EXTRA_INSTRUCTION, instruction)
        scheduledTime?.let { putExtra(EXTRA_SCHEDULED, it) }
    }

    companion object {
        val SERVER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:00")
        const val EXTRA_ID = "medicine_id"
        const val EXTRA_INDEX = "dose_index"
        const val EXTRA_NAME = "medicine_name"
        const val EXTRA_TIME = "time_str"
        const val EXTRA_INSTRUCTION = "instruction"
        const val EXTRA_SCHEDULED = "scheduled_time"

        fun from(intent: Intent): Reminder? {
            val id = intent.getIntExtra(EXTRA_ID, 0)
            val time = intent.getStringExtra(EXTRA_TIME).orEmpty()
            if (id <= 0 || time.isEmpty()) return null
            return Reminder(
                id, intent.getIntExtra(EXTRA_INDEX, 0), intent.getStringExtra(EXTRA_NAME).orEmpty(), time,
                intent.getStringExtra(EXTRA_INSTRUCTION).orEmpty(), intent.getStringExtra(EXTRA_SCHEDULED)
            )
        }
    }
}
