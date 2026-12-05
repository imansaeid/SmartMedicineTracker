package com.medicineapp.ui.medicines

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.medicineapp.R
import com.medicineapp.databinding.ItemEmptyStateBinding
import com.medicineapp.databinding.ItemMedicineCardBinding
import com.medicineapp.databinding.ItemMedicinesHeaderBinding
import com.medicineapp.domain.FormIcon
import com.medicineapp.domain.MedicineOverview
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.show

/** Title + search + Active/Completed filter (one row, keeps its own state). */
class MedicinesHeaderAdapter(
    private val onQuery: (String) -> Unit,
    private val onFilter: (completed: Boolean) -> Unit
) : RecyclerView.Adapter<MedicinesHeaderAdapter.Holder>() {

    class Holder(val b: ItemMedicinesHeaderBinding) : RecyclerView.ViewHolder(b.root)

    var error: String? = null
        set(value) { field = value; notifyItemChanged(0) }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val b = ItemMedicinesHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        b.etSearch.doAfterTextChanged { onQuery(it?.toString().orEmpty()) }
        b.filterGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked) onFilter(id == R.id.btnCompleted)
        }
        return Holder(b)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.b.error.show(error)
    }
}

class MedicinesAdapter(private val onClick: (MedicineOverview) -> Unit) :
    ListAdapter<MedicineOverview, MedicinesAdapter.Holder>(Diff) {

    class Holder(val b: ItemMedicineCardBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemMedicineCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        val ctx = holder.itemView.context
        with(holder.b) {
            icon.setImageResource(FormIcon.of(item.medicine.medicineForm))
            name.text = item.title
            times.text = scheduleLine(ctx, item)
            bindBadge(ctx, item)
            // Finished courses are shown greyed out but stay visible for reference
            root.alpha = if (item.completed) 0.6f else 1f
            card.setOnClickListener { onClick(item) }
        }
    }

    private fun ItemMedicineCardBinding.bindBadge(ctx: Context, item: MedicineOverview) {
        val (text, bg, fg) = when {
            item.completed -> Triple(ctx.getString(R.string.course_completed), R.color.surface_variant, R.color.text_secondary)
            item.permanent -> Triple(ctx.getString(R.string.type_permanent), R.color.primary_container, R.color.on_primary_container)
            else -> {
                val left = item.daysLeft() ?: 0
                Triple(
                    ctx.getString(R.string.type_temporary) + " · " +
                        ctx.resources.getQuantityString(R.plurals.course_days_left, left, left),
                    R.color.low_bg, R.color.low_fg
                )
            }
        }
        badge.text = text
        badge.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
        badge.setTextColor(ContextCompat.getColor(ctx, fg))
    }

    companion object {
        fun scheduleLine(ctx: Context, item: MedicineOverview): String {
            if (item.times.isEmpty()) return ctx.getString(R.string.no_times_set)
            val dosage = item.medicine.dosage?.takeIf { it.isNotBlank() }
            val times = item.times.joinToString(", ") { Formatters.time(ctx, it) }
            return listOfNotNull(dosage, times).joinToString(" · ")
        }
    }

    private object Diff : DiffUtil.ItemCallback<MedicineOverview>() {
        override fun areItemsTheSame(a: MedicineOverview, b: MedicineOverview) = a.id == b.id
        override fun areContentsTheSame(a: MedicineOverview, b: MedicineOverview) = a == b
    }
}

/** Shown under the header when the filtered list is empty. */
class EmptyAdapter(private val onAdd: () -> Unit) : RecyclerView.Adapter<EmptyAdapter.Holder>() {
    class Holder(val b: ItemEmptyStateBinding) : RecyclerView.ViewHolder(b.root)

    /** null = hidden; otherwise (title, description, showButton) */
    var content: Triple<Int, Int?, Boolean>? = null
        set(value) {
            val wasShown = field != null
            field = value
            when {
                wasShown && value == null -> notifyItemRemoved(0)
                !wasShown && value != null -> notifyItemInserted(0)
                value != null -> notifyItemChanged(0)
            }
        }

    override fun getItemCount() = if (content == null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemEmptyStateBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val (title, desc, button) = content ?: return
        holder.b.title.setText(title)
        if (desc != null) holder.b.desc.setText(desc) else holder.b.desc.text = ""
        holder.b.action.visibility = if (button) android.view.View.VISIBLE else android.view.View.GONE
        holder.b.action.setOnClickListener { onAdd() }
    }
}
