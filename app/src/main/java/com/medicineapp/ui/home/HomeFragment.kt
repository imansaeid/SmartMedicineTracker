package com.medicineapp.ui.home

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.FragmentHomeBinding
import com.medicineapp.domain.DoseStatus
import com.medicineapp.ui.MainActivity
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.show
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.snack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val vm: HomeViewModel by viewModels()
    private lateinit var adapter: TodayAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupHeader()

        adapter = TodayAdapter { dose ->
            DoseActionSheet.show(requireContext(), dose) { taken -> vm.mark(dose, taken) }
        }
        binding.todayList.layoutManager = LinearLayoutManager(requireContext())
        binding.todayList.adapter = adapter
        binding.todayList.addItemDecoration(
            DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL).apply {
                ContextCompat.getDrawable(requireContext(), R.drawable.divider_row)?.let(::setDrawable)
            }
        )

        binding.swipe.setColorSchemeResources(R.color.primary)
        binding.swipe.setProgressBackgroundColorSchemeResource(R.color.surface)
        binding.swipe.setOnRefreshListener { vm.refresh() }

        binding.avatar.setOnClickListener { selectTab(R.id.profileFragment) }
        binding.btnCalendar.setOnClickListener { selectTab(R.id.historyFragment) }
        binding.btnInteractions.setOnClickListener { selectTab(R.id.medicinesFragment) }
        binding.safetyBadge.setOnClickListener { selectTab(R.id.profileFragment) }
        binding.btnStateAction.setOnClickListener { (activity as? MainActivity)?.openAddMedicine() }
        binding.cardScan.setOnClickListener { findNavController().navigate(R.id.toScanInfo) }
        binding.cardAddMedicine.setOnClickListener { (activity as? MainActivity)?.openAddMedicine() }

        collectWhileStarted(vm.state) { render(it) }
        collectWhileStarted(vm.messages) { snack(it) }

        // Keep "in 25 min" / "late" texts fresh while the screen is open
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(60_000)
                    render(vm.state.value)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Medicines may have been added or changed on another screen
        if (!vm.state.value.loading) vm.reloadQuietly()
    }

    private fun setupHeader() {
        val session = MediTrackApp.graph.session
        val firstName = session.name.trim().substringBefore(' ').ifEmpty { session.name }
        val hour = LocalTime.now().hour
        val greeting = when {
            hour < 12 -> R.string.greeting_morning
            hour < 18 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
        binding.date.text = Formatters.longDate(requireContext(), LocalDate.now())
        binding.greeting.text = getString(greeting, firstName)
        binding.avatar.text = firstName.firstOrNull()?.uppercase() ?: "?"
    }

    private fun render(s: HomeUiState) {
        val b = _binding ?: return
        b.loading.isVisible = s.loading
        b.content.isVisible = !s.loading
        b.swipe.isRefreshing = s.refreshing
        b.error.show(s.errorRes?.let(::getString))
        if (s.loading) return

        // ── Progress ring ──
        b.ringValue.text = "${s.taken}/${s.total}"
        b.ring.setProgress(if (s.total == 0) 0f else s.taken.toFloat() / s.total)
        b.ringBox.contentDescription = getString(R.string.home_progress_a11y, s.taken, s.total)
        b.ringBox.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        val left = s.total - s.answered
        val lines = mutableListOf(
            when {
                s.total == 0 -> getString(R.string.home_no_doses_today)
                left == 0 -> getString(R.string.home_all_taken)
                else -> resources.getQuantityString(R.plurals.home_doses_left, left, left)
            }
        )
        if (s.streakDays > 1) lines += resources.getQuantityString(R.plurals.home_streak, s.streakDays, s.streakDays)
        b.progressText.text = lines.joinToString(" ")

        // ── Safety badge ──
        b.safetyBadge.isVisible = s.safetyActive != null && s.hasMedicines
        if (s.safetyActive != null) {
            val active = s.safetyActive
            val fg = ContextCompat.getColor(requireContext(), if (active) R.color.success_fg else R.color.medium_fg)
            val bg = ContextCompat.getColor(requireContext(), if (active) R.color.success_bg else R.color.medium_bg)
            b.safetyBadge.setText(if (active) R.string.safety_active else R.string.safety_limited)
            b.safetyBadge.setTextColor(fg)
            b.safetyBadge.backgroundTintList = ColorStateList.valueOf(bg)
            val icon = ContextCompat.getDrawable(requireContext(), if (active) R.drawable.ic_shield_check else R.drawable.ic_alert)?.mutate()
            icon?.setTint(fg)
            icon?.setBounds(0, 0, 16.dpPx(), 16.dpPx())
            b.safetyBadge.setCompoundDrawablesRelative(icon, null, null, null)
        }

        // ── Interactions between current medicines ──
        b.interactionCard.isVisible = s.interactionCount > 0
        b.interactionText.text = resources.getQuantityString(R.plurals.home_interactions, s.interactionCount, s.interactionCount)

        // ── Next dose / empty / all done ──
        val next = s.nextDose
        b.heroCard.isVisible = next != null
        if (next != null) {
            val now = LocalDateTime.now()
            val at = LocalDateTime.of(LocalDate.now(), next.time)
            val time = Formatters.time(requireContext(), next.time)
            b.heroLabel.text = getString(
                if (next.status == DoseStatus.LATE) R.string.home_late_dose else R.string.home_next_dose, time
            )
            b.heroRelative.text = Formatters.relative(requireContext(), now, at)
            b.heroName.text = next.title
            b.heroDetails.text = TodayAdapter.detailText(requireContext(), next)
            b.btnHeroTaken.setOnClickListener { vm.mark(next, true) }
            b.btnHeroNotTaken.setOnClickListener { vm.mark(next, false) }
        }

        val showEmpty = !s.hasMedicines
        val showDone = s.hasMedicines && next == null && s.total > 0
        b.stateCard.isVisible = showEmpty || showDone
        if (showEmpty) {
            b.stateIcon.setImageResource(R.drawable.ic_pill)
            b.stateTitle.setText(R.string.home_empty_title)
            b.stateDesc.setText(R.string.home_empty_desc)
            b.btnStateAction.isVisible = true
        } else if (showDone) {
            b.stateIcon.setImageResource(R.drawable.ic_check)
            b.stateTitle.setText(R.string.home_all_done_title)
            b.stateDesc.setText(R.string.home_all_done_desc)
            b.btnStateAction.isVisible = false
        }

        // ── Today's list ──
        b.todayHeader.isVisible = s.total > 0
        b.todayCard.isVisible = s.total > 0
        adapter.submitList(s.doses)
    }

    private fun Int.dpPx() = (this * resources.displayMetrics.density).toInt()

    private fun selectTab(id: Int) {
        (activity as? MainActivity)?.selectTab(id) ?: findNavController().navigate(id)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
