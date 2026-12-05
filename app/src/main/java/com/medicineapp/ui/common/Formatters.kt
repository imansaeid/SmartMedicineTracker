package com.medicineapp.ui.common

import android.content.Context
import android.text.format.DateFormat
import com.medicineapp.R
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Formatters {

    private fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    /** 08:00 or 8:00 AM, following the phone's 12/24-hour setting. */
    fun time(context: Context, time: LocalTime): String {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return time.format(DateTimeFormatter.ofPattern(pattern, locale(context)))
    }

    /** "Saturday, 5 December" / "5 Aralık Cumartesi" / "السبت، 5 ديسمبر" */
    fun longDate(context: Context, date: LocalDate): String {
        val loc = locale(context)
        val skeleton = DateFormat.getBestDateTimePattern(loc, "EEEEdMMMM")
        return date.format(DateTimeFormatter.ofPattern(skeleton, loc))
    }

    fun mediumDate(context: Context, date: LocalDate): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale(context)))

    fun duration(context: Context, d: Duration): String {
        val minutes = d.toMinutes().coerceAtLeast(1)
        return if (minutes < 60) context.getString(R.string.duration_min, minutes.toInt())
        else context.getString(R.string.duration_hours, (minutes / 60).toInt(), (minutes % 60).toInt())
    }

    /** "in 25 min" / "35 min late" / "now" */
    fun relative(context: Context, from: java.time.LocalDateTime, to: java.time.LocalDateTime): String {
        val diff = Duration.between(from, to)
        return when {
            diff.abs().toMinutes() < 1 -> context.getString(R.string.time_now)
            diff.isNegative -> context.getString(R.string.time_late, duration(context, diff.abs()))
            else -> context.getString(R.string.time_in, duration(context, diff))
        }
    }
}
