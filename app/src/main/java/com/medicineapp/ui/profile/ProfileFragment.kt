package com.medicineapp.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.FragmentProfileBinding
import com.medicineapp.databinding.ItemSettingsRowBinding
import com.medicineapp.ui.MainActivity
import com.medicineapp.ui.common.ServerDialog
import com.medicineapp.ui.common.SettingsDialogs
import com.medicineapp.util.snack

/** Account card + settings. The editable health profile is added in Phase 9. */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!
    private val session get() = MediTrackApp.graph.session

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.name.text = session.name
        binding.email.text = session.email
        binding.avatar.text = session.name.trim().firstOrNull()?.uppercase() ?: "?"

        bindRow(binding.rowLanguage, R.drawable.ic_globe, R.string.settings_language,
            SettingsDialogs.languageLabel(requireContext())) { SettingsDialogs.chooseLanguage(requireContext()) }
        bindRow(binding.rowTheme, R.drawable.ic_moon, R.string.settings_theme,
            SettingsDialogs.themeLabel(requireContext())) { SettingsDialogs.chooseTheme(requireContext()) }
        bindRow(binding.rowServer, R.drawable.ic_server, R.string.server_dialog_title,
            MediTrackApp.graph.prefs.serverUrl.removePrefix("http://").removeSuffix("/")) {
            ServerDialog.show(requireContext()) {
                binding.rowServer.value.text = MediTrackApp.graph.prefs.serverUrl.removePrefix("http://").removeSuffix("/")
                snack(R.string.server_saved)
            }
        }

        binding.btnLogout.setOnClickListener {
            SettingsDialogs.confirmLogout(requireContext()) { (activity as? MainActivity)?.logout() }
        }
    }

    private fun bindRow(row: ItemSettingsRowBinding, icon: Int, title: Int, value: String, onClick: () -> Unit) {
        row.icon.setImageResource(icon)
        row.title.setText(title)
        row.value.text = value
        row.root.setOnClickListener { onClick() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
