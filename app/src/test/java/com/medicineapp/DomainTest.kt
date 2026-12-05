package com.medicineapp

import com.medicineapp.data.models.DoseLog
import com.medicineapp.data.models.MedicineSchedule
import com.medicineapp.data.models.UserMedicine
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.domain.DoseStatus
import com.medicineapp.domain.MedicineOverview
import com.medicineapp.domain.TodayPlanBuilder
import com.medicineapp.domain.isCourseCompleted
import com.medicineapp.ui.add.defaultSlots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DomainTest {

    private val day = LocalDate.of(2026, 12, 5)

    private fun med(id: Int, start: String = "2026-12-01", end: String? = null, instructions: String? = null) = UserMedicine(
        medicineId = id, userId = 1, catalogId = id, dosage = "1 tablet", instructions = instructions,
        startDate = start, endDate = end, durationType = if (end == null) "permanent" else "temporary",
        medicineName = "Med$id", medicineForm = "Tablet", medicineStrength = "500 mg"
    )

    private fun schedule(id: Int, medicine: Int, time: String, days: String? = null) =
        MedicineSchedule(id, medicine, time, "daily", days, true)

    private fun log(medicine: Int, time: String, taken: Boolean) =
        DoseLog(0, 1, medicine, "${day}T$time:00", taken, null)

    @Test fun planMarksTakenMissedLateAndUpcoming() {
        val meds = listOf(med(1))
        val schedules = listOf(
            schedule(1, 1, "08:00:00"), schedule(2, 1, "12:00:00"),
            schedule(3, 1, "13:00:00"), schedule(4, 1, "20:00:00")
        )
        val logs = listOf(log(1, "08:00", true), log(1, "12:00", false))
        val plan = TodayPlanBuilder.build(meds, schedules, logs, day, LocalDateTime.of(day, LocalTime.of(14, 0)))
        assertEquals(
            listOf(DoseStatus.TAKEN, DoseStatus.MISSED, DoseStatus.LATE, DoseStatus.UPCOMING),
            plan.map { it.status }
        )
    }

    @Test fun takenWinsWhenADoseWasAnsweredTwice() {
        // auto-missed first, then "I took it" from the notification
        val logs = listOf(log(1, "08:00", false), log(1, "08:00", true))
        val plan = TodayPlanBuilder.build(listOf(med(1)), listOf(schedule(1, 1, "08:00:00")), logs, day,
            LocalDateTime.of(day, LocalTime.NOON))
        assertEquals(DoseStatus.TAKEN, plan.single().status)
    }

    @Test fun courseOutsideItsDatesIsNotPlanned() {
        val meds = listOf(med(1, start = "2026-12-06"), med(2, start = "2026-11-01", end = "2026-12-04"))
        val schedules = listOf(schedule(1, 1, "08:00:00"), schedule(2, 2, "08:00:00"))
        assertTrue(TodayPlanBuilder.build(meds, schedules, emptyList(), day).isEmpty())
        assertTrue(med(2, start = "2026-11-01", end = "2026-12-04").isCourseCompleted(day))
        assertFalse(med(1).isCourseCompleted(day))
    }

    @Test fun weekdayFilterIsRespected() {
        // 5 Dec 2026 is a Saturday
        val plan = TodayPlanBuilder.build(listOf(med(1)),
            listOf(schedule(1, 1, "08:00:00", "Mon,Wed"), schedule(2, 1, "09:00:00", "Sat")), emptyList(), day)
        assertEquals(listOf(LocalTime.of(9, 0)), plan.map { it.time })
    }

    @Test fun perDoseInstructionsFollowTimeOrder() {
        val m = med(1, instructions = "after_meal,before_sleep")
        val overview = MedicineOverview.combine(listOf(m),
            listOf(schedule(2, 1, "22:00:00"), schedule(1, 1, "08:00:00"))).single()
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(22, 0)), overview.times)
        assertEquals(listOf(DoseInstruction.AFTER_MEAL, DoseInstruction.BEFORE_SLEEP), overview.instructions)
    }

    @Test fun instructionsRoundTrip() {
        val list = listOf(DoseInstruction.EMPTY_STOMACH, DoseInstruction.NONE, DoseInstruction.WITH_MEAL)
        assertEquals(list, DoseInstruction.decode(DoseInstruction.encode(list)))
    }

    @Test fun completedCoursesAreListedLast() {
        val list = MedicineOverview.combine(
            listOf(med(1, start = "2020-01-01", end = "2020-01-07"), med(2)), emptyList()
        )
        assertEquals(listOf(2, 1), list.map { it.id })
    }

    @Test fun defaultTimesForEachFrequency() {
        assertEquals(1, defaultSlots(1).size)
        assertEquals(listOf("08:00", "14:00", "20:00"), defaultSlots(3).map { it.time.toString() })
        assertEquals(4, defaultSlots(4).map { it.time }.distinct().size)
    }
}
