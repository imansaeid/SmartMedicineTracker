package com.medicineapp.ui.add

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import com.medicineapp.R
import com.medicineapp.databinding.FragmentInteractionWarningBinding
import com.medicineapp.databinding.ItemWarningStepBinding
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.activitySnack
import com.medicineapp.util.collectWhileStarted

/**
 * Safety screen shown when the new medicine interacts with one the user takes or matches an allergy.
 * Blocking mode: "Add anyway" (needs the confirmation tick) or "Don't add".
 * Info mode: the medicine was already added with a Medium/Low note → "Got it".
 */
class InteractionWarningFragment : Fragment() {

    private var _binding: FragmentInteractionWarningBinding? = null
    private val binding get() = _binding!!
    private val vm: AddMedicineViewModel by navGraphViewModels(R.id.add_medicine_graph)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentInteractionWarningBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val w = vm.state.value.warning ?: run { findNavController().navigateUp(); return }
        vm.clearError()
        bindWarning(w)

        val leave: () -> Unit = {
            if (w.blocking) findNavController().navigateUp() else vm.finishAfterNote()
        }
        binding.btnClose.setOnClickListener { leave() }
        binding.btnSecondary.setOnClickListener { leave() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { leave() }
        })

        binding.confirm.setOnCheckedChangeListener { _, checked ->
            if (w.blocking) binding.btnPrimary.button.isEnabled = checked && !vm.state.value.saving
        }
        binding.btnPrimary.button.setOnClickListener {
            if (w.blocking) vm.acceptWarning() else vm.finishAfterNote()
        }

        collectWhileStarted(vm.state) { s ->
            binding.btnPrimary.setLoading(s.saving, if (w.blocking) R.string.warn_add_anyway else R.string.warn_ok)
            if (w.blocking && !s.saving) binding.btnPrimary.button.isEnabled = binding.confirm.isChecked
            binding.btnSecondary.isEnabled = !s.saving
            binding.error.show(s.errorText ?: s.errorRes?.let(::getString))
        }
        collectWhileStarted(vm.events) { e ->
            when (e) {
                // A second warning (e.g. interaction after the allergy was accepted) replaces this one
                AddEvent.ShowWarning -> bindWarningAgain()
                is AddEvent.Finished -> {
                    activitySnack(e.message)
                    findNavController().popBackStack(R.id.add_medicine_graph, true)
                }
            }
        }
    }

    private fun bindWarningAgain() {
        findNavController().navigate(R.id.toInteractionWarningAgain)
    }

    private fun bindWarning(w: SafetyWarning) {
        val ctx = requireContext()
        val (bg, fg) = when (w.kind) {
            WarningKind.HIGH, WarningKind.ALLERGY -> R.color.high_bg to R.color.high_fg
            WarningKind.MEDIUM -> R.color.medium_bg to R.color.medium_fg
            WarningKind.LOW -> R.color.low_bg to R.color.low_fg
        }
        val bgColor = ContextCompat.getColor(ctx, bg)
        val fgColor = ContextCompat.getColor(ctx, fg)
        binding.warnIcon.backgroundTintList = ColorStateList.valueOf(bgColor)
        binding.warnIcon.imageTintList = ColorStateList.valueOf(fgColor)
        binding.warnIcon.setImageResource(if (w.kind == WarningKind.ALLERGY) R.drawable.ic_allergy else R.drawable.ic_alert)
        binding.severity.backgroundTintList = ColorStateList.valueOf(bgColor)
        binding.severity.setTextColor(fgColor)
        binding.severity.setText(
            when (w.kind) {
                WarningKind.HIGH -> R.string.severity_high
                WarningKind.MEDIUM -> R.string.severity_medium
                WarningKind.LOW -> R.string.severity_low
                WarningKind.ALLERGY -> R.string.severity_allergy
            }
        )
        binding.title.setText(
            when {
                !w.blocking -> R.string.warn_added_title
                w.kind == WarningKind.ALLERGY -> R.string.warn_title_allergy
                w.kind == WarningKind.HIGH -> R.string.warn_title_high
                w.kind == WarningKind.MEDIUM -> R.string.warn_title_medium
                else -> R.string.warn_title_low
            }
        )

        binding.newName.text = w.newName
        if (w.kind == WarningKind.ALLERGY) {
            binding.otherLabel.setText(R.string.warn_your_allergy)
            binding.otherName.text = w.otherName ?: "—"
            binding.otherName.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_allergy, 0, 0, 0)
            binding.description.text = w.description?.takeIf { it.isNotBlank() }
                ?: getString(R.string.warn_allergy_desc, w.newName, w.otherName ?: "")
            binding.source.isVisible = false
        } else {
            binding.otherLabel.setText(R.string.warn_you_take)
            binding.otherName.text = w.otherName ?: getString(R.string.warn_existing_unknown)
            binding.description.text = w.description?.takeIf { it.isNotBlank() } ?: getString(R.string.warn_generic_desc)
            binding.source.isVisible = true
        }
        binding.otherName.compoundDrawableTintList = ColorStateList.valueOf(fgColor)

        binding.steps.removeAllViews()
        val steps = buildList {
            add(R.string.warn_step1)
            if (w.kind == WarningKind.ALLERGY) add(R.string.warn_step_allergy)
            else {
                if (w.blocking) add(R.string.warn_step2)
                if (w.kind == WarningKind.HIGH) add(R.string.warn_step3_high)
            }
        }
        steps.forEach { ItemWarningStepBinding.inflate(layoutInflater, binding.steps, true).root.setText(it) }

        binding.confirmCard.isVisible = w.blocking
        binding.btnSecondary.isVisible = w.blocking
        if (w.blocking && w.kind != WarningKind.LOW) {
            binding.btnPrimary.button.backgroundTintList = ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(ContextCompat.getColor(ctx, R.color.ring_track), ContextCompat.getColor(ctx, R.color.high_fg))
            )
        }
        binding.btnPrimary.button.isEnabled = !w.blocking
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
