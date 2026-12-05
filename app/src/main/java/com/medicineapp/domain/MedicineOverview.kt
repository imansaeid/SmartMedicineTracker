package com.medicineapp.domain

import com.medicineapp.data.models.MedicineSchedule
import com.medicineapp.data.models.UserMedicine
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** A user medicine together with its reminder times (sorted) and their meal instructions. */
data class MedicineOverview(
    val medicine: UserMedicine,
    val times: List<LocalTime>,
    val instructions: List<DoseInstruction>,
    val scheduleIds: List<Int>
) {
    val id get() = medicine.medicineId
    val title get() = listOfNotNull(medicine.medicineName, medicine.medicineStrength?.takeIf { it.isNotBlank() })
        .joinToString(" ")
    val completed get() = medicine.isCourseCompleted()
    val permanent get() = medicine.isPermanent

    fun daysLeft(today: LocalDate = LocalDate.now()): Int? {
        val end = medicine.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return (ChronoUnit.DAYS.between(today, end) + 1).toInt().coerceAtLeast(0)
    }

    companion object {
        fun combine(medicines: List<UserMedicine>, schedules: List<MedicineSchedule>): List<MedicineOverview> {
            val byMedicine = schedules.groupBy { it.medicine }
            return medicines.map { m ->
                val sorted = byMedicine[m.medicineId].orEmpty()
                    .mapNotNull { s -> DoseTimes.parseTime(s.timeOfDay)?.let { s to it } }
                    .sortedBy { it.second }
                val instructions = DoseInstruction.decode(m.instructions)
                MedicineOverview(
                    medicine = m,
                    times = sorted.map { it.second },
                    instructions = sorted.indices.map { instructions.getOrElse(it) { DoseInstruction.NONE } },
                    scheduleIds = sorted.map { it.first.scheduleId }
                )
            }.sortedWith(compareBy({ it.completed }, { it.medicine.medicineName?.lowercase() }))
        }
    }
}

/** Which icon fits the pharmaceutical form text ("Tablet", "Syrup", "Inhaler"…). */
object FormIcon {
    fun of(form: String?): Int {
        val f = form.orEmpty().lowercase()
        return when {
            listOf("syrup", "solution", "suspension", "drop", "şurup", "damla").any { it in f } -> com.medicineapp.R.drawable.ic_drop
            listOf("inhal", "spray", "sprey").any { it in f } -> com.medicineapp.R.drawable.ic_spray
            listOf("inject", "ampul", "vial", "enjekt").any { it in f } -> com.medicineapp.R.drawable.ic_syringe
            listOf("cream", "gel", "ointment", "krem", "pomad").any { it in f } -> com.medicineapp.R.drawable.ic_tube
            else -> com.medicineapp.R.drawable.ic_pill
        }
    }
}
