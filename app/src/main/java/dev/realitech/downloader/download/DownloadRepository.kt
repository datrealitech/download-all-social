package dev.realitech.downloader.download

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dev.realitech.downloader.core.Platform
import dev.realitech.downloader.data.DownloadDao
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.data.Status
import dev.realitech.downloader.engine.Engine
import dev.realitech.downloader.engine.MediaInfo
import dev.realitech.downloader.engine.MediaSaver
import dev.realitech.downloader.engine.Quality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadDao,
    private val engine: Engine,
    private val saver: MediaSaver,
) {
    private val _progress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    /** Live progress per running download id: 0..1, or negative when indeterminate. */
    val progress: StateFlow<Map<Long, Float>> = _progress

    val items = dao.observeAll()

    private val cancelRequested: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    suspend fun enqueue(info: MediaInfo, quality: Quality, batch: Boolean, private: Boolean) {
        dao.insert(
            DownloadItem(
                url = info.url,
                title = info.title,
                platform = Platform.of(info.url).id,
                thumbnail = info.thumbnail,
                quality = quality.id,
                batch = batch,
                isPrivate = private,
                status = Status.QUEUED,
            ),
        )
        wakeService()
    }

    suspend fun retry(item: DownloadItem) {
        dao.update(item.copy(status = Status.QUEUED, error = null))
        wakeService()
    }

    suspend fun cancel(item: DownloadItem) {
        // Queued rows are simply flagged. A running one is stopped by killing its process; the
        // request is also remembered, because the process may not exist yet (engine still
        // starting) or may already be gone (file being saved).
        if (dao.cancelIfQueued(item.id) == 0) {
            cancelRequested += item.id
            engine.cancel(processId(item.id))
        }
    }

    internal fun isCancelRequested(id: Long) = id in cancelRequested
    internal fun clearCancel(id: Long) { cancelRequested -= id }

    /** Picks the queue back up after the process was killed with downloads still waiting. */
    suspend fun resumeQueued() {
        if (dao.nextQueued() != null) runCatching { wakeService() }
    }

    suspend fun delete(item: DownloadItem) {
        item.location?.let(saver::delete)
        dao.delete(item.id)
    }

    internal fun setProgress(id: Long, value: Float?) = _progress.update {
        if (value == null) it - id else it + (id to value)
    }

    private fun wakeService() {
        ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
    }

    companion object {
        fun processId(id: Long) = "job-$id"
    }
}
