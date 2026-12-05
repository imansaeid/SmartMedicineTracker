package com.medicineapp.util

import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Collects [flow] while the fragment's view is visible (safe with view binding). */
fun <T> Fragment.collectWhileStarted(flow: Flow<T>, action: suspend (T) -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { action(it) }
        }
    }
}

fun Fragment.snack(message: String, long: Boolean = false) {
    val root = view ?: return
    Snackbar.make(root, message, if (long) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT).show()
}

/** Snackbar that survives navigating away from this fragment. */
fun Fragment.activitySnack(message: String) {
    val root = activity?.findViewById<View>(android.R.id.content) ?: return
    Snackbar.make(root, message, Snackbar.LENGTH_LONG).show()
}

fun Fragment.snack(@StringRes message: Int, long: Boolean = false) = snack(getString(message), long)

fun View.hideKeyboard() {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    imm.hideSoftInputFromWindow(windowToken, 0)
}

val Int.dp: Int get() = (this * android.content.res.Resources.getSystem().displayMetrics.density).toInt()
