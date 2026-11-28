package dev.realitech.downloader.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.realitech.downloader.R
import dev.realitech.downloader.ads.NativeAdCard
import dev.realitech.downloader.core.Brand
import dev.realitech.downloader.core.ErrorKind
import dev.realitech.downloader.core.Platform
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.data.Status
import dev.realitech.downloader.engine.MediaInfo
import dev.realitech.downloader.engine.Quality
import dev.realitech.downloader.ui.FetchState
import dev.realitech.downloader.ui.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onDownloads: () -> Unit,
    onPremium: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val premium by vm.premium.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val nativeAd by vm.ads.native.collectAsStateWithLifecycle()
    val privateDefault by vm.privateDefault.collectAsStateWithLifecycle()
    val active = downloads.filter { it.isActive }
    val fetch = vm.fetch
    val loading = fetch is FetchState.Loading

    val clipboardEmpty = stringResource(R.string.clipboard_empty)
    val started = stringResource(R.string.sheet_started)
    val storageNeeded = stringResource(R.string.storage_needed)

    fun submit() {
        keyboard?.hide()
        vm.submit()
    }

    fun paste() {
        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (!vm.onIncomingText(text)) scope.launch { snackbar.showSnackbar(clipboardEmpty) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onDownloads) {
                        BadgedBox(badge = { if (active.isNotEmpty()) Badge { Text("${active.size}") } }) {
                            Icon(Icons.Rounded.FolderOpen, stringResource(R.string.dl_title))
                        }
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.st_title))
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The one job of this screen: link in, download out.
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = vm.url,
                    onValueChange = vm::onUrlChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.home_hint)) },
                    singleLine = true,
                    enabled = !loading,
                    isError = fetch is FetchState.Failed,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    trailingIcon = {
                        if (vm.url.isEmpty()) {
                            IconButton(onClick = ::paste) {
                                Icon(Icons.Rounded.ContentPaste, stringResource(R.string.home_paste))
                            }
                        } else if (!loading) {
                            IconButton(onClick = { vm.onUrlChange("") }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.home_clear))
                            }
                        }
                    },
                    supportingText = (fetch as? FetchState.Failed)?.let { f -> { Text(errorText(f.kind)) } },
                )
                Button(
                    onClick = { if (vm.url.isBlank()) paste() else submit() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = scheme.onSurface)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.home_finding))
                    } else {
                        Icon(
                            if (vm.url.isBlank()) Icons.Rounded.ContentPaste else Icons.Rounded.Download,
                            null, Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (vm.url.isBlank()) R.string.home_paste else R.string.home_download))
                    }
                }
            }

            // "Login required" has a way forward: sign in on the site, then the link is retried.
            if (fetch is FetchState.Failed && fetch.kind == ErrorKind.PRIVATE) {
                val site = Platform.of(vm.url).takeIf { it != Platform.OTHER }?.label
                OutlinedButton(onClick = vm::startSignIn, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Login, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (site != null) stringResource(R.string.home_signin, site)
                        else stringResource(R.string.home_signin_generic),
                    )
                }
            }

            if (active.isNotEmpty()) {
                Surface(
                    onClick = onDownloads,
                    shape = MaterialTheme.shapes.large,
                    color = scheme.surfaceContainer,
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            stringResource(R.string.home_active),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                        )
                        active.take(3).forEach { ActiveRow(it, progress[it.id]) }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.home_supported),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Brand.showcase.forEach { PlatformPill(it.label) }
                    if (Brand.isUniversal) PlatformPill(stringResource(R.string.home_more))
                }
            }

            if (!premium) {
                nativeAd?.let { NativeAdCard(it) }
                Surface(
                    onClick = onPremium,
                    shape = MaterialTheme.shapes.large,
                    color = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WorkspacePremium, null, Modifier.size(28.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(
                                stringResource(R.string.home_premium_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(stringResource(R.string.home_premium_body), style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                    }
                }
            }

            Text(
                stringResource(R.string.home_tip, stringResource(R.string.app_name)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.navigationBarsPadding(),
            )
        }
    }

    if (fetch is FetchState.Ready) {
        var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
        // Android 9 and older need a runtime permission to write to the shared gallery.
        val storage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) pending?.invoke() else scope.launch { snackbar.showSnackbar(storageNeeded) }
            pending = null
        }
        ModalBottomSheet(onDismissRequest = vm::dismissFetch) {
            InfoSheet(
                info = fetch.info,
                premium = premium,
                privateDefault = privateDefault,
                onPremium = {
                    vm.dismissFetch()
                    onPremium()
                },
                onDownload = { quality, batch, private ->
                    val go = {
                        vm.startDownload(fetch.info, quality, batch, private)
                        scope.launch { snackbar.showSnackbar(started) }
                        context.findActivity()?.let(vm.ads::onDownloadStarted)
                        Unit
                    }
                    val needsStorage = Build.VERSION.SDK_INT < 29 && !(private && premium) &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                        PackageManager.PERMISSION_GRANTED
                    if (needsStorage) {
                        pending = go
                        storage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else go()
                },
            )
        }
    }
}

@Composable
private fun PlatformPill(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun ActiveRow(item: DownloadItem, progress: Float?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (item.status == Status.RUNNING && progress != null && progress >= 0f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoSheet(
    info: MediaInfo,
    premium: Boolean,
    privateDefault: Boolean,
    onPremium: () -> Unit,
    onDownload: (Quality, batch: Boolean, private: Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val choices = remember(info) { Quality.choicesFor(info) }
    var quality by rememberSaveable { mutableStateOf(Quality.BEST) }
    var batch by rememberSaveable { mutableStateOf(premium && info.itemCount > 1) }
    var private by rememberSaveable { mutableStateOf(premium && privateDefault) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp).clip(MaterialTheme.shapes.medium).background(scheme.surfaceContainerHighest)) {
                AsyncImage(
                    model = info.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(
                    info.title,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                val meta = listOfNotNull(
                    Platform.of(info.url).takeIf { it != Platform.OTHER }?.label,
                    info.uploader,
                    formatDuration(info.durationSec),
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        meta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.sheet_quality),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { q ->
                    FilterChip(
                        selected = quality == q,
                        onClick = { quality = q },
                        label = {
                            Text(
                                when (q) {
                                    Quality.BEST -> stringResource(R.string.q_best) +
                                        (info.heights.firstOrNull()?.let { " · ${it}p" } ?: "")
                                    Quality.AUDIO -> stringResource(R.string.q_audio)
                                    else -> q.id
                                },
                            )
                        },
                    )
                }
            }
        }

        Column {
            if (info.itemCount > 1) {
                ToggleRow(
                    title = stringResource(R.string.sheet_batch, info.itemCount),
                    subtitle = null,
                    checked = batch,
                    locked = !premium,
                    onLocked = onPremium,
                    onChange = { batch = it },
                )
            }
            ToggleRow(
                title = stringResource(R.string.sheet_private),
                subtitle = stringResource(R.string.sheet_private_sub),
                checked = private,
                locked = !premium,
                onLocked = onPremium,
                onChange = { private = it },
            )
        }

        Button(
            onClick = { onDownload(quality, batch, private) },
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            Icon(Icons.Rounded.Download, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.home_download))
        }
    }
}

/** A switch row; for free users it shows a Premium tag and opens the upgrade screen instead. */
@Composable
private fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    locked: Boolean,
    onLocked: () -> Unit,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { if (locked) onLocked() else onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (locked) PremiumTag() else Switch(checked = checked, onCheckedChange = onChange)
    }
}
