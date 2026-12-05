package com.medicineapp.ui.medicines

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.medicineapp.R
import com.medicineapp.databinding.ItemInstructionFieldBinding
import com.medicineapp.databinding.SheetEditMedicineBinding
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.collectWhileStarted
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Edit dosage, course end date and the meal instruction of each dose time. */
class EditMedicineSheet : BottomSheetDialogFragment() {

    private var _binding: SheetEditMedicineBinding? = null
    private val binding get() = _binding!!
    private val vm: MedicineDetailViewModel by viewModels({ requireParentFragment() })

    private var endDate: LocalDate? = null
    private val selected = mutableListOf<DoseInstruction>()
    private var closeOnDone = false

    override fun getTheme() = R.style.ThemeOverlay_MediTrack_BottomSheet

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetEditMedicineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val item = vm.state.value.item ?: run { dismiss(); return }
        val ctx = requireContext()

        binding.etDosage.setText(item.medicine.dosage.orEmpty())
        binding.endLayout.isVisible = !item.permanent
        endDate = item.medicine.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        showEnd()
        val pick = View.OnClickListener { pickEndDate() }
        binding.etEnd.setOnClickListener(pick)
        binding.endLayout.setEndIconOnClickListener(pick)

        val labels = DoseInstruction.entries.map { getString(it.label) }.toTypedArray()
        selected.clear()
        item.times.forEachIndexed { i, t ->
            val current = item.instructions.getOrNull(i) ?: DoseInstruction.NONE
            selected += current
            val field = ItemInstructionFieldBinding.inflate(layoutInflater, binding.instructionRows, true)
            field.root.hint = getString(R.string.dose_n, i + 1) + " · " + Formatters.time(ctx, t)
            (field.dropdown as MaterialAutoCompleteTextView).apply {
                setSimpleItems(labels)
                setText(labels[current.ordinal], false)
                setOnItemClickListener { _, _, pos, _ -> selected[i] = DoseInstruction.entries[pos] }
            }
        }

        binding.btnSave.button.setOnClickListener {
            closeOnDone = true
            vm.save(binding.etDosage.text?.toString().orEmpty(), endDate, selected.toList())
        }

        collectWhileStarted(vm.state) { s ->
            binding.btnSave.setLoading(s.saving, R.string.action_save)
            binding.error.show(s.editErrorRes?.let(::getString))
            if (closeOnDone && !s.saving && s.editErrorRes == null) dismiss()
        }
    }

    private fun showEnd() {
        binding.etEnd.setText(endDate?.let { Formatters.mediumDate(requireContext(), it) } ?: "")
    }

    private fun pickEndDate() {
        val start = (endDate ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.detail_ends)
            .setSelection(start)
            .setCalendarConstraints(
                CalendarConstraints.Builder().setValidator(DateValidatorPointForward.now()).build()
            )
            .build()
        picker.addOnPositiveButtonClickListener { millis ->
            endDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
            showEnd()
        }
        picker.show(childFragmentManager, "end")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object { const val TAG = "edit_medicine" }
}
