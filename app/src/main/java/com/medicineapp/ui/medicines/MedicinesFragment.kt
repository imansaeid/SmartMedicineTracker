package com.medicineapp.ui.medicines

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import com.medicineapp.R
import com.medicineapp.databinding.FragmentMedicinesBinding
import com.medicineapp.ui.MainActivity
import com.medicineapp.util.collectWhileStarted

class MedicinesFragment : Fragment() {

    private var _binding: FragmentMedicinesBinding? = null
    private val binding get() = _binding!!
    private val vm: MedicinesViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentMedicinesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val header = MedicinesHeaderAdapter(onQuery = vm::setQuery, onFilter = vm::setFilter)
        val list = MedicinesAdapter { item ->
            findNavController().navigate(R.id.toMedicineDetail, bundleOf(MedicineDetailFragment.ARG_ID to item.id))
        }
        val empty = EmptyAdapter { (activity as? MainActivity)?.openAddMedicine() }

        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = ConcatAdapter(header, list, empty)
        binding.swipe.setColorSchemeResources(R.color.primary)
        binding.swipe.setProgressBackgroundColorSchemeResource(R.color.surface)
        binding.swipe.setOnRefreshListener { vm.refresh() }

        collectWhileStarted(vm.state) { s ->
            binding.loading.isVisible = s.loading
            binding.list.isVisible = !s.loading
            binding.swipe.isRefreshing = s.refreshing
            if (header.error != s.errorRes?.let(::getString)) header.error = s.errorRes?.let(::getString)
            list.submitList(s.visible)
            empty.content = when {
                s.loading || s.visible.isNotEmpty() || s.errorRes != null -> null
                s.showCompleted -> Triple(R.string.medicines_completed_empty, null, false)
                s.query.isNotBlank() -> Triple(R.string.medicines_empty_title, null, false)
                else -> Triple(R.string.medicines_empty_title, R.string.medicines_empty_desc, true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!vm.state.value.loading) vm.reloadQuietly()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
