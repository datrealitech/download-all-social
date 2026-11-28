package dev.realitech.downloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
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
        if (savedInstanceState == null) handle(intent)
        vm.ads.start(this)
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
