package dev.realitech.downloader.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.realitech.downloader.MainActivity
import dev.realitech.downloader.core.Platform
import dev.realitech.downloader.ui.screens.SignInScreen
import dev.realitech.downloader.ui.screens.DownloadsScreen
import dev.realitech.downloader.ui.screens.HomeScreen
import dev.realitech.downloader.ui.screens.OnboardingScreen
import dev.realitech.downloader.ui.screens.PremiumScreen
import dev.realitech.downloader.ui.screens.SettingsScreen

private const val HOME = MainActivity.ROUTE_HOME
private const val DOWNLOADS = MainActivity.ROUTE_DOWNLOADS
private const val PREMIUM = "premium"
private const val SETTINGS = "settings"
private const val SIGN_IN = "signin"

@Composable
fun AppNav(vm: MainViewModel, pendingRoute: String?, onRouteConsumed: () -> Unit) {
    val onboarded by vm.onboarded.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (onboarded) {
            null -> Unit
            false -> OnboardingScreen(onDone = vm::finishOnboarding)
            true -> {
                val nav = rememberNavController()
                fun go(route: String) = nav.navigate(route) { launchSingleTop = true }

                // A site asked for a login: show its login page, then go back and retry the link.
                val signInFor = vm.signInFor
                LaunchedEffect(signInFor) {
                    if (signInFor != null) go(SIGN_IN)
                    else if (nav.currentDestination?.route == SIGN_IN) nav.popBackStack()
                }

                LaunchedEffect(pendingRoute) {
                    when (pendingRoute) {
                        null -> return@LaunchedEffect
                        HOME -> nav.popBackStack(HOME, inclusive = false)
                        else -> go(pendingRoute)
                    }
                    onRouteConsumed()
                }

                NavHost(navController = nav, startDestination = HOME) {
                    composable(HOME) {
                        HomeScreen(
                            vm = vm,
                            onDownloads = { go(DOWNLOADS) },
                            onPremium = { go(PREMIUM) },
                            onSettings = { go(SETTINGS) },
                        )
                    }
                    composable(DOWNLOADS) {
                        DownloadsScreen(vm = vm, onBack = nav::popBackStack, onPremium = { go(PREMIUM) })
                    }
                    composable(SIGN_IN) {
                        val link = signInFor
                        BackHandler(onBack = vm::cancelSignIn)
                        if (link != null) {
                            SignInScreen(
                                siteName = Platform.of(link).takeIf { it != Platform.OTHER }?.label
                                    ?: Uri.parse(link).host.orEmpty(),
                                loginUrl = vm.loginUrl(link),
                                onDone = vm::finishSignIn,
                                onCancel = vm::cancelSignIn,
                            )
                        }
                    }
                    composable(PREMIUM) { PremiumScreen(vm = vm, onBack = nav::popBackStack) }
                    composable(SETTINGS) {
                        SettingsScreen(vm = vm, onBack = nav::popBackStack, onPremium = { go(PREMIUM) })
                    }
                }
            }
        }
    }
}
