package com.medicineapp.ui.common

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.DialogServerBinding
import com.medicineapp.util.Validators

/** Change the backend address (the laptop's IP changes with the Wi-Fi network). */
object ServerDialog {
    fun show(context: Context, onSaved: () -> Unit = {}) {
        val prefs = MediTrackApp.graph.prefs
        val b = DialogServerBinding.inflate(LayoutInflater.from(context))
        b.etUrl.setText(prefs.serverUrl)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.server_dialog_title)
            .setMessage(R.string.server_dialog_message)
            .setView(b.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val url = b.etUrl.text.toString().trim()
                if (!Validators.isServerUrl(url)) {
                    b.urlLayout.error = context.getString(R.string.error_url)
                } else {
                    prefs.serverUrl = url
                    dialog.dismiss()
                    onSaved()
                }
            }
        }
        dialog.show()
    }
}
