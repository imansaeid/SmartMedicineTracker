package com.medicineapp.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.FragmentOnboardingBinding
import com.medicineapp.databinding.ItemOnboardingPageBinding

class OnboardingFragment : Fragment() {

    private var _binding: FragmentOnboardingBinding? = null
    private val binding get() = _binding!!

    private data class Page(
        @DrawableRes val icon: Int,
        @StringRes val title: Int,
        @StringRes val description: Int,
        @DrawableRes val cardIcon: Int,
        @StringRes val cardText: Int
    )

    private val pages = listOf(
        Page(R.drawable.ic_pill, R.string.onboard1_title, R.string.onboard1_desc, R.drawable.ic_clock, R.string.onboard_card1),
        Page(R.drawable.ic_shield_check, R.string.onboard2_title, R.string.onboard2_desc, R.drawable.ic_check, R.string.onboard_card2),
        Page(R.drawable.ic_bell, R.string.onboard3_title, R.string.onboard3_desc, R.drawable.ic_check, R.string.onboard_card3),
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentOnboardingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.pager.adapter = PagesAdapter()
        TabLayoutMediator(binding.dots, binding.pager) { tab, position ->
            tab.contentDescription = getString(R.string.onboard_page, position + 1, pages.size)
        }.attach()

        binding.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val last = position == pages.lastIndex
                binding.btnNext.setText(if (last) R.string.onboard_get_started else R.string.action_next)
                binding.btnSkip.visibility = if (last) View.INVISIBLE else View.VISIBLE
            }
        })

        binding.btnNext.setOnClickListener {
            val current = binding.pager.currentItem
            if (current < pages.lastIndex) binding.pager.currentItem = current + 1
            else finish(R.id.toRegister)
        }
        binding.btnSkip.setOnClickListener { binding.pager.currentItem = pages.lastIndex }
        binding.btnHaveAccount.setOnClickListener { finish(R.id.toLogin) }
    }

    private fun finish(action: Int) {
        MediTrackApp.graph.prefs.onboardingSeen = true
        findNavController().navigate(action)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private inner class PagesAdapter : RecyclerView.Adapter<PagesAdapter.Holder>() {
        inner class Holder(val b: ItemOnboardingPageBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemOnboardingPageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = pages.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val page = pages[position]
            with(holder.b) {
                icon.setImageResource(page.icon)
                title.setText(page.title)
                description.setText(page.description)
                cardIcon.setImageResource(page.cardIcon)
                cardText.setText(page.cardText)
            }
        }
    }
}
