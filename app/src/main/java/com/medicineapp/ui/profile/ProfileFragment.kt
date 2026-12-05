package com.medicineapp.ui.profile

import android.app.AlarmManager
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.medicineapp.BuildConfig
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.FragmentProfileBinding
import com.medicineapp.databinding.ItemSettingsRowBinding
import com.medicineapp.ui.MainActivity
import com.medicineapp.ui.common.HealthChipPicker
import com.medicineapp.ui.common.ServerDialog
import com.medicineapp.ui.common.SettingsDialogs
import com.medicineapp.ui.common.show
import com.medicineapp.util.HealthOptions
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.snack

/** Editable health profile (completion ring, safety profile, conditions, allergies, body) + settings. */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private val vm: ProfileViewModel by viewModels()
    private var bindingSwitch = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.ring.setThicknessDp(6f)
        binding.btnEditProfile.setOnClickListener { EditPersonalSheet().show(childFragmentManager, EditPersonalSheet.TAG) }
        binding.safetySwitch.setOnCheckedChangeListener { _, checked -> if (!bindingSwitch) vm.setSafety(checked) }
        binding.safetyCard.setOnClickListener { binding.safetySwitch.toggle() }

        setupRow(binding.rowConditions, R.drawable.ic_heart_pulse, R.string.row_conditions) {
            EditHealthListSheet.newInstance(HealthList.CONDITIONS).show(childFragmentManager, EditHealthListSheet.TAG)
        }
        setupRow(binding.rowAllergies, R.drawable.ic_allergy, R.string.row_allergies) {
            EditHealthListSheet.newInstance(HealthList.ALLERGIES).show(childFragmentManager, EditHealthListSheet.TAG)
        }
        setupRow(binding.rowBody, R.drawable.ic_user, R.string.row_body) {
            EditPersonalSheet().show(childFragmentManager, EditPersonalSheet.TAG)
        }
        setupRow(binding.rowAbout, R.drawable.ic_calendar, R.string.row_about) {
            EditPersonalSheet().show(childFragmentManager, EditPersonalSheet.TAG)
        }

        setupRow(binding.rowLanguage, R.drawable.ic_globe, R.string.settings_language) {
            SettingsDialogs.chooseLanguage(requireContext())
        }
        setupRow(binding.rowTheme, R.drawable.ic_moon, R.string.settings_theme) {
            SettingsDialogs.chooseTheme(requireContext())
        }
        setupRow(binding.rowNotifications, R.drawable.ic_bell, R.string.settings_notifications) { openNotificationSettings() }
        setupRow(binding.rowAlarms, R.drawable.ic_clock, R.string.settings_alarms) { openAlarmSettings() }
        setupRow(binding.rowServer, R.drawable.ic_server, R.string.server_dialog_title) {
            ServerDialog.show(requireContext()) {
                bindSettings()
                snack(R.string.server_saved)
            }
        }

        binding.btnLogout.setOnClickListener {
            SettingsDialogs.confirmLogout(requireContext()) { (activity as? MainActivity)?.logout() }
        }
        binding.version.text = getString(R.string.app_version, BuildConfig.VERSION_NAME)

        binding.swipe.setColorSchemeResources(R.color.primary)
        binding.swipe.setProgressBackgroundColorSchemeResource(R.color.surface)
        binding.swipe.setOnRefreshListener { vm.refresh() }

        collectWhileStarted(vm.state) { render(it) }
        collectWhileStarted(vm.messages) { snack(it) }
    }

    private fun render(s: ProfileUiState) {
        val ctx = requireContext()
        binding.swipe.isRefreshing = s.refreshing
        binding.error.show(s.errorRes?.let(::getString))

        binding.name.text = s.name
        binding.email.text = s.email
        binding.avatar.text = s.name.trim().firstOrNull()?.uppercase() ?: "?"
        binding.facts.text = listOfNotNull(
            genderLabel(s.gender),
            s.age?.let { getString(R.string.age_years, it) }
        ).joinToString(" · ")
        binding.facts.isVisible = binding.facts.text.isNotEmpty()

        binding.ring.setProgress(s.completion / 100f)
        binding.percent.text = getString(R.string.percent, s.completion)
        binding.ringBox.contentDescription = getString(R.string.profile_completion_a11y, s.completion)
        binding.completionHint.text = s.nextMissing?.let { getString(R.string.profile_completion_hint, getString(it)) }
            ?: getString(R.string.profile_completion_done)

        // Safety profile
        bindingSwitch = true
        binding.safetySwitch.isChecked = s.safetyActive
        bindingSwitch = false
        binding.safetyTitle.setText(if (s.safetyActive) R.string.safety_on_title else R.string.safety_off_title)
        binding.safetyDesc.setText(if (s.safetyActive) R.string.safety_on_desc else R.string.safety_off_desc)
        val (bg, fg) = if (s.safetyActive) R.color.success_bg to R.color.success_fg else R.color.medium_bg to R.color.medium_fg
        binding.safetyIcon.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
        binding.safetyIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, fg))

        // Health rows
        binding.rowConditions.value.text = listValue(s.conditions, s.conditionsReviewed, HealthOptions.conditions)
        binding.rowAllergies.value.text = listValue(s.allergies, s.allergiesReviewed, HealthOptions.allergies)
        binding.rowBody.value.text = if (s.heightCm > 0 && s.weightKg > 0) {
            val locale = resources.configuration.locales[0]
            "${s.heightCm} cm · ${s.weightKg.toString().removeSuffix(".0")} kg · " +
                getString(R.string.bmi, "%.1f".format(locale, s.bmi))
        } else getString(R.string.value_not_set)
        binding.rowAbout.value.text = listOfNotNull(genderLabel(s.gender), s.age?.let { getString(R.string.age_years, it) })
            .joinToString(" · ").ifEmpty { getString(R.string.value_not_set) }

        bindSettings()
    }

    private fun listValue(names: List<String>, reviewed: Boolean, options: List<com.medicineapp.util.HealthOption>) = when {
        names.isNotEmpty() -> HealthChipPicker.summary(requireContext(), names, options)
        reviewed -> getString(R.string.value_none)
        else -> getString(R.string.value_not_set)
    }

    private fun genderLabel(g: String) = when (g) {
        "female" -> getString(R.string.gender_female)
        "male" -> getString(R.string.gender_male)
        else -> null
    }

    private fun bindSettings() {
        val b = _binding ?: return
        val ctx = requireContext()
        b.rowLanguage.value.text = SettingsDialogs.languageLabel(ctx)
        b.rowTheme.value.text = SettingsDialogs.themeLabel(ctx)
        b.rowServer.value.text = MediTrackApp.graph.prefs.serverUrl.removePrefix("http://").removePrefix("https://").removeSuffix("/")
        val notifOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        b.rowNotifications.value.setText(if (notifOn) R.string.settings_on else R.string.settings_off)
        b.rowNotifications.value.setTextColor(ContextCompat.getColor(ctx, if (notifOn) R.color.text_secondary else R.color.high_fg))
        // Exact alarms (Android 12+): without them reminders may come a few minutes late
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val needsAlarm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarms.canScheduleExactAlarms()
        b.rowAlarms.root.isVisible = needsAlarm
        b.rowAlarms.value.setText(R.string.settings_alarms_off)
        b.rowAlarms.value.setTextColor(ContextCompat.getColor(ctx, R.color.high_fg))
    }

    private fun setupRow(row: ItemSettingsRowBinding, icon: Int, title: Int, onClick: () -> Unit) {
        row.icon.setImageResource(icon)
        row.title.setText(title)
        row.root.setOnClickListener { onClick() }
    }

    private fun openNotificationSettings() {
        val ctx = requireContext()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
        }
        runCatching { startActivity(intent) }
    }

    private fun openAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", requireContext().packageName, null)))
        }
    }

    override fun onResume() {
        super.onResume()
        bindSettings() // the user may come back from system settings
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
