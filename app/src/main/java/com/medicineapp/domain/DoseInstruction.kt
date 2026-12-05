package com.medicineapp.domain

import androidx.annotation.StringRes
import com.medicineapp.R

/**
 * Meal instruction of one dose time.
 * The backend keeps one "instructions" text per medicine, so we store the instruction of
 * every dose time there, in time order, separated by commas: "after_meal,before_sleep".
 */
enum class DoseInstruction(val key: String, @StringRes val label: Int) {
    NONE("none", R.string.instruction_none),
    BEFORE_MEAL("before_meal", R.string.instruction_before_meal),
    AFTER_MEAL("after_meal", R.string.instruction_after_meal),
    WITH_MEAL("with_meal", R.string.instruction_with_meal),
    EMPTY_STOMACH("empty_stomach", R.string.instruction_empty_stomach),
    BEFORE_SLEEP("before_sleep", R.string.instruction_before_sleep);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key?.trim() } ?: NONE

        fun decode(text: String?): List<DoseInstruction> =
            text.orEmpty().split(",").filter { it.isNotBlank() }.map { fromKey(it) }

        fun encode(list: List<DoseInstruction>) = list.joinToString(",") { it.key }
    }
}
