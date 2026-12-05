package com.medicineapp.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.medicineapp.R
import com.medicineapp.ui.MainActivity
import com.medicineapp.util.LocaleHelper

/** Builds every MediTrack notification (in the app language, with Taken / Not taken / Snooze actions). */
object ReminderNotifier {
    const val CHANNEL_REMINDERS = "medicine_reminders"
    const val CHANNEL_UPDATES = "dose_updates"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val ctx = LocaleHelper.localized(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, ctx.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.notif_channel_reminders_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, ctx.getString(R.string.notif_channel_updates), NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(context: Context, r: Reminder, action: String, salt: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, r.requestCode * 10 + salt,
            r.putInto(Intent(context, DoseActionReceiver::class.java).setAction(action)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun timeLabel(context: Context, r: Reminder): String =
        r.localTime()?.let { com.medicineapp.ui.common.Formatters.time(context, it) } ?: r.time

    /** The main reminder with its three actions. */
    fun showReminder(context: Context, r: Reminder) {
        if (!canNotify(context)) return
        val ctx = LocaleHelper.localized(context)
        val body = listOf(ctx.getString(R.string.dose_scheduled_for, timeLabel(ctx, r)), r.instruction)
            .filter { it.isNotBlank() }.joinToString(" · ")
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.primary))
            .setContentTitle(ctx.getString(R.string.notif_title, r.name))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp(context, r.requestCode))
            .setAutoCancel(false)
            .setOngoing(false)
            .addAction(R.drawable.ic_check, ctx.getString(R.string.dose_taken), action(context, r, DoseActionReceiver.ACTION_TAKEN, 1))
            .addAction(R.drawable.ic_close, ctx.getString(R.string.dose_not_taken), action(context, r, DoseActionReceiver.ACTION_NOT_TAKEN, 2))
            .addAction(R.drawable.ic_snooze, ctx.getString(R.string.notif_snooze), action(context, r, DoseActionReceiver.ACTION_SNOOZE, 3))
            .build()
        notify(context, r.notificationId, n)
    }

    /** Short confirmation with Undo, replaces the reminder and disappears after the undo window. */
    fun showConfirmation(context: Context, r: Reminder, taken: Boolean) {
        if (!canNotify(context)) return
        val ctx = LocaleHelper.localized(context)
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.primary))
            .setContentTitle(ctx.getString(if (taken) R.string.notif_logged_taken else R.string.notif_logged_missed, r.name))
            .setContentText(ctx.getString(R.string.dose_scheduled_for, timeLabel(ctx, r)))
            .setContentIntent(openApp(context, r.requestCode))
            .setTimeoutAfter((DoseSync.UNDO_WINDOW_SECONDS + 4) * 1000)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .addAction(R.drawable.ic_back, ctx.getString(R.string.notif_undo), action(context, r, DoseActionReceiver.ACTION_UNDO, 4))
            .build()
        notify(context, r.notificationId, n)
    }

    fun showSnoozed(context: Context, r: Reminder, until: String) {
        if (!canNotify(context)) return
        val ctx = LocaleHelper.localized(context)
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.notif_snoozed, until))
            .setContentText(r.name)
            .setTimeoutAfter(4000)
            .setAutoCancel(true)
            .build()
        notify(context, r.notificationId, n)
    }

    /** After the auto-missed timeout: quiet, with "I took it". */
    fun showMissed(context: Context, r: Reminder) {
        if (!canNotify(context)) return
        val ctx = LocaleHelper.localized(context)
        val body = ctx.getString(R.string.notif_missed_body, timeLabel(ctx, r))
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.high_fg))
            .setContentTitle(ctx.getString(R.string.notif_missed_title, r.name))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp(context, r.requestCode))
            .setAutoCancel(true)
            .addAction(R.drawable.ic_check, ctx.getString(R.string.notif_took_it), action(context, r, DoseActionReceiver.ACTION_TOOK_LATE, 5))
            .build()
        notify(context, r.notificationId, n)
    }

    /** Plain notification (server push without dose details). */
    fun showSimple(context: Context, title: String, body: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.primary))
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context, 0))
            .setAutoCancel(true)
            .build()
        notify(context, (System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }

    fun cancel(context: Context, r: Reminder) = NotificationManagerCompat.from(context).cancel(r.notificationId)

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(context: Context, id: Int, n: android.app.Notification) {
        if (canNotify(context)) NotificationManagerCompat.from(context).notify(id, n)
    }
}
