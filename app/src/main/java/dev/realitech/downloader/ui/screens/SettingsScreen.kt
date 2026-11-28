package dev.realitech.downloader.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.realitech.downloader.BuildConfig
import dev.realitech.downloader.R
import dev.realitech.downloader.core.Brand
import dev.realitech.downloader.ui.EngineUpdate
import dev.realitech.downloader.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onPremium: () -> Unit) {
    val context = LocalContext.current
    val premium by vm.premium.collectAsStateWithLifecycle()
    val privateDefault by vm.privateDefault.collectAsStateWithLifecycle()
    val debugPremium by vm.debugPremium.collectAsStateWithLifecycle()
    val privacyOptions by vm.ads.privacyOptionsRequired.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.loadEngineVersion() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.st_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            Item(
                icon = Icons.Rounded.WorkspacePremium,
                title = stringResource(R.string.st_premium),
                subtitle = stringResource(if (premium) R.string.st_premium_on else R.string.st_premium_off),
                onClick = onPremium,
            )
            Item(
                icon = Icons.Rounded.VisibilityOff,
                title = stringResource(R.string.st_private_default),
                onClick = { if (premium) vm.setPrivateDefault(!privateDefault) else onPremium() },
                trailing = {
                    if (premium) Switch(privateDefault, vm::setPrivateDefault) else PremiumTag()
                },
            )
            Item(
                icon = Icons.Rounded.SystemUpdateAlt,
                title = stringResource(R.string.st_engine),
                subtitle = when (vm.engineUpdate) {
                    EngineUpdate.IDLE -> stringResource(R.string.st_engine_sub, vm.engineVersion)
                    EngineUpdate.RUNNING -> stringResource(R.string.st_engine_updating)
                    EngineUpdate.UPDATED -> stringResource(R.string.st_engine_done)
                    EngineUpdate.LATEST -> stringResource(R.string.st_engine_latest)
                    EngineUpdate.FAILED -> stringResource(R.string.st_engine_fail)
                },
                onClick = vm::updateEngine,
                trailing = {
                    if (vm.engineUpdate == EngineUpdate.RUNNING) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                },
            )
            Item(
                icon = Icons.Rounded.Notifications,
                title = stringResource(R.string.st_notifications),
                subtitle = stringResource(R.string.st_notifications_sub),
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }
                },
            )
            if (vm.signedIn) {
                Item(
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    title = stringResource(R.string.st_signout),
                    subtitle = stringResource(R.string.st_signout_sub),
                    onClick = vm::signOutEverywhere,
                )
            }
            if (privacyOptions && !premium) {
                Item(
                    icon = Icons.Rounded.PrivacyTip,
                    title = stringResource(R.string.st_privacy),
                    onClick = { context.findActivity()?.let(vm.ads::showPrivacyOptions) },
                )
            }
            if (!Brand.isUniversal) {
                Item(
                    icon = Icons.Rounded.Apps,
                    title = stringResource(R.string.st_all_app),
                    subtitle = stringResource(R.string.st_all_app_sub),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${Brand.UNIVERSAL_APP_ID}")),
                            )
                        }
                    },
                )
            }
            if (BuildConfig.DEBUG) {
                Item(
                    icon = Icons.Rounded.BugReport,
                    title = stringResource(R.string.st_debug_premium),
                    onClick = { vm.setDebugPremium(!debugPremium) },
                    trailing = { Switch(debugPremium, vm::setDebugPremium) },
                )
            }
            Text(
                stringResource(R.string.st_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            )
        }
    }
}

@Composable
private fun Item(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null) },
        trailingContent = trailing,
        modifier = Modifier.clickable(onClick = onClick),
    )
}
