package com.medicineapp

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.medicineapp.notifications.NotificationHelper

class MediTrackApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        graph = AppGraph(this)
        AppCompatDelegate.setDefaultNightMode(graph.prefs.themeMode)
        NotificationHelper.createChannel(this)
    }

    companion object {
        lateinit var instance: MediTrackApp
            private set
        val graph: AppGraph get() = instance.graph
    }
}
