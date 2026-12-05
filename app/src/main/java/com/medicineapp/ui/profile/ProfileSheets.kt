package com.medicineapp.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.medicineapp.R
import com.medicineapp.databinding.SheetEditHealthListBinding
import com.medicineapp.databinding.SheetEditPersonalBinding
import com.medicineapp.ui.common.HealthChipPicker
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.HealthOptions
import com.medicineapp.util.Validators
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.hideKeyboard

/** Name, email, phone, sex, birth year, height and weight. */
class EditPersonalSheet : BottomSheetDialogFragment() {
    private var _b: SheetEditPersonalBinding? = null
    private val b get() = _b!!
    private val vm: ProfileViewModel by viewModels({ requireParentFragment() })
    private var startCount = -1
    private var birthYear = 0

    override fun getTheme() = R.style.ThemeOverlay_MediTrack_BottomSheet

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = SheetEditPersonalBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        vm.clearSheetError()
        val s = vm.state.value
        startCount = s.savedCount
        b.etName.setText(s.name)
        b.etEmail.setText(s.email)
        b.etPhone.setText(s.phone)
        when (s.gender) {
            "female" -> b.genderGroup.check(R.id.btnFemale)
            "male" -> b.genderGroup.check(R.id.btnMale)
        }
        birthYear = s.birthYear
        b.etBirthYear.setSimpleItems(vm.birthYears.map { it.toString() }.toTypedArray())
        if (birthYear > 0) showYear()
        b.etBirthYear.setOnItemClickListener { _, _, pos, _ -> birthYear = vm.birthYears[pos]; showYear() }
        if (s.heightCm > 0) b.etHeight.setText(s.heightCm.toString())
        if (s.weightKg > 0) b.etWeight.setText(s.weightKg.toString().removeSuffix(".0"))

        b.btnSave.button.setOnClickListener { save() }
        collectWhileStarted(vm.state) { st ->
            b.btnSave.setLoading(st.saving, R.string.action_save)
            b.error.show(st.sheetErrorText ?: st.sheetErrorRes?.let(::getString))
            if (st.savedCount > startCount) dismiss()
        }
    }

    private fun showYear() {
        b.etBirthYear.setText(birthYear.toString(), false)
        b.birthYearLayout.helperText = getString(R.string.age_years, java.time.Year.now().value - birthYear)
    }

    private fun save() {
        b.root.hideKeyboard()
        val name = b.etName.text.toString()
        val email = b.etEmail.text.toString()
        val phone = b.etPhone.text.toString()
        val height = b.etHeight.text.toString().toIntOrNull() ?: 0
        val weight = b.etWeight.text.toString().replace(',', '.').toFloatOrNull() ?: 0f
        b.nameLayout.error = if (name.isBlank()) getString(R.string.error_required) else null
        b.emailLayout.error = if (!Validators.isEmail(email)) getString(R.string.error_email) else null
        b.phoneLayout.error = if (!Validators.isPhoneOrEmpty(phone)) getString(R.string.error_phone) else null
        b.heightLayout.error = if (b.etHeight.text.isNullOrBlank() || height in 50..250) null else getString(R.string.error_height)
        b.weightLayout.error = if (b.etWeight.text.isNullOrBlank() || weight in 20f..300f) null else getString(R.string.error_weight)
        if (listOf(b.nameLayout, b.emailLayout, b.phoneLayout, b.heightLayout, b.weightLayout).any { it.error != null }) return
        val gender = when (b.genderGroup.checkedButtonId) { R.id.btnFemale -> "female"; R.id.btnMale -> "male"; else -> "" }
        vm.savePersonal(name, email, phone, gender, birthYear, height, weight)
    }

    override fun onDestroyView() { super.onDestroyView(); _b = null }

    companion object { const val TAG = "edit_personal" }
}

/** Chronic conditions or drug allergies, with the same chips as registration. */
class EditHealthListSheet : BottomSheetDialogFragment() {
    private var _b: SheetEditHealthListBinding? = null
    private val b get() = _b!!
    private val vm: ProfileViewModel by viewModels({ requireParentFragment() })
    private var startCount = -1

    private val kind get() = HealthList.valueOf(requireArguments().getString(ARG_KIND)!!)
    private val options get() = if (kind == HealthList.CONDITIONS) HealthOptions.conditions else HealthOptions.allergies

    private lateinit var selected: MutableSet<String>
    private lateinit var custom: MutableSet<String>

    override fun getTheme() = R.style.ThemeOverlay_MediTrack_BottomSheet

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = SheetEditHealthListBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        vm.clearSheetError()
        val s = vm.state.value
        startCount = s.savedCount
        val conditions = kind == HealthList.CONDITIONS
        b.title.setText(if (conditions) R.string.register_conditions_title else R.string.register_allergies_title)
        b.subtitle.setText(if (conditions) R.string.register_conditions_subtitle else R.string.register_allergies_subtitle)
        b.otherLayout.hint = getString(if (conditions) R.string.add_other_condition_hint else R.string.add_other_allergy_hint)

        val split = HealthChipPicker.split(if (conditions) s.conditions else s.allergies, options)
        selected = split.first
        custom = split.second
        HealthChipPicker.setup(requireContext(), b.chips, b.otherLayout, b.etOther, options, selected, custom)

        b.btnSave.button.setOnClickListener {
            b.root.hideKeyboard()
            // a name still typed in the box counts too
            b.etOther.text?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { custom += it }
            vm.saveList(kind, (selected + custom).toList())
        }
        collectWhileStarted(vm.state) { st ->
            b.btnSave.setLoading(st.saving, R.string.action_save)
            b.error.show(st.sheetErrorText ?: st.sheetErrorRes?.let(::getString))
            if (st.savedCount > startCount) dismiss()
        }
    }

    override fun onDestroyView() { super.onDestroyView(); _b = null }

    companion object {
        const val TAG = "edit_health_list"
        private const val ARG_KIND = "kind"
        fun newInstance(kind: HealthList) = EditHealthListSheet().apply { arguments = bundleOf(ARG_KIND to kind.name) }
    }
}
