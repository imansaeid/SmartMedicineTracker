package com.medicineapp.ui.history

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.medicineapp.R
import com.medicineapp.databinding.FragmentHistoryBinding
import com.medicineapp.databinding.ItemCalendarDayBinding
import com.medicineapp.domain.DoseStatus
import com.medicineapp.ui.common.Formatters
import com.medicineapp.ui.common.show
import com.medicineapp.ui.home.DoseActionSheet
import com.medicineapp.ui.home.TodayAdapter
import com.medicineapp.util.collectWhileStarted
import com.medicineapp.util.snack
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields

/** Monthly calendar (green = all taken, red = a dose missed) and the doses of the chosen day. */
class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!
    private val vm: HistoryViewModel by viewModels()

    private lateinit var dayAdapter: TodayAdapter
    private val calendar = CalendarAdapter { vm.select(it) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val locale = resources.configuration.locales[0]
        val firstDay = WeekFields.of(locale).firstDayOfWeek
        calendar.firstDay = firstDay

        // weekday initials, starting on the locale's first day (Monday in TR, Saturday/Sunday in AR…)
        binding.weekdays.removeAllViews()
        repeat(7) { i ->
            val tv = TextView(requireContext())
            tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            tv.gravity = android.view.Gravity.CENTER
            tv.setTextAppearance(R.style.TextAppearance_MediTrack_Overline)
            tv.text = firstDay.plus(i.toLong()).getDisplayName(TextStyle.SHORT, locale)
            binding.weekdays.addView(tv)
        }

        binding.grid.layoutManager = GridLayoutManager(requireContext(), 7)
        binding.grid.adapter = calendar
        binding.grid.itemAnimator = null

        dayAdapter = TodayAdapter(pastDay = { vm.state.value.selected.isBefore(LocalDate.now()) }) { dose ->
            val s = vm.state.value
            if (s.selected.isAfter(LocalDate.now()) || dose.status == DoseStatus.TAKEN) return@TodayAdapter
            DoseActionSheet.show(requireContext(), dose) { taken -> vm.mark(dose, taken) }
        }
        binding.dayList.layoutManager = LinearLayoutManager(requireContext())
        binding.dayList.adapter = dayAdapter

        binding.btnPrev.setOnClickListener { vm.showMonth(vm.state.value.month.minusMonths(1)) }
        binding.btnNext.setOnClickListener { vm.showMonth(vm.state.value.month.plusMonths(1)) }
        binding.swipe.setColorSchemeResources(R.color.primary)
        binding.swipe.setProgressBackgroundColorSchemeResource(R.color.surface)
        binding.swipe.setOnRefreshListener { vm.refresh() }

        buildLegend()
        binding.statAdherence.label.setText(R.string.stat_adherence)
        binding.statTaken.label.setText(R.string.stat_taken)
        binding.statMissed.label.setText(R.string.stat_missed)

        collectWhileStarted(vm.state) { render(it) }
        collectWhileStarted(vm.messages) { snack(it) }
    }

    private fun render(s: HistoryUiState) {
        val ctx = requireContext()
        val locale = resources.configuration.locales[0]
        binding.loading.isVisible = s.loading
        binding.swipe.isRefreshing = s.refreshing
        binding.error.show(s.errorRes?.let(::getString))

        binding.monthLabel.text = s.month.format(
            DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMMyyyy"), locale)
        )
        binding.btnNext.isEnabled = s.month.isBefore(YearMonth.now().plusMonths(1))

        binding.statAdherence.value.text = s.adherence?.let { "%d%%".format(locale, it) } ?: "—"
        binding.statTaken.value.text = "%d".format(locale, s.monthTaken)
        binding.statMissed.value.text = "%d".format(locale, s.monthMissed)
        binding.statMissed.value.setTextColor(
            ContextCompat.getColor(ctx, if (s.monthMissed > 0) R.color.high_fg else R.color.text_primary)
        )

        calendar.submit(s.month, s.days, s.selected)

        binding.dayTitle.text = if (s.selected == LocalDate.now()) getString(R.string.home_today)
            else Formatters.longDate(ctx, s.selected)
        val taken = s.dayDoses.count { it.status == DoseStatus.TAKEN }
        binding.daySummary.text = if (s.dayDoses.isEmpty()) getString(R.string.history_day_empty)
            else getString(R.string.history_day_summary, taken, s.dayDoses.size)
        binding.dayCard.isVisible = s.dayDoses.isNotEmpty()
        dayAdapter.submitList(s.dayDoses)
        dayAdapter.notifyItemRangeChanged(0, s.dayDoses.size) // "Late" vs "Not logged" depends on the day
    }

    private fun buildLegend() {
        binding.legend.removeAllViews()
        listOf(
            R.string.legend_all_taken to R.color.success_fg,
            R.string.legend_missed to R.color.high_fg,
            R.string.legend_partial to R.color.medium_fg
        ).forEach { (text, color) ->
            val tv = layoutInflater.inflate(R.layout.item_legend, binding.legend, false) as TextView
            tv.setText(text)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                tv, ColorStateList.valueOf(ContextCompat.getColor(requireContext(), color))
            )
            binding.legend.addView(tv)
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

/** 7-column month grid. Leading empty cells align day 1 with the locale's week start. */
private class CalendarAdapter(private val onPick: (LocalDate) -> Unit) : RecyclerView.Adapter<CalendarAdapter.Holder>() {
    class Holder(val b: ItemCalendarDayBinding) : RecyclerView.ViewHolder(b.root)

    var firstDay: DayOfWeek = DayOfWeek.MONDAY
    private var month: YearMonth = YearMonth.now()
    private var states: Map<LocalDate, DayState> = emptyMap()
    private var selected: LocalDate = LocalDate.now()
    private var offset = 0

    fun submit(month: YearMonth, states: Map<LocalDate, DayState>, selected: LocalDate) {
        this.month = month
        this.states = states
        this.selected = selected
        offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
        notifyDataSetChanged()
    }

    override fun getItemCount() = offset + month.lengthOfMonth()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemCalendarDayBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val num = holder.b.num
        val ctx = num.context
        if (position < offset) {
            num.visibility = View.INVISIBLE
            return
        }
        num.visibility = View.VISIBLE
        val date = month.atDay(position - offset + 1)
        val locale = ctx.resources.configuration.locales[0]
        num.text = "%d".format(locale, date.dayOfMonth)
        val state = states[date] ?: DayState.NONE
        val isSelected = date == selected
        val isToday = date == LocalDate.now()

        val (bg, fg) = when {
            isSelected -> R.color.primary to R.color.on_primary
            state == DayState.ALL_TAKEN -> R.color.success_bg to R.color.success_fg
            state == DayState.MISSED -> R.color.missed_bg to R.color.missed_fg
            state == DayState.PARTIAL -> R.color.medium_bg to R.color.medium_fg
            state == DayState.FUTURE -> R.color.transparent to R.color.text_tertiary
            else -> R.color.transparent to R.color.text_primary
        }
        if (isToday && !isSelected) {
            num.setBackgroundResource(R.drawable.bg_day_today)
            num.backgroundTintList = null
            if (bg != R.color.transparent) {
                num.setBackgroundResource(R.drawable.bg_day)
                num.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
            }
        } else {
            num.setBackgroundResource(R.drawable.bg_day)
            num.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bg))
        }
        num.setTextColor(ContextCompat.getColor(ctx, fg))

        val stateLabel = when (state) {
            DayState.ALL_TAKEN -> ctx.getString(R.string.legend_all_taken)
            DayState.MISSED -> ctx.getString(R.string.legend_missed)
            DayState.PARTIAL -> ctx.getString(R.string.legend_partial)
            else -> ""
        }
        num.contentDescription = listOf(Formatters.longDate(ctx, date), stateLabel).filter { it.isNotEmpty() }.joinToString(", ")
        num.isSelected = isSelected
        num.setOnClickListener { onPick(date) }
    }
}
