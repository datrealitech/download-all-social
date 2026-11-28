package dev.realitech.downloader

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.video.VideoFrameDecoder
import dev.realitech.downloader.ads.AdsManager
import dev.realitech.downloader.billing.BillingManager
import dev.realitech.downloader.core.SiteLogins
import dev.realitech.downloader.data.AppDb
import dev.realitech.downloader.data.Prefs
import dev.realitech.downloader.download.DownloadRepository
import dev.realitech.downloader.engine.Engine
import dev.realitech.downloader.engine.MediaSaver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** App-wide singletons, wired by hand: the graph is small enough not to need a DI library. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(app)
    val dao = AppDb.create(app).downloads()
    val logins = SiteLogins(app)
    val engine = Engine(app, logins)
    val saver = MediaSaver(app)
    val repo = DownloadRepository(app, dao, engine, saver)
    val billing = BillingManager(app, prefs, scope)
    val ads = AdsManager(app, billing.premium, scope)
}

class App : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        val c = container
        c.billing.connect()
        c.scope.launch(Dispatchers.IO) {
            c.dao.failStale()
            // Half-finished files from a killed process would otherwise sit in cache forever.
            java.io.File(cacheDir, "jobs").deleteRecursively()
            // Unpack the extractor now so the first link doesn't pay for it.
            runCatching { c.engine.ensureReady() }
            // Sites change weekly; a stale extractor is the main reason links stop working.
            val now = System.currentTimeMillis()
            if (now - c.prefs.lastEngineUpdate.first() > UPDATE_EVERY_MS) {
                runCatching { c.engine.update() }.onSuccess { c.prefs.setLastEngineUpdate(now) }
            }
        }
    }

    // Lets list thumbnails come straight from the saved video files.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(VideoFrameDecoder.Factory()) }
            .build()

    private companion object {
        const val UPDATE_EVERY_MS = 24 * 60 * 60 * 1000L
    }
}
