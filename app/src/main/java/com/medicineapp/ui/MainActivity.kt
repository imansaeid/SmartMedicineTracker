package com.medicineapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.medicineapp.notifications.DeviceTokenRegistrar
import com.medicineapp.notifications.NotificationHelper
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.snackbar.Snackbar
import com.medicineapp.MediTrackApp
import com.medicineapp.R
import com.medicineapp.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

/**
 * The only Activity. Every screen is a Fragment in res/navigation/nav_graph.xml.
 * Shows the bottom bar on the four main tabs and hides it everywhere else.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private val graph get() = MediTrackApp.graph

    private val topLevelDestinations = setOf(
        R.id.homeFragment, R.id.medicinesFragment, R.id.historyFragment, R.id.profileFragment
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHost = supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
        navController = navHost.navController

        // Pick the first screen. After a language change the Activity is recreated and
        // setting the graph again restores the screen the user was on.
        val navGraph = navController.navInflater.inflate(R.navigation.nav_graph)
        navGraph.setStartDestination(
            when {
                graph.session.isLoggedIn -> R.id.homeFragment
                graph.prefs.onboardingSeen -> R.id.loginFragment
                else -> R.id.onboardingFragment
            }
        )
        navController.graph = navGraph

        setupBottomBar()
        observeSessionExpiry()
    }

    private var homeSetupDone = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** First time Home is shown in this session: register for push and ask for notification permission. */
    private fun onSignedInHome() {
        if (homeSetupDone) return
        homeSetupDone = true
        DeviceTokenRegistrar.register(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.notif_permission_title)
                    .setMessage(R.string.notif_permission_message)
                    .setNegativeButton(R.string.notif_permission_later, null)
                    .setPositiveButton(R.string.notif_permission_allow) { _, _ ->
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }.show()
            } else notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun setupBottomBar() {
        binding.bottomNav.setupWithNavController(navController)
        // Re-selecting the current tab does nothing (instead of reloading it)
        binding.bottomNav.setOnItemReselectedListener { }

        binding.fabAdd.setOnClickListener { openAddMedicine() }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val showBar = destination.id in topLevelDestinations
            if (destination.id == R.id.homeFragment) onSignedInHome()
            binding.bottomBar.visibility = if (showBar) View.VISIBLE else View.GONE
            if (showBar) binding.fabAdd.show() else binding.fabAdd.hide()
        }
    }

    /** The server rejected our token → clear the session and go back to Login. */
    private fun observeSessionExpiry() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                graph.network.sessionExpired.collect {
                    if (!graph.session.isLoggedIn) return@collect
                    graph.authRepository.logout()
                    navController.navigate(R.id.toLoginClearAll)
                    Snackbar.make(binding.root, R.string.error_session_expired, Snackbar.LENGTH_LONG).show()
                }
            }
        }
    }

    /** Switch bottom-bar tab (keeps the tab's own back stack behaviour). */
    fun selectTab(destinationId: Int) {
        binding.bottomNav.selectedItemId = destinationId
    }

    /** Opens the add-medicine flow (FAB, empty states). */
    fun openAddMedicine() {
        if (navController.currentDestination?.id in topLevelDestinations) {
            navController.navigate(R.id.add_medicine_graph)
        }
    }

    /** Called by the profile screen. */
    fun logout() {
        NotificationHelper.cancelAll(this)
        androidx.work.WorkManager.getInstance(this).cancelAllWork()
        graph.authRepository.logout()
        navController.navigate(R.id.toLoginClearAll)
    }
}
