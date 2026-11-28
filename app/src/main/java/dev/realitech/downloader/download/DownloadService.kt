package dev.realitech.downloader.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import dev.realitech.downloader.App
import dev.realitech.downloader.MainActivity
import dev.realitech.downloader.R
import dev.realitech.downloader.core.ErrorKind
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.data.Status
import dev.realitech.downloader.engine.EngineException
import dev.realitech.downloader.engine.Quality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Works through queued downloads one at a time in the foreground so they survive
 * the user leaving the app. The queue itself lives in the database.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    @Volatile private var lastStartId = 0
    @Volatile private var currentJob: Long? = null
    @Volatile private var stopping = false
    private var lastNotifyAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        scope.launch {
            for (signal in wake) {
                // Read the id BEFORE draining: stopSelf(id) is then a no-op if any start request
                // arrived since, and that request left a wake signal, so the loop goes round again.
                val startId = lastStartId
                drainQueue()
                stopSelf(startId)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, FOREGROUND_ID, progressNotification(null, -1f), type)
        wake.trySend(Unit)
        return START_NOT_STICKY
    }

    // Android 15 caps dataSync foreground time; leave cleanly, unfinished rows can be retried.
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        // Stop the extractor too, otherwise it keeps downloading with nobody to record the result.
        stopping = true
        currentJob?.let { (application as App).container.engine.cancel(DownloadRepository.processId(it)) }
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun drainQueue() {
        val c = (application as App).container
        while (true) {
            val job = c.dao.nextQueued() ?: return
            run(job)
        }
    }

    private suspend fun run(job: DownloadItem) {
        val c = (application as App).container
        // Lost the row to a cancel that landed after it was read from the queue.
        if (c.dao.claim(job.id) == 0) return
        val running = job.copy(status = Status.RUNNING, error = null)
        currentJob = job.id
        c.repo.setProgress(job.id, -1f)
        notifyProgress(job.title, -1f, force = true)

        val dir = File(cacheDir, "jobs/${job.id}")
        dir.deleteRecursively()
        // The outcome must reach the database even if the service is being torn down.
        suspend fun finish(row: DownloadItem) = withContext(NonCancellable) { c.dao.update(row) }
        fun failed(kind: ErrorKind, detail: String?) =
            running.copy(status = Status.FAILED, error = "${kind.name}|${detail.orEmpty().take(300)}")
        try {
            if (c.repo.isCancelRequested(job.id)) throw YoutubeDL.CanceledException()
            val files = c.engine.download(
                url = job.url,
                quality = Quality.byId(job.quality),
                batch = job.batch,
                dir = dir,
                processId = DownloadRepository.processId(job.id),
            ) { p ->
                c.repo.setProgress(job.id, p)
                notifyProgress(job.title, p, force = false)
            }
            if (c.repo.isCancelRequested(job.id)) throw YoutubeDL.CanceledException()

            // Save everything first, then write rows: one file failing to save must not
            // erase the record of the ones that made it.
            var saveError: Exception? = null
            val saved = files.mapNotNull { file ->
                val title = if (files.size > 1) file.nameWithoutExtension.substringBeforeLast(" [") else job.title
                try {
                    title.ifBlank { job.title } to c.saver.save(file, job.isPrivate)
                } catch (e: Exception) {
                    saveError = e
                    null
                }
            }
            if (saved.isEmpty()) throw saveError ?: EngineException(ErrorKind.NO_MEDIA, null)
            withContext(NonCancellable) {
                // First file completes this row; the rest of a batch become rows of their own.
                saved.forEachIndexed { i, (title, s) ->
                    val done = running.copy(
                        title = title,
                        status = Status.DONE,
                        location = s.location,
                        mime = s.mime,
                        sizeBytes = s.size,
                    )
                    if (i == 0) c.dao.update(done) else c.dao.insert(done.copy(id = 0, batch = false))
                }
            }
            notifyResult(job, ok = true)
        } catch (e: YoutubeDL.CanceledException) {
            // Killed by the user, or by the service shutting down (then it can be retried).
            finish(if (stopping) failed(ErrorKind.INTERRUPTED, null) else running.copy(status = Status.CANCELED))
        } catch (e: CancellationException) {
            finish(failed(ErrorKind.INTERRUPTED, null))
            throw e
        } catch (e: EngineException) {
            finish(failed(e.kind, e.detail))
            notifyResult(job, ok = false)
        } catch (e: Exception) {
            finish(failed(ErrorKind.UNKNOWN, e.message))
            notifyResult(job, ok = false)
        } finally {
            currentJob = null
            dir.deleteRecursively()
            c.repo.clearCancel(job.id)
            c.repo.setProgress(job.id, null)
        }
    }

    private fun canNotify(): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun notifyProgress(title: String, progress: Float, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotifyAt < 700) return
        lastNotifyAt = now
        if (canNotify()) nm.notify(FOREGROUND_ID, progressNotification(title, progress))
    }

    private fun notifyResult(job: DownloadItem, ok: Boolean) {
        if (!canNotify()) return
        val n = NotificationCompat.Builder(this, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(getString(if (ok) R.string.nt_saved else R.string.nt_failed))
            .setContentText(job.title)
            .setContentIntent(openApp(MainActivity.ROUTE_DOWNLOADS))
            .setAutoCancel(true)
            .build()
        nm.notify(RESULT_BASE + (job.id % 10_000).toInt(), n)
    }

    private fun progressNotification(title: String?, progress: Float): Notification =
        NotificationCompat.Builder(this, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(getString(if (title == null) R.string.nt_preparing else R.string.nt_downloading))
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (progress * 100).toInt().coerceIn(0, 100), progress < 0f)
            .setContentIntent(openApp(MainActivity.ROUTE_DOWNLOADS))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun openApp(route: String): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createChannels() {
        nm.createNotificationChannel(
            NotificationChannel(CH_PROGRESS, getString(R.string.nt_channel_progress), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DONE, getString(R.string.nt_channel_done), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private companion object {
        const val CH_PROGRESS = "progress"
        const val CH_DONE = "done"
        const val FOREGROUND_ID = 1
        const val RESULT_BASE = 1000
    }
}
