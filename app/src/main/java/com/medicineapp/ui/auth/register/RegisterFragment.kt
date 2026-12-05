package com.medicineapp.ui.auth.register

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import androidx.activity.OnBackPressedCallback
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.medicineapp.ui.common.HealthChipPicker
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.medicineapp.R
import com.medicineapp.databinding.FragmentRegisterBinding
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.HealthOption
import com.medicineapp.util.HealthOptions
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.hideKeyboard
import com.medicineapp.util.activitySnack

class RegisterFragment : Fragment() {

    private var _binding: FragmentRegisterBinding? = null
    private val binding get() = _binding!!
    private val vm: RegisterViewModel by viewModels()

    private val totalSteps = 4

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRegisterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupAccountStep()
        setupAboutStep()
        setupChipStep(
            group = binding.step3.chips, otherLayout = binding.step3.otherLayout, otherInput = binding.step3.etOther,
            options = HealthOptions.conditions, selected = vm.conditions, custom = vm.customConditions
        )
        setupChipStep(
            group = binding.step4.chips, otherLayout = binding.step4.otherLayout, otherInput = binding.step4.etOther,
            options = HealthOptions.allergies, selected = vm.allergies, custom = vm.customAllergies
        )
        binding.step4.safetySwitch.isChecked = vm.safetyActive
        binding.step4.safetySwitch.setOnCheckedChangeListener { _, checked -> vm.safetyActive = checked }

        binding.btnContinue.button.setOnClickListener {
            binding.root.hideKeyboard()
            vm.next()
        }
        binding.btnBack.setOnClickListener { goBack() }
        binding.btnGoLogin.setOnClickListener { findNavController().navigate(R.id.toLogin) }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goBack()
        })

        var shownStep = 0
        collectWhileStarted(vm.state) { s ->
            if (s.step != shownStep) {
                binding.flipper.displayedChild = s.step - 1
                shownStep = s.step
            }
            binding.stepLabel.text = getString(R.string.register_step, s.step, totalSteps)
            binding.progress.setProgressCompat(s.step, true)
            binding.signInRow.visibility = if (s.step == 1) View.VISIBLE else View.GONE
            binding.btnContinue.setLoading(
                s.loading, if (s.step == totalSteps) R.string.register_create else R.string.action_continue
            )
            binding.btnBack.isEnabled = !s.loading

            with(binding.step1) {
                nameLayout.error = s.accountErrors.name?.let(::getString)
                emailLayout.error = s.accountErrors.email?.let(::getString)
                phoneLayout.error = s.accountErrors.phone?.let(::getString)
                passwordLayout.error = s.accountErrors.password?.let(::getString)
                confirmLayout.error = s.accountErrors.confirm?.let(::getString)
            }
            binding.step2.genderError.visibility = if (s.genderError) View.VISIBLE else View.GONE
            binding.step2.birthYearLayout.error = if (s.birthYearError) getString(R.string.error_birth_year) else null
            binding.error.show(s.errorRes?.let(::getString) ?: s.serverError)
        }

        collectWhileStarted(vm.events) { event ->
            when (event) {
                is RegisterEvent.Done -> {
                    val message = getString(R.string.register_welcome, event.name.substringBefore(' '))
                    findNavController().navigate(R.id.toHome)
                    activitySnack(message)
                }
                RegisterEvent.GoToLogin -> findNavController().navigate(R.id.toLogin)
            }
        }
    }

    private fun goBack() {
        if (!vm.back()) findNavController().navigateUp().let { handled ->
            if (!handled) findNavController().navigate(R.id.toLogin)
        }
    }

    // ── Step 1: account ───────────────────────────────
    private fun setupAccountStep() = with(binding.step1) {
        etName.setText(vm.name); etEmail.setText(vm.email); etPhone.setText(vm.phone)
        etPassword.setText(vm.password); etConfirm.setText(vm.confirm)
        etName.doAfterTextChanged { vm.name = it.toString(); nameLayout.error = null }
        etEmail.doAfterTextChanged { vm.email = it.toString(); emailLayout.error = null }
        etPhone.doAfterTextChanged { vm.phone = it.toString(); phoneLayout.error = null }
        etPassword.doAfterTextChanged { vm.password = it.toString(); passwordLayout.error = null }
        etConfirm.doAfterTextChanged { vm.confirm = it.toString(); confirmLayout.error = null }
        etConfirm.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { v.hideKeyboard(); vm.next(); true } else false
        }
    }

    // ── Step 2: sex + birth year ──────────────────────
    private fun setupAboutStep() = with(binding.step2) {
        when (vm.gender) {
            "female" -> genderGroup.check(R.id.btnFemale)
            "male" -> genderGroup.check(R.id.btnMale)
        }
        genderGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                vm.gender = if (checkedId == R.id.btnFemale) "female" else "male"
                genderError.visibility = View.GONE
            } else if (genderGroup.checkedButtonId == View.NO_ID) {
                vm.gender = ""
            }
        }

        val labels = vm.birthYears.map { it.toString() }
        etBirthYear.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels))
        if (vm.birthYear != 0) showBirthYear(vm.birthYear)
        etBirthYear.setOnItemClickListener { _, _, position, _ ->
            vm.birthYear = vm.birthYears[position]
            showBirthYear(vm.birthYear)
        }
    }

    private fun showBirthYear(year: Int) = with(binding.step2) {
        etBirthYear.setText(year.toString(), false)
        birthYearLayout.error = null
        birthYearLayout.helperText = getString(R.string.age_years, vm.ageFor(year))
    }

    private fun setupChipStep(
        group: ChipGroup, otherLayout: TextInputLayout, otherInput: TextInputEditText,
        options: List<HealthOption>, selected: MutableSet<String>, custom: MutableSet<String>
    ) = HealthChipPicker.setup(requireContext(), group, otherLayout, otherInput, options, selected, custom)

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
