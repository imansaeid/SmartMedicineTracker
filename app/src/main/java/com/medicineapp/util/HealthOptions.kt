package com.medicineapp.util

import androidx.annotation.StringRes
import com.medicineapp.R

/**
 * Suggested chronic conditions and allergies.
 * [key] is what we send to the server (English, lower case), [label] is shown in the user's language.
 */
data class HealthOption(val key: String, @StringRes val label: Int)

object HealthOptions {
    val conditions = listOf(
        HealthOption("diabetes", R.string.condition_diabetes),
        HealthOption("hypertension", R.string.condition_hypertension),
        HealthOption("heart disease", R.string.condition_heart_disease),
        HealthOption("asthma", R.string.condition_asthma),
        HealthOption("copd", R.string.condition_copd),
        HealthOption("kidney disease", R.string.condition_kidney_disease),
        HealthOption("liver disease", R.string.condition_liver_disease),
        HealthOption("thyroid disorder", R.string.condition_thyroid),
        HealthOption("high cholesterol", R.string.condition_high_cholesterol),
        HealthOption("epilepsy", R.string.condition_epilepsy),
        HealthOption("stomach ulcer", R.string.condition_stomach_ulcer),
        HealthOption("pregnancy", R.string.condition_pregnancy),
    )

    val allergies = listOf(
        HealthOption("penicillin", R.string.allergy_penicillin),
        HealthOption("aspirin", R.string.allergy_aspirin),
        HealthOption("ibuprofen", R.string.allergy_ibuprofen),
        HealthOption("sulfa", R.string.allergy_sulfa),
        HealthOption("codeine", R.string.allergy_codeine),
        HealthOption("cephalosporin", R.string.allergy_cephalosporin),
        HealthOption("paracetamol", R.string.allergy_paracetamol),
        HealthOption("lactose", R.string.allergy_lactose),
    )

    fun labelFor(key: String, options: List<HealthOption>): Int? =
        options.firstOrNull { it.key == key }?.label
}
