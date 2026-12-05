package com.medicineapp.ui.common

import android.content.Context
import android.view.inputmethod.EditorInfo
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.medicineapp.R
import com.medicineapp.util.HealthOption

/**
 * Chip picker for chronic conditions / allergies: suggestions, custom entries (with ×) and "None of these".
 * Used by registration and by the profile edit sheet. [selected] and [custom] are updated in place.
 */
object HealthChipPicker {

    fun setup(
        context: Context,
        group: ChipGroup,
        otherLayout: TextInputLayout,
        otherInput: TextInputEditText,
        options: List<HealthOption>,
        selected: MutableSet<String>,
        custom: MutableSet<String>
    ) {
        group.removeAllViews()
        lateinit var noneChip: Chip

        fun refreshNone() {
            noneChip.isChecked = selected.isEmpty() && custom.isEmpty()
        }

        options.forEach { option ->
            group.addView(makeChip(context, context.getString(option.label), option.key in selected) { checked ->
                if (checked) selected += option.key else selected -= option.key
                refreshNone()
            })
        }

        fun addCustomChip(name: String) {
            val chip = makeChip(context, name, true) { }
            chip.isCloseIconVisible = true
            chip.closeIconContentDescription = context.getString(R.string.action_delete) + " " + name
            chip.isCheckable = false
            chip.setChipBackgroundColorResource(R.color.primary_container)
            chip.setOnCloseIconClickListener {
                custom -= name
                group.removeView(chip)
                refreshNone()
            }
            group.addView(chip, group.childCount - 1) // before "None"
        }

        noneChip = makeChip(context, context.getString(R.string.none_of_these), false) { checked ->
            if (checked) {
                selected.clear()
                custom.clear()
                for (i in group.childCount - 1 downTo 0) {
                    val chip = group.getChildAt(i) as Chip
                    if (chip === noneChip) continue
                    if (chip.isCloseIconVisible) group.removeView(chip) else chip.isChecked = false
                }
            }
        }
        group.addView(noneChip)
        custom.forEach { addCustomChip(it) }
        refreshNone()

        fun addFromInput() {
            val name = otherInput.text.toString().trim().lowercase()
            if (name.isEmpty()) return
            val known = options.firstOrNull { it.key == name || context.getString(it.label).equals(name, true) }
            if (known != null) {
                selected += known.key
                (group.getChildAt(options.indexOf(known)) as Chip).isChecked = true
            } else if (custom.add(name)) {
                addCustomChip(name)
            }
            otherInput.text = null
            refreshNone()
        }
        otherLayout.setEndIconOnClickListener { addFromInput() }
        otherInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { addFromInput(); true } else false
        }
    }

    /** Splits names from the server into known suggestion keys and custom names. */
    fun split(names: List<String>, options: List<HealthOption>): Pair<MutableSet<String>, MutableSet<String>> {
        val keys = options.map { it.key }.toSet()
        val lower = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return lower.filter { it in keys }.toMutableSet() to lower.filter { it !in keys }.toMutableSet()
    }

    /** "Diabetes, Asthma" in the user's language. */
    fun summary(context: Context, names: List<String>, options: List<HealthOption>): String =
        names.joinToString(", ") { n ->
            options.firstOrNull { it.key == n.lowercase() }?.let { context.getString(it.label) }
                ?: n.replaceFirstChar { it.titlecase() }
        }

    private fun makeChip(context: Context, text: String, checked: Boolean, onChange: (Boolean) -> Unit): Chip =
        Chip(context).apply {
            this.text = text
            isCheckable = true
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }
}
