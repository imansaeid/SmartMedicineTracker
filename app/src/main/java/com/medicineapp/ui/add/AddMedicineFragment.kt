package com.medicineapp.ui.add

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.medicineapp.R
import com.medicineapp.data.models.Medicine
import com.medicineapp.databinding.FragmentAddMedicineBinding
import com.medicineapp.databinding.ItemDoseTimeBinding
import com.medicineapp.databinding.ItemSearchResultBinding
import com.medicineapp.domain.DoseInstruction
import com.medicineapp.domain.FormIcon
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.activitySnack
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.hideKeyboard
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

class AddMedicineFragment : Fragment() {

    private var _binding: FragmentAddMedicineBinding? = null
    private val binding get() = _binding!!
    private val vm: AddMedicineViewModel by navGraphViewModels(R.id.add_medicine_graph)

    private lateinit var resultsAdapter: ResultsAdapter
    private var shownStep = -1
    private var doseRowCount = -1

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAddMedicineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        shownStep = -1
        doseRowCount = -1
        binding.btnBack.setOnClickListener { goBack() }
        binding.btnClose.setOnClickListener { findNavController().popBackStack(R.id.add_medicine_graph, true) }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })
        binding.btnContinue.button.setOnClickListener {
            binding.root.hideKeyboard()
            vm.next()
        }

        setupFind()
        setupHow()
        setupWhen()

        collectWhileStarted(vm.state) { render(it) }
        collectWhileStarted(vm.events) { e ->
            when (e) {
                AddEvent.ShowWarning -> findNavController().navigate(R.id.toInteractionWarning)
                is AddEvent.Finished -> {
                    activitySnack(e.message)
                    findNavController().popBackStack(R.id.add_medicine_graph, true)
                }
            }
        }
    }

    private fun goBack() {
        if (!vm.back()) findNavController().popBackStack(R.id.add_medicine_graph, true)
    }

    // ── Step 1 ───────────────────────────────────────
    private fun setupFind() = with(binding.stepFind) {
        resultsAdapter = ResultsAdapter { m ->
            root.hideKeyboard()
            vm.select(m)
        }
        this.results.layoutManager = LinearLayoutManager(requireContext())
        this.results.adapter = resultsAdapter
        etSearch.setText(vm.state.value.query)
        etSearch.doAfterTextChanged { vm.setQuery(it?.toString().orEmpty()) }
        etSearch.setOnEditorActionListener { v, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEARCH) { v.hideKeyboard(); true } else false
        }
        btnChange.setOnClickListener { vm.select(null) }
        scanCard.setOnClickListener { findNavController().navigate(R.id.toScan) }
    }

    // ── Step 2 ───────────────────────────────────────
    private fun setupHow() = with(binding.stepHow) {
        chip7.text = resources.getQuantityString(R.plurals.duration_days, 7, 7)
        chip14.text = resources.getQuantityString(R.plurals.duration_days, 14, 14)
        chip30.text = resources.getQuantityString(R.plurals.duration_days, 30, 30)
        etDosage.setText(vm.state.value.dosage)
        etDosage.doAfterTextChanged { vm.setDosage(it?.toString().orEmpty()) }
        listOf(chipOne, chipTwo, chipHalf, chipMl).forEach { chip ->
            chip.setOnClickListener {
                etDosage.setText(chip.text)
                etDosage.setSelection(chip.text.length)
            }
        }
        cardPermanent.setOnClickListener { vm.setPermanent(true) }
        cardTemporary.setOnClickListener { vm.setPermanent(false) }
        chip7.setOnClickListener { vm.setDuration(7) }
        chip14.setOnClickListener { vm.setDuration(14) }
        chip30.setOnClickListener { vm.setDuration(30) }
        chipCustom.setOnClickListener { vm.setCustomDuration() }
        etCustomDays.setText(vm.state.value.customDaysText)
        etCustomDays.doAfterTextChanged { vm.setCustomDays(it?.toString().orEmpty()) }
        val pick = View.OnClickListener { pickStartDate() }
        etStart.setOnClickListener(pick)
        startLayout.setEndIconOnClickListener(pick)
    }

    private fun pickStartDate() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.field_start_date)
            .setSelection(vm.state.value.startDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            .build()
        picker.addOnPositiveButtonClickListener { millis ->
            vm.setStartDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
        }
        picker.show(childFragmentManager, "start")
    }

    // ── Step 3 ───────────────────────────────────────
    private fun setupWhen() = with(binding.stepWhen) {
        listOf(freq1, freq2, freq3, freq4).forEachIndexed { i, b -> b.text = getString(R.string.frequency_x, i + 1) }
        frequencyGroup.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            vm.setFrequency(
                when (id) { R.id.freq1 -> 1; R.id.freq2 -> 2; R.id.freq3 -> 3; else -> 4 }
            )
        }
    }

    private fun pickTime(index: Int, current: LocalTime) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(if (DateFormat.is24HourFormat(requireContext())) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(current.hour)
            .setMinute(current.minute)
            .setTitleText(getString(R.string.dose_n, index + 1))
            .setTheme(R.style.ThemeOverlay_MediTrack_TimePicker)
            .build()
        picker.addOnPositiveButtonClickListener { vm.setTime(index, LocalTime.of(picker.hour, picker.minute)) }
        picker.show(childFragmentManager, "time$index")
    }

    // ── Rendering ────────────────────────────────────
    private fun render(s: AddUiState) {
        val ctx = requireContext()
        if (shownStep != s.step) {
            if (shownStep != -1 && s.step < shownStep) {
                binding.flipper.setInAnimation(ctx, R.anim.slide_in_start)
            } else binding.flipper.setInAnimation(ctx, R.anim.slide_in_end)
            binding.flipper.displayedChild = s.step
            shownStep = s.step
        }
        binding.stepLabel.text = getString(R.string.register_step, s.step + 1, 3)
        binding.progress.setProgressCompat(s.step + 1, true)
        binding.error.show(s.errorText ?: s.errorRes?.let(::getString))
        binding.btnContinue.setLoading(s.saving, if (s.step == 2) R.string.add_save else R.string.action_continue)

        // Step 1
        with(binding.stepFind) {
            val sel = s.selected
            selectedCard.isVisible = sel != null
            searchArea.isVisible = sel == null
            if (sel != null) {
                selIcon.setImageResource(FormIcon.of(sel.form))
                selName.text = listOfNotNull(sel.name, sel.strength).joinToString(" ")
                selDetail.text = listOfNotNull(sel.activeIngredient, sel.form).filter { it.isNotBlank() }.joinToString(" · ")
                selDetail.isVisible = selDetail.text.isNotEmpty()
            }
            searchProgress.visibility = if (s.searching) View.VISIBLE else View.INVISIBLE
            resultsAdapter.submitList(s.results)
            searchHint.text = when {
                s.query.isNotEmpty() && s.query.trim().length < 2 -> getString(R.string.add_search_min)
                s.searched && s.results.isEmpty() && !s.searching -> getString(R.string.add_search_empty, s.query.trim())
                else -> ""
            }
            searchHint.isVisible = searchHint.text.isNotEmpty()
        }

        // Step 2
        with(binding.stepHow) {
            styleOption(cardPermanent, s.permanent)
            styleOption(cardTemporary, !s.permanent)
            durationSection.isVisible = !s.permanent
            val chipId = when {
                s.customDuration -> R.id.chipCustom
                s.durationDays == 14 -> R.id.chip14
                s.durationDays == 30 -> R.id.chip30
                else -> R.id.chip7
            }
            if (durationChips.checkedChipId != chipId) durationChips.check(chipId)
            customLayout.isVisible = s.customDuration
            etStart.setText(Formatters.mediumDate(ctx, s.startDate))
            val end = s.endDate
            courseEnds.isVisible = !s.permanent && end != null && (s.days ?: 0) in 1..365
            if (end != null) courseEnds.text = getString(R.string.course_ends_on, Formatters.mediumDate(ctx, end))
        }

        // Step 3
        with(binding.stepWhen) {
            val freqId = when (s.doses.size) { 1 -> R.id.freq1; 2 -> R.id.freq2; 3 -> R.id.freq3; else -> R.id.freq4 }
            if (frequencyGroup.checkedButtonId != freqId) frequencyGroup.check(freqId)
            renderDoseRows(s)
        }
    }

    private fun renderDoseRows(s: AddUiState) {
        val container = binding.stepWhen.doseRows
        val labels = DoseInstruction.entries.map { getString(it.label) }.toTypedArray()
        if (doseRowCount != s.doses.size) {
            container.removeAllViews()
            s.doses.indices.forEach { i ->
                val row = ItemDoseTimeBinding.inflate(layoutInflater, container, true)
                row.label.text = getString(R.string.dose_n, i + 1)
                row.instruction.setSimpleItems(labels)
                row.instruction.setOnItemClickListener { _, _, pos, _ -> vm.setInstruction(i, DoseInstruction.entries[pos]) }
                val open = View.OnClickListener { pickTime(i, vm.state.value.doses[i].time) }
                row.etTime.setOnClickListener(open)
                row.timeLayout.setEndIconOnClickListener(open)
            }
            doseRowCount = s.doses.size
        }
        s.doses.forEachIndexed { i, d ->
            val row = ItemDoseTimeBinding.bind(container.getChildAt(i))
            row.etTime.setText(Formatters.time(requireContext(), d.time))
            val label = labels[d.instruction.ordinal]
            if (row.instruction.text.toString() != label) row.instruction.setText(label, false)
        }
    }

    private fun styleOption(card: MaterialCardView, checked: Boolean) {
        val ctx = requireContext()
        card.isChecked = checked
        card.strokeWidth = (if (checked) 2 else 1) * resources.displayMetrics.density.toInt().coerceAtLeast(1)
        card.strokeColor = ContextCompat.getColor(ctx, if (checked) R.color.primary else R.color.outline)
        card.setCardBackgroundColor(ContextCompat.getColor(ctx, if (checked) R.color.primary_container else R.color.surface))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class ResultsAdapter(private val onClick: (Medicine) -> Unit) :
        ListAdapter<Medicine, ResultsAdapter.Holder>(object : DiffUtil.ItemCallback<Medicine>() {
            override fun areItemsTheSame(a: Medicine, b: Medicine) = a.catalogId == b.catalogId
            override fun areContentsTheSame(a: Medicine, b: Medicine) = a == b
        }) {
        class Holder(val b: ItemSearchResultBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemSearchResultBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val m = getItem(position)
            holder.b.icon.setImageResource(FormIcon.of(m.form))
            holder.b.name.text = listOfNotNull(m.name, m.strength).filter { it.isNotBlank() }.joinToString(" ")
            holder.b.detail.text = listOfNotNull(m.activeIngredient, m.form).filter { it.isNotBlank() }.joinToString(" · ")
            holder.b.root.setOnClickListener { onClick(m) }
        }
    }
}
