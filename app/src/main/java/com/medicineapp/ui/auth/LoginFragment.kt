package com.medicineapp.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.medicineapp.R
import com.medicineapp.databinding.FragmentLoginBinding
import com.medicineapp.ui.common.ServerDialog
import com.medicineapp.ui.common.setLoading
import com.medicineapp.ui.common.show
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.hideKeyboard
import com.medicineapp.util.snack

class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LoginViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnLogin.button.setText(R.string.login_button)
        binding.btnLogin.button.setOnClickListener { submit() }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { submit(); true } else false
        }
        binding.btnGoRegister.setOnClickListener { findNavController().navigate(R.id.toRegister) }
        binding.btnServer.setOnClickListener {
            ServerDialog.show(requireContext()) { snack(R.string.server_saved) }
        }

        collectWhileStarted(viewModel.state) { state ->
            binding.btnLogin.setLoading(state.loading, R.string.login_button)
            binding.emailLayout.error = state.emailError?.let(::getString)
            binding.passwordLayout.error = state.passwordError?.let(::getString)
            binding.error.show(state.errorRes?.let(::getString) ?: state.serverError)
        }
        collectWhileStarted(viewModel.loggedIn) {
            findNavController().navigate(R.id.toHome)
        }
    }

    private fun submit() {
        binding.root.hideKeyboard()
        viewModel.login(binding.etEmail.text.toString(), binding.etPassword.text.toString())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
