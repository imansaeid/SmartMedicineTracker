package com.medicineapp.ui.common

import android.content.res.ColorStateList
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.medicineapp.R
import com.medicineapp.domain.DoseStatus

/** Colours + label of a dose status pill. */
fun TextView.showStatus(status: DoseStatus) {
    val (label, bg, fg) = when (status) {
        DoseStatus.TAKEN -> Triple(R.string.status_taken, R.color.success_bg, R.color.success_fg)
        DoseStatus.MISSED -> Triple(R.string.status_missed, R.color.missed_bg, R.color.missed_fg)
        DoseStatus.LATE -> Triple(R.string.status_late, R.color.medium_bg, R.color.medium_fg)
        DoseStatus.UPCOMING -> Triple(R.string.status_upcoming, R.color.surface_variant, R.color.text_secondary)
    }
    setText(label)
    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, bg))
    setTextColor(ContextCompat.getColor(context, fg))
}
