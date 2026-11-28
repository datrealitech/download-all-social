package dev.realitech.downloader.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.realitech.downloader.R
import dev.realitech.downloader.ads.BannerAd
import dev.realitech.downloader.core.ErrorKind
import dev.realitech.downloader.core.Platform
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.data.Status
import dev.realitech.downloader.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(vm: MainViewModel, onBack: () -> Unit, onPremium: () -> Unit) {
    val context = LocalContext.current
    val premium by vm.premium.collectAsStateWithLifecycle()
    val all by vm.downloads.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val adsReady by vm.ads.ready.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf<DownloadItem?>(null) }
    val showPrivate = tab == 1
    val items = all.filter { it.isPrivate == showPrivate }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.dl_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.dl_tab_gallery)) })
                    Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.dl_tab_private)) })
                }
            }
        },
        bottomBar = {
            if (!premium && adsReady) BannerAd(vm.ads.bannerUnit, Modifier.navigationBarsPadding())
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when {
                // Files already in the private folder stay reachable even if Premium lapses.
                showPrivate && !premium && items.isEmpty() -> EmptyState(
                    icon = { Icon(Icons.Rounded.Lock, null, Modifier.size(40.dp)) },
                    title = stringResource(R.string.dl_tab_private),
                    body = stringResource(R.string.dl_private_locked),
                    action = stringResource(R.string.home_premium_title) to onPremium,
                )
                items.isEmpty() -> EmptyState(
                    icon = { Icon(Icons.Rounded.VideoLibrary, null, Modifier.size(40.dp)) },
                    title = stringResource(R.string.dl_empty),
                    body = stringResource(R.string.dl_empty_sub),
                )
                else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(items, key = { it.id }) { item ->
                        DownloadRow(
                            item = item,
                            progress = progress[item.id],
                            thumbnail = remember(item.location, item.mime, item.thumbnail) {
                                val local = item.location?.takeIf {
                                    item.mime?.startsWith("audio/") != true
                                }
                                local?.let { runCatching { vm.saver.shareableUri(it) }.getOrNull() } ?: item.thumbnail
                            },
                            onOpen = { context.openFile(vm.saver, item) },
                            onShare = { context.shareFile(vm.saver, item) },
                            onRetry = { vm.retry(item) },
                            onCancel = { vm.cancel(item) },
                            onDelete = { if (item.status == Status.DONE) confirmDelete = item else vm.delete(item) },
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.dl_delete_q)) },
            text = { Text(stringResource(R.string.dl_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(item)
                    confirmDelete = null
                }) { Text(stringResource(R.string.dl_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun EmptyState(
    icon: @Composable () -> Unit,
    title: String,
    body: String,
    action: Pair<String, () -> Unit>? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (action != null) {
            Button(onClick = action.second, modifier = Modifier.padding(top = 20.dp)) { Text(action.first) }
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    progress: Float?,
    thumbnail: Any?,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val done = item.status == Status.DONE
    val failed = item.status == Status.FAILED
    var menu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = done, onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(68.dp).clip(MaterialTheme.shapes.medium).background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (item.mime?.startsWith("audio/") == true && item.thumbnail == null) {
                Icon(Icons.Rounded.MusicNote, null, tint = scheme.onSurfaceVariant)
            } else {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            when {
                done && item.mime?.startsWith("video/") == true ->
                    Icon(Icons.Rounded.PlayArrow, null, tint = androidx.compose.ui.graphics.Color.White)
                failed -> Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.error)
            }
        }

        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            val platform = Platform.byId(item.platform)?.takeIf { it != Platform.OTHER }?.label
            val status = when (item.status) {
                Status.QUEUED -> stringResource(R.string.dl_queued)
                Status.RUNNING ->
                    if (progress != null && progress >= 0f) "${(progress * 100).toInt()}%"
                    else stringResource(R.string.dl_starting)
                Status.DONE -> Formatter.formatShortFileSize(context, item.sizeBytes)
                Status.FAILED -> errorText(ErrorKind.parse(item.error).first)
                else -> stringResource(R.string.dl_canceled)
            }
            Text(
                listOfNotNull(platform.takeIf { !failed }, status).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) scheme.error else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.status == Status.RUNNING) {
                if (progress != null && progress >= 0f) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }

        when {
            item.isActive -> IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, stringResource(R.string.dl_cancel))
            }
            done -> Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.dl_share)) },
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = { menu = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.dl_delete)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
            else -> Row {
                IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, stringResource(R.string.dl_retry)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.dl_delete)) }
            }
        }
    }
}
