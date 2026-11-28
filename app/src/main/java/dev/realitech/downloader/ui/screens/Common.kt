package dev.realitech.downloader.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.realitech.downloader.R
import dev.realitech.downloader.core.Brand
import dev.realitech.downloader.core.ErrorKind
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.engine.MediaSaver

@Composable
fun errorText(kind: ErrorKind): String = when (kind) {
    ErrorKind.INVALID_LINK -> stringResource(R.string.err_invalid)
    ErrorKind.WRONG_APP -> stringResource(R.string.err_wrong_app, Brand.platforms.joinToString(", ") { it.label })
    ErrorKind.YOUTUBE_BLOCKED -> stringResource(R.string.err_youtube)
    ErrorKind.UNSUPPORTED -> stringResource(R.string.err_unsupported)
    ErrorKind.PRIVATE -> stringResource(R.string.err_private)
    ErrorKind.NETWORK -> stringResource(R.string.err_network)
    ErrorKind.NO_MEDIA -> stringResource(R.string.err_no_media)
    ErrorKind.INTERRUPTED -> stringResource(R.string.err_interrupted)
    ErrorKind.UNKNOWN -> stringResource(R.string.err_unknown)
}

@Composable
fun PremiumTag(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            stringResource(R.string.premium_tag),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

fun formatDuration(sec: Long): String? {
    if (sec <= 0) return null
    val h = sec / 3600
    val m = sec % 3600 / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.launchFile(saver: MediaSaver, item: DownloadItem, action: String) {
    val location = item.location ?: return
    val uri = runCatching { saver.shareableUri(location) }.getOrNull() ?: return
    val mime = item.mime ?: "*/*"
    val intent = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (action == Intent.ACTION_SEND) {
        intent.type = mime
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        // ClipData is what actually carries the read grant through the chooser.
        intent.clipData = ClipData.newRawUri(item.title, uri)
    } else {
        intent.setDataAndType(uri, mime)
    }
    val target = if (action == Intent.ACTION_SEND) {
        Intent.createChooser(intent, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else intent
    runCatching { startActivity(target) }.onFailure {
        Toast.makeText(this, R.string.dl_open_fail, Toast.LENGTH_SHORT).show()
    }
}

fun Context.openFile(saver: MediaSaver, item: DownloadItem) = launchFile(saver, item, Intent.ACTION_VIEW)
fun Context.shareFile(saver: MediaSaver, item: DownloadItem) = launchFile(saver, item, Intent.ACTION_SEND)
