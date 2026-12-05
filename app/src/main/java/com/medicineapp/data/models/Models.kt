package com.medicineapp.data.models

import com.google.gson.annotations.SerializedName

// ─── Auth ────────────────────────────────────────────
data class RegisterRequest(
    val name: String,
    val email: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class AuthResponse(
    val token: String?,
    @SerializedName("user_id") val userId: Int?,
    val username: String?,
    val name: String?,
    val message: String?,
    val error: String?
)

data class UpdateProfileRequest(
    val name: String? = null,
    val email: String? = null
)

// ─── Medicine catalog ────────────────────────────────
data class Medicine(
    @SerializedName("catalog_id") val catalogId: Int,
    val name: String,
    @SerializedName("active_ingredient") val activeIngredient: String?,
    val strength: String?,
    val form: String?,
    val description: String?,
    @SerializedName("conflicts_with") val conflictsWith: String?,
    @SerializedName("interaction_severity") val interactionSeverity: String?,
    @SerializedName("interaction_description") val interactionDescription: String?
)

// ─── User medicine ───────────────────────────────────
data class AddMedicineRequest(
    val catalog: Int,
    val dosage: String?,
    val instructions: String?,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date") val endDate: String?,
    @SerializedName("duration_type") val durationType: String?,
    /** true = the user saw the warning and chose "Add anyway" */
    val confirmed: Boolean = false
)

data class UpdateMedicineRequest(
    val dosage: String? = null,
    val instructions: String? = null,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("duration_type") val durationType: String? = null
)

data class UserMedicine(
    @SerializedName("medicine_id") val medicineId: Int,
    @SerializedName("user_id") val userId: Int,
    @SerializedName("catalog") val catalogId: Int,
    val dosage: String?,
    val instructions: String?,
    @SerializedName("start_date") val startDate: String,
    @SerializedName("end_date") val endDate: String?,
    @SerializedName("duration_type") val durationType: String?,
    @SerializedName("medicine_name") val medicineName: String?,
    @SerializedName("medicine_form") val medicineForm: String?,
    @SerializedName("medicine_strength") val medicineStrength: String?
)

/**
 * Answer of POST medicines/add/.
 * 201 → allowed = true (warning/severity/allergy filled when there is a non-blocking risk)
 * 409 → allowed = false, requiresConfirmation = true (High interaction or allergy)
 */
data class AddMedicineResponse(
    val allowed: Boolean?,
    @SerializedName("requires_confirmation") val requiresConfirmation: Boolean?,
    val reason: String?,
    val message: String?,
    val error: String?,
    val warning: Boolean?,
    val severity: String?,
    val description: String?,
    val allergy: String?,
    val data: UserMedicine?
)

// ─── Interactions ────────────────────────────────────
data class InteractionResponse(
    @SerializedName("has_conflict") val hasConflict: Boolean,
    val severity: String?,
    val description: String?
)

data class InteractionCountResponse(
    @SerializedName("interaction_count") val interactionCount: Int
)

// ─── Schedule ────────────────────────────────────────
data class AddScheduleRequest(
    val medicine: Int,
    @SerializedName("time_of_day") val timeOfDay: String,
    @SerializedName("repeat_type") val repeatType: String?,
    @SerializedName("days_of_week") val daysOfWeek: String?,
    val enabled: Boolean = true
)

data class MedicineSchedule(
    @SerializedName("schedule_id") val scheduleId: Int,
    val medicine: Int,
    @SerializedName("time_of_day") val timeOfDay: String,
    @SerializedName("repeat_type") val repeatType: String?,
    @SerializedName("days_of_week") val daysOfWeek: String?,
    val enabled: Boolean
)

// ─── Doses ───────────────────────────────────────────
data class MarkDoseRequest(
    @SerializedName("medicine_id") val medicineId: Int,
    @SerializedName("scheduled_time") val scheduledTime: String,
    val taken: Boolean = true
)

data class MarkDoseResponse(
    val message: String?,
    @SerializedName("log_id") val logId: Int?,
    val taken: Boolean?,
    val error: String?
)

data class DoseLog(
    @SerializedName("log_id") val logId: Int,
    @SerializedName("user_id") val userId: Int,
    val medicine: Int,
    @SerializedName("scheduled_time") val scheduledTime: String,
    val taken: Boolean,
    @SerializedName("taken_at") val takenAt: String?
)

/** One day of GET doses/summary/?month=YYYY-MM (status: "green" | "red") */
data class DoseDaySummary(
    val date: String,
    val taken: Int,
    @SerializedName("not_taken") val notTaken: Int,
    val status: String
)

// ─── Health profile ──────────────────────────────────
data class ChronicDisease(
    @SerializedName("disease_id") val diseaseId: Int,
    @SerializedName("disease_name") val diseaseName: String
)

data class SaveDiseasesRequest(val diseases: List<String>)

data class SaveDiseasesResponse(
    val message: String?,
    val diseases: List<ChronicDisease>?
)

data class DrugAllergy(
    @SerializedName("allergy_id") val allergyId: Int,
    @SerializedName("allergy_name") val allergyName: String
)

data class SaveAllergiesRequest(val allergies: List<String>)

data class SaveAllergiesResponse(
    val message: String?,
    val allergies: List<DrugAllergy>?
)

data class SafetyProfile(val active: Boolean)

// ─── AI (Gemini) ─────────────────────────────────────
data class IdentifyRequest(@SerializedName("scanned_text") val scannedText: String)

data class IdentifyResponse(
    val standardName: String?,
    val activeIngredient: String?,
    val confidence: String?
)

data class AiSaveRequest(
    val name: String,
    @SerializedName("active_ingredient") val activeIngredient: String,
    val strength: String? = null,
    val form: String? = null,
    val description: String? = null
)

data class AiSaveResponse(
    @SerializedName("catalog_id") val catalogId: Int,
    val name: String,
    val created: Boolean
)

// ─── Misc ────────────────────────────────────────────
data class DeviceTokenRequest(
    val token: String,
    @SerializedName("device_type") val deviceType: String = "android"
)

data class GenericResponse(
    val message: String?,
    val error: String?
)
