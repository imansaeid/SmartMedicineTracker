package com.medicineapp.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.medicineapp.databinding.ItemDoseRowBinding
import com.medicineapp.domain.Dose
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.showStatus

class TodayAdapter(
    /** History: doses of a past day that were never answered show "Not logged" instead of "Late". */
    private val pastDay: () -> Boolean = { false },
    private val onClick: (Dose) -> Unit
) :
    ListAdapter<Dose, TodayAdapter.Holder>(Diff) {

    class Holder(val b: ItemDoseRowBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemDoseRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val dose = getItem(position)
        val ctx = holder.itemView.context
        with(holder.b) {
            time.text = Formatters.time(ctx, dose.time)
            name.text = dose.title
            detail.text = detailText(ctx, dose)
            status.showStatus(dose.status)
            if (dose.status == com.medicineapp.domain.DoseStatus.LATE && pastDay()) status.setText(com.medicineapp.R.string.status_not_logged)
            root.setOnClickListener { onClick(dose) }
            root.contentDescription = "${time.text}, ${name.text}, ${detail.text}, ${status.text}"
        }
    }

    companion object {
        fun detailText(ctx: android.content.Context, dose: Dose): String {
            val parts = mutableListOf<String>()
            dose.medicine.dosage?.takeIf { it.isNotBlank() }?.let { parts += it }
            if (dose.instruction != DoseInstruction.NONE) parts += ctx.getString(dose.instruction.label)
            if (parts.isEmpty()) dose.medicine.medicineForm?.takeIf { it.isNotBlank() }?.let { parts += it }
            return parts.joinToString(" · ")
        }
    }

    private object Diff : DiffUtil.ItemCallback<Dose>() {
        override fun areItemsTheSame(a: Dose, b: Dose) =
            a.medicine.medicineId == b.medicine.medicineId && a.time == b.time
        override fun areContentsTheSame(a: Dose, b: Dose) = a == b
    }
}
