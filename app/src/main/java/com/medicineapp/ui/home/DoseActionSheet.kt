package com.medicineapp.ui.home

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.medicineapp.R
import com.medicineapp.databinding.SheetDoseActionBinding
import com.medicineapp.domain.Dose
import com.medicineapp.ui.common.Formatters

/** "Did you take this dose?" bottom sheet, opened from a row of today's list. */
object DoseActionSheet {
    fun show(context: Context, dose: Dose, onAnswer: (taken: Boolean) -> Unit) {
        val dialog = BottomSheetDialog(context)
        val b = SheetDoseActionBinding.inflate(LayoutInflater.from(context))
        b.name.text = dose.title
        val details = TodayAdapter.detailText(context, dose)
        val time = context.getString(R.string.dose_scheduled_for, Formatters.time(context, dose.time))
        b.detail.text = listOf(time, details).filter { it.isNotBlank() }.joinToString(" · ")
        b.btnTaken.setOnClickListener { dialog.dismiss(); onAnswer(true) }
        b.btnNotTaken.setOnClickListener { dialog.dismiss(); onAnswer(false) }
        dialog.setContentView(b.root)
        dialog.show()
    }
}
