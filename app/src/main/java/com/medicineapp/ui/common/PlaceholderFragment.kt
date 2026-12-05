package com.medicineapp.ui.common

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.medicineapp.databinding.FragmentPlaceholderBinding

/** Temporary tab content until the real screen of each phase is built. */
open class PlaceholderFragment(@StringRes private val title: Int, @DrawableRes private val icon: Int) : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val b = FragmentPlaceholderBinding.inflate(inflater, container, false)
        b.title.setText(title)
        b.icon.setImageResource(icon)
        return b.root
    }
}
