package com.medicineapp.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Local reminders with AlarmManager (they work without internet and survive reboots).
 * One alarm per dose time; when it fires, [ReminderReceiver] shows the notification and sets tomorrow's alarm.
 */
object NotificationHelper {

    private const val TAG = "NotificationHelper"
    private const val PREFS_REMINDERS = "medicine_reminders"
    private const val SNOOZE_OFFSET = 500_000

    fun createChannel(context: Context) = ReminderNotifier.createChannels(context)

    fun scheduleReminder(
        context: Context,
        medicineId: Int,
        medicineName: String,
        timeStr: String,
        instruction: String,
        doseIndex: Int
    ) {
        val r = Reminder(medicineId, doseIndex, medicineName, timeStr, instruction)
        val time = r.localTime() ?: return
        var at = LocalDate.now().atTime(time)
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1)
        setAlarm(context, r.copy(scheduledTime = at.format(Reminder.SERVER)), at, r.requestCode)
        saveReminderData(context, r)
    }

    /** Called by the receiver after an alarm fired: same time tomorrow. */
    fun scheduleNextDay(context: Context, r: Reminder) {
        val time = r.localTime() ?: return
        val at = LocalDate.now().plusDays(1).atTime(time)
        setAlarm(context, r.copy(scheduledTime = at.format(Reminder.SERVER)), at, r.requestCode)
    }

    fun scheduleSnooze(context: Context, r: Reminder, minutes: Long) {
        val at = LocalDateTime.now().plusMinutes(minutes)
        setAlarm(context, r, at, r.requestCode + SNOOZE_OFFSET, snooze = true)
    }

    private fun setAlarm(context: Context, r: Reminder, at: LocalDateTime, requestCode: Int, snooze: Boolean = false) {
        try {
            val intent = r.putInto(Intent(context, ReminderReceiver::class.java)).putExtra(ReminderReceiver.EXTRA_SNOOZE, snooze)
            val pending = PendingIntent.getBroadcast(
                context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms() ->
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
                else -> alarms.setExact(AlarmManager.RTC_WAKEUP, millis, pending)
            }
            Log.d(TAG, "Alarm for ${r.name} at $at (snooze=$snooze)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule: ${e.message}")
        }
    }

    fun cancelReminder(context: Context, medicineId: Int, doseIndex: Int) {
        val code = medicineId * 10 + doseIndex
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(code, code + SNOOZE_OFFSET).forEach { rc ->
            PendingIntent.getBroadcast(
                context, rc, Intent(context, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { alarms.cancel(it) }
        }
        androidx.core.app.NotificationManagerCompat.from(context).cancel(code)
        removeReminderData(context, code)
    }

    /** Removes every local alarm (used on logout). */
    fun cancelAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        activeCodes(context).forEach { code ->
            cancelReminder(context, prefs.getInt("${code}_medicineId", code / 10), prefs.getInt("${code}_doseIndex", code % 10))
        }
        prefs.edit().clear().apply()
    }

    private fun activeCodes(context: Context): List<Int> =
        context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
            .getString("active_codes", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }

    private fun saveReminderData(context: Context, r: Reminder) {
        val prefs = context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        val code = r.requestCode
        val codes = (activeCodes(context) + code).distinct()
        prefs.edit()
            .putInt("${code}_medicineId", r.medicineId)
            .putString("${code}_name", r.name)
            .putString("${code}_time", r.time)
            .putString("${code}_instruction", r.instruction)
            .putInt("${code}_doseIndex", r.doseIndex)
            .putString("active_codes", codes.joinToString(","))
            .apply()
    }

    private fun removeReminderData(context: Context, code: Int) {
        val prefs = context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        prefs.edit().putString("active_codes", activeCodes(context).filter { it != code }.joinToString(",")).apply()
    }

    fun rescheduleAllAfterBoot(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_REMINDERS, Context.MODE_PRIVATE)
        for (code in activeCodes(context)) {
            val id = prefs.getInt("${code}_medicineId", 0)
            val time = prefs.getString("${code}_time", "").orEmpty()
            if (id > 0 && time.isNotEmpty()) {
                scheduleReminder(
                    context, id, prefs.getString("${code}_name", "").orEmpty(), time,
                    prefs.getString("${code}_instruction", "").orEmpty(), prefs.getInt("${code}_doseIndex", 0)
                )
            }
        }
    }
}
