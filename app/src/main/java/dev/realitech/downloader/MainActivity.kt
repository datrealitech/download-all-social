package dev.realitech.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import dev.realitech.downloader.ui.AppNav
import dev.realitech.downloader.ui.MainViewModel
import dev.realitech.downloader.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    /** Route requested from outside (notification tap, share sheet); consumed by [AppNav]. */
    private val pendingRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Reopening from Recents redelivers the original share intent; don't fetch that link again.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) handle(intent)
        lifecycleScope.launch {
            // Wait for the stored entitlement so a paying user never sees the consent form or ads.
            if (!vm.billing.isPremiumCached()) vm.ads.start(this@MainActivity)
            vm.resumeQueued()
        }
        setContent {
            AppTheme {
                AppNav(vm = vm, pendingRoute = pendingRoute.value, onRouteConsumed = { pendingRoute.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        // Picks up purchases made on another device, refunds, and pending payments that cleared.
        vm.billing.refresh()
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_SEND) {
            if (vm.onIncomingText(intent.getStringExtra(Intent.EXTRA_TEXT))) pendingRoute.value = ROUTE_HOME
        } else {
            intent.getStringExtra(EXTRA_ROUTE)?.let { pendingRoute.value = it }
        }
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_HOME = "home"
        const val ROUTE_DOWNLOADS = "downloads"
    }
}
