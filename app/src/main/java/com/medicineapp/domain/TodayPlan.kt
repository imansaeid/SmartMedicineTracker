package com.medicineapp.domain

import com.medicineapp.data.models.DoseLog
import com.medicineapp.data.models.MedicineSchedule
import com.medicineapp.data.models.UserMedicine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class DoseStatus { TAKEN, MISSED, LATE, UPCOMING }

/** One dose the user should take today. */
data class Dose(
    val medicine: UserMedicine,
    val scheduleId: Int,
    val time: LocalTime,
    val instruction: DoseInstruction,
    val status: DoseStatus
) {
    val name get() = medicine.medicineName.orEmpty()
    val strength get() = medicine.medicineStrength
    val title get() = listOfNotNull(name, strength?.takeIf { it.isNotBlank() }).joinToString(" ")
    /** Value for POST doses/mark/ — local time, like the backend scheduler sends it. */
    fun scheduledTimeFor(date: LocalDate): String =
        LocalDateTime.of(date, time).format(DoseTimes.SERVER_FORMAT)
}

object DoseTimes {
    val SERVER_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:00")
    /** After this many minutes an unanswered dose counts as late. */
    const val LATE_AFTER_MINUTES = 30L

    /** "08:00:00" → 08:00 */
    fun parseTime(value: String): LocalTime? = try {
        LocalTime.parse(if (value.length == 5) "$value:00" else value.take(8))
    } catch (e: Exception) { null }

    /** Server datetime ("2026-12-05T08:00:00+03:00" or without offset) → device local time. */
    fun parseServerDateTime(value: String): LocalDateTime? = try {
        OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    } catch (e: Exception) {
        try { LocalDateTime.parse(value.take(19)) } catch (e2: Exception) { null }
    }

    private val dayCodes = mapOf(
        DayOfWeek.MONDAY to "Mon", DayOfWeek.TUESDAY to "Tue", DayOfWeek.WEDNESDAY to "Wed",
        DayOfWeek.THURSDAY to "Thu", DayOfWeek.FRIDAY to "Fri", DayOfWeek.SATURDAY to "Sat",
        DayOfWeek.SUNDAY to "Sun"
    )
    fun dayCode(day: DayOfWeek) = dayCodes.getValue(day)
}

/** Is the medicine being taken on [date]? (between start and end date) */
fun UserMedicine.isActiveOn(date: LocalDate): Boolean {
    val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return true
    val end = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return !date.isBefore(start) && (end == null || !date.isAfter(end))
}

/** A temporary course whose end date has passed. */
fun UserMedicine.isCourseCompleted(today: LocalDate = LocalDate.now()): Boolean {
    val end = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
    return today.isAfter(end)
}

val UserMedicine.isPermanent get() = durationType != "temporary" || endDate == null

object TodayPlanBuilder {

    /** Builds the dose list of [date] from medicines, their schedules and the dose log. */
    fun build(
        medicines: List<UserMedicine>,
        schedules: List<MedicineSchedule>,
        logs: List<DoseLog>,
        date: LocalDate = LocalDate.now(),
        now: LocalDateTime = LocalDateTime.now()
    ): List<Dose> {
        val dayCode = DoseTimes.dayCode(date.dayOfWeek)
        val byMedicine = schedules.filter { it.enabled }.groupBy { it.medicine }

        // log lookup: (medicineId, HH:mm on that date) → taken?
        val logIndex = HashMap<Pair<Int, LocalTime>, Boolean>()
        for (log in logs) {
            val at = DoseTimes.parseServerDateTime(log.scheduledTime) ?: continue
            if (at.toLocalDate() == date) {
                // several answers for one dose (e.g. auto-missed, then "I took it"): taken wins
                val key = log.medicine to at.toLocalTime().withSecond(0).withNano(0)
                logIndex[key] = (logIndex[key] ?: false) || log.taken
            }
        }

        val doses = mutableListOf<Dose>()
        for (medicine in medicines) {
            if (!medicine.isActiveOn(date)) continue
            val times = byMedicine[medicine.medicineId].orEmpty()
                .mapNotNull { s -> DoseTimes.parseTime(s.timeOfDay)?.let { s to it } }
                .sortedBy { it.second }
            val instructions = DoseInstruction.decode(medicine.instructions)
            times.forEachIndexed { index, (schedule, time) ->
                val days = schedule.daysOfWeek?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                if (!days.isNullOrEmpty() && dayCode !in days) return@forEachIndexed
                val logged = logIndex[medicine.medicineId to time]
                val doseAt = LocalDateTime.of(date, time)
                val status = when {
                    logged == true -> DoseStatus.TAKEN
                    logged == false -> DoseStatus.MISSED
                    now.isAfter(doseAt.plusMinutes(DoseTimes.LATE_AFTER_MINUTES)) -> DoseStatus.LATE
                    else -> DoseStatus.UPCOMING
                }
                doses += Dose(medicine, schedule.scheduleId, time,
                    instructions.getOrElse(index) { DoseInstruction.NONE }, status)
            }
        }
        return doses.sortedWith(compareBy({ it.time }, { it.name }))
    }
}
