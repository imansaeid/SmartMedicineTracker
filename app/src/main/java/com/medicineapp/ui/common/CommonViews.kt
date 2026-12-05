package com.medicineapp.ui.common

import android.view.View
import androidx.annotation.StringRes
import com.medicineapp.databinding.ViewErrorBannerBinding
import com.medicineapp.databinding.ViewLoadingButtonBinding

/** Shows a spinner instead of the label while [loading]. */
fun ViewLoadingButtonBinding.setLoading(loading: Boolean, @StringRes label: Int) {
    button.isEnabled = !loading
    button.text = if (loading) "" else root.context.getString(label)
    progress.visibility = if (loading) View.VISIBLE else View.GONE
}

/** null hides the banner. */
fun ViewErrorBannerBinding.show(message: String?) {
    root.visibility = if (message == null) View.GONE else View.VISIBLE
    errorText.text = message
}
