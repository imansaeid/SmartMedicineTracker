package com.medicineapp.ui.medicines

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.medicineapp.R
import com.medicineapp.databinding.FragmentMedicineDetailBinding
import com.medicineapp.databinding.ItemDetailRowBinding
import com.medicineapp.databinding.ItemWeekDayBinding
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.domain.FormIcon
import com.medicineapp.domain.MedicineOverview
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.show
import com.medicineapp.util.activitySnack
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.snack
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

class MedicineDetailFragment : Fragment() {

    private var _binding: FragmentMedicineDetailBinding? = null
    private val binding get() = _binding!!
    private val vm: MedicineDetailViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMedicineDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnEdit.setOnClickListener {
            if (vm.state.value.item != null) EditMedicineSheet().show(childFragmentManager, EditMedicineSheet.TAG)
        }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        collectWhileStarted(vm.state) { s ->
            binding.loading.isVisible = s.loading
            binding.content.isVisible = !s.loading
            binding.error.show(s.errorRes?.let(::getString))
            binding.btnEdit.isEnabled = s.item != null && !s.saving
            binding.btnDelete.isEnabled = s.item != null && !s.saving
            s.item?.let { bind(it, s.week) }
        }
        collectWhileStarted(vm.events) { e ->
            when (e) {
                DetailEvent.Deleted -> {
                    activitySnack(getString(R.string.medicine_deleted))
                    findNavController().navigateUp()
                }
                DetailEvent.Updated -> snack(R.string.medicine_updated)
                is DetailEvent.Error -> snack(e.res)
            }
        }
    }

    private fun bind(item: MedicineOverview, week: List<DayAdherence>) {
        val ctx = requireContext()
        val m = item.medicine
        binding.icon.setImageResource(FormIcon.of(m.medicineForm))
        binding.name.text = m.medicineName
        binding.subtitle.text = listOfNotNull(m.medicineForm, m.medicineStrength)
            .filter { it.isNotBlank() }.joinToString(" · ")
        binding.subtitle.isVisible = binding.subtitle.text.isNotEmpty()

        val (badgeText, bg, fg) = when {
            item.completed -> Triple(getString(R.string.course_completed), R.color.surface_variant, R.color.text_secondary)
            item.permanent -> Triple(getString(R.string.type_permanent), R.color.primary_container, R.color.on_primary_container)
            else -> {
                val left = item.daysLeft() ?: 0
                Triple(resources.getQuantityString(R.plurals.course_days_left, left, left), R.color.low_bg, R.color.low_fg)
            }
        }
        binding.badge.text = badgeText
        binding.badge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
        binding.badge.setTextColor(ContextCompat.getColor(ctx, fg))

        // Schedule: one row per dose time with its meal instruction
        binding.scheduleList.removeAllViews()
        if (item.times.isEmpty()) {
            addRow(binding.scheduleList, R.drawable.ic_clock, getString(R.string.no_times_set), "")
        } else item.times.forEachIndexed { i, t ->
            val instr = item.instructions.getOrNull(i) ?: DoseInstruction.NONE
            addRow(
                binding.scheduleList, R.drawable.ic_clock, Formatters.time(ctx, t),
                if (instr == DoseInstruction.NONE) "" else getString(instr.label)
            )
        }

        // Course
        binding.courseRows.removeAllViews()
        addRow(binding.courseRows, R.drawable.ic_pill, getString(R.string.detail_dosage), m.dosage?.takeIf { it.isNotBlank() } ?: "—")
        addRow(binding.courseRows, R.drawable.ic_info, getString(R.string.field_type),
            getString(if (item.permanent) R.string.type_permanent else R.string.type_temporary))
        val start = runCatching { LocalDate.parse(m.startDate) }.getOrNull()
        val end = m.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        addRow(binding.courseRows, R.drawable.ic_calendar, getString(R.string.detail_started),
            start?.let { Formatters.mediumDate(ctx, it) } ?: "—")
        addRow(binding.courseRows, R.drawable.ic_flame, getString(R.string.detail_ends),
            if (item.permanent || end == null) getString(R.string.detail_no_end) else Formatters.mediumDate(ctx, end))
        if (!item.permanent && start != null && end != null) {
            val total = ChronoUnit.DAYS.between(start, end).toInt() + 1
            val done = ChronoUnit.DAYS.between(start, LocalDate.now()).toInt().coerceIn(0, total)
            binding.courseProgress.max = total.coerceAtLeast(1)
            binding.courseProgress.progress = if (item.completed) total else done
            binding.courseProgress.isVisible = true
        } else binding.courseProgress.isVisible = false

        // Last 7 days strip
        binding.weekRow.removeAllViews()
        val locale = resources.configuration.locales[0]
        week.forEach { d ->
            val cell = ItemWeekDayBinding.inflate(layoutInflater, binding.weekRow, true)
            cell.day.text = d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            val (bgC, fgC, text) = when {
                d.total == 0 -> Triple(R.color.surface_variant, R.color.text_tertiary, "–")
                d.taken >= d.total -> Triple(R.color.success_bg, R.color.success_fg, "✓")
                d.date == LocalDate.now() -> Triple(R.color.primary_container, R.color.on_primary_container, "${d.taken}/${d.total}")
                d.taken == 0 -> Triple(R.color.missed_bg, R.color.missed_fg, "✕")
                else -> Triple(R.color.medium_bg, R.color.medium_fg, "${d.taken}/${d.total}")
            }
            cell.mark.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bgC))
            cell.mark.setTextColor(ContextCompat.getColor(ctx, fgC))
            cell.mark.text = text
            cell.root.contentDescription = "${Formatters.mediumDate(ctx, d.date)}: ${d.taken}/${d.total}"
        }
        val taken = week.sumOf { it.taken }
        val total = week.sumOf { it.total }
        binding.adherence.text = if (total == 0) getString(R.string.detail_no_history)
        else getString(R.string.detail_adherence, taken, total)
    }

    private fun addRow(parent: ViewGroup, icon: Int, label: String, value: String) {
        val row = ItemDetailRowBinding.inflate(layoutInflater, parent, true)
        row.icon.setImageResource(icon)
        row.label.text = label
        row.value.text = value
        row.value.isVisible = value.isNotEmpty()
    }

    private fun confirmDelete() {
        val item = vm.state.value.item ?: return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.delete_confirm_title, item.medicine.medicineName))
            .setMessage(R.string.delete_confirm_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ -> vm.delete() }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object { const val ARG_ID = "medicineId" }
}
