package dev.realitech.downloader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.realitech.downloader.R
import dev.realitech.downloader.ui.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val premium by vm.premium.collectAsStateWithLifecycle()
    val price by vm.price.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val unavailable = stringResource(R.string.pr_unavailable)
    val nothingToRestore = stringResource(R.string.pr_restored_none)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pr_title)) },
                actions = {
                    IconButton(onClick = onBack) { Icon(Icons.Rounded.Close, stringResource(R.string.back)) }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Box(
                    Modifier.size(64.dp).background(scheme.tertiaryContainer, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.WorkspacePremium, null,
                        tint = scheme.onTertiaryContainer, modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.pr_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(24.dp))
                Benefit(Icons.Rounded.Block, stringResource(R.string.pr_b1))
                Benefit(Icons.Rounded.Collections, stringResource(R.string.pr_b2))
                Benefit(Icons.Rounded.VisibilityOff, stringResource(R.string.pr_b3))
            }

            if (premium) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = scheme.primary)
                    Text(stringResource(R.string.pr_owned), Modifier.padding(start = 10.dp))
                }
            } else {
                Button(
                    onClick = {
                        val shown = context.findActivity()?.let(vm.billing::purchase) ?: false
                        if (!shown) scope.launch { snackbar.showSnackbar(unavailable) }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Text(price?.let { stringResource(R.string.pr_buy, it) } ?: stringResource(R.string.pr_buy_plain))
                }
                TextButton(
                    onClick = {
                        vm.billing.refresh { owned ->
                            when (owned) {
                                true -> Unit
                                false -> scope.launch { snackbar.showSnackbar(nothingToRestore) }
                                // Play didn't answer: don't claim there is nothing to restore.
                                null -> scope.launch { snackbar.showSnackbar(unavailable) }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { Text(stringResource(R.string.pr_restore)) }
            }
        }
    }
}

@Composable
private fun Benefit(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(text, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
