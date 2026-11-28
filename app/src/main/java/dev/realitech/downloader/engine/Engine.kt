package dev.realitech.downloader.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import dev.realitech.downloader.BuildConfig
import dev.realitech.downloader.core.ErrorKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val thumbnail: String?,
    val durationSec: Long,
    /** Distinct video resolutions (shorter side, e.g. 720) on offer, highest first. Empty if unknown. */
    val heights: List<Int>,
    /** More than 1 for carousels, threads with several videos, playlists. */
    val itemCount: Int,
)

enum class Quality(val id: String, val height: Int?) {
    BEST("best", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360),
    AUDIO("audio", null);

    companion object {
        fun byId(id: String): Quality = entries.firstOrNull { it.id == id } ?: BEST

        /** Presets worth showing: only steps below the best stream that some stream can satisfy. */
        fun choicesFor(heights: List<Int>): List<Quality> {
            val max = heights.maxOrNull()
            val steps = listOf(P1080, P720, P480, P360)
                .filter { max != null && it.height!! < max && heights.any { h -> h <= it.height } }
            return listOf(BEST) + steps + AUDIO
        }
    }
}

class EngineException(val kind: ErrorKind, val detail: String?) : Exception(detail)

/**
 * Thin wrapper over yt-dlp. yt-dlp is what makes "any platform" realistic: it tracks
 * site changes for 1000+ sites and can be updated in place without shipping a new APK.
 */
class Engine(private val context: Context) {
    private val initLock = Mutex()
    @Volatile private var ready = false

    /** First call unpacks the bundled runtime (a few seconds); later calls are free. */
    suspend fun ensureReady() {
        if (ready) return
        initLock.withLock {
            if (ready) return
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().init(context)
                if (BuildConfig.HAS_FFMPEG) initFfmpeg()
            }
            ready = true
        }
    }

    // ffmpeg is only on the classpath of flavors that bundle it, hence reflection.
    private fun initFfmpeg() {
        val cls = Class.forName("com.yausername.ffmpeg.FFmpeg")
        val instance = cls.getMethod("getInstance").invoke(null)
        cls.getMethod("init", Context::class.java).invoke(instance, context)
    }

    suspend fun version(): String = withContext(Dispatchers.IO) {
        runCatching { ensureReady(); YoutubeDL.getInstance().versionName(context) }.getOrNull() ?: "–"
    }

    /** @return true when a newer extractor was installed. */
    suspend fun update(): Boolean = withContext(Dispatchers.IO) {
        ensureReady()
        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE) ==
            YoutubeDL.UpdateStatus.DONE
    }

    suspend fun fetchInfo(url: String): MediaInfo = withContext(Dispatchers.IO) {
        ensureReady()
        val request = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            // Don't resolve every entry of a long playlist just to show a preview.
            addOption("--flat-playlist")
            addOption("--playlist-end", MAX_BATCH)
            common()
        }
        val out = try {
            YoutubeDL.getInstance().execute(request).out
        } catch (e: YoutubeDLException) {
            throw classify(e)
        }
        parseInfo(url, out)
    }

    /**
     * Downloads into [dir] and returns the finished files.
     * [onProgress] gets 0..1, or a negative value while the size is unknown.
     */
    suspend fun download(
        url: String,
        quality: Quality,
        batch: Boolean,
        dir: File,
        processId: String,
        onProgress: (Float) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        ensureReady()
        dir.mkdirs()
        val request = YoutubeDLRequest(url).apply {
            addOption("-o", "${dir.absolutePath}/%(title).60B [%(id)s].%(ext)s")
            addOption("--windows-filenames")
            addOption("--no-mtime")
            addOption("--retries", 5)
            addOption("--fragment-retries", 5)
            addOption("--concurrent-fragments", 4)
            if (batch) {
                addOption("--playlist-end", MAX_BATCH)
            } else {
                addOption("--no-playlist")
                addOption("--playlist-items", "1")
            }
            format(quality)
            common()
        }
        try {
            YoutubeDL.getInstance().execute(request, processId) { percent, _, _ ->
                onProgress(if (percent in 0f..100f) percent / 100f else -1f)
            }
        } catch (e: YoutubeDLException) {
            // In a batch, some items may fail (e.g. a photo in a carousel) while others saved.
            if (finished(dir).isEmpty()) throw classify(e)
        }
        finished(dir).ifEmpty { throw EngineException(ErrorKind.NO_MEDIA, null) }
    }

    fun cancel(processId: String) {
        YoutubeDL.getInstance().destroyProcessById(processId)
    }

    private fun finished(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.extension !in PARTIAL && f.length() > 0 }
            ?.sortedBy { it.lastModified() }.orEmpty()

    private fun YoutubeDLRequest.common() {
        addOption("--no-warnings")
        addOption("--no-cache-dir")
        addOption("--socket-timeout", 20)
    }

    private fun YoutubeDLRequest.format(q: Quality) {
        val cap = q.height?.let { "res:$it," } ?: "res,"
        when {
            q == Quality.AUDIO && BuildConfig.HAS_FFMPEG -> {
                addOption("-f", "ba/b")
                addOption("-x")
                addOption("--audio-format", "m4a")
            }
            q == Quality.AUDIO -> addOption("-f", "ba/b")
            BuildConfig.HAS_FFMPEG -> {
                // Prefer H.264 + AAC in MP4: plays everywhere and shares cleanly to chat apps.
                addOption("-f", "bv*+ba/b")
                addOption("-S", "${cap}vcodec:h264,acodec:m4a")
                addOption("--merge-output-format", "mp4")
            }
            // Without ffmpeg we can't merge, so only take streams that already carry audio.
            else -> {
                addOption("-f", "b")
                addOption("-S", "${cap}ext:mp4,vcodec:h264")
            }
        }
    }

    private fun parseInfo(url: String, json: String): MediaInfo {
        val root = try {
            JSONObject(json.trim().lineSequence().last { it.startsWith("{") })
        } catch (e: Exception) {
            throw EngineException(ErrorKind.UNKNOWN, "Unreadable extractor output")
        }
        val entries = root.optJSONArray("entries")
        val first = entries?.optJSONObject(0)
        if (entries != null && first == null) throw EngineException(ErrorKind.NO_MEDIA, null)
        val head = first ?: root

        // Resolution is the shorter side, as in "1080p": a 1080x1920 vertical clip is 1080, not 1920.
        // This matches how the extractor's own `res` sorting counts it.
        val heights = buildSet {
            val formats = head.optJSONArray("formats") ?: return@buildSet
            for (i in 0 until formats.length()) {
                val f = formats.getJSONObject(i)
                if (f.optString("vcodec") == "none") continue
                val h = f.optInt("height", 0)
                val w = f.optInt("width", 0)
                val res = if (w > 0 && h > 0) minOf(w, h) else h
                if (res > 0) add(res)
            }
        }.sortedDescending()

        fun JSONObject.text(key: String): String? =
            if (isNull(key)) null else optString(key).ifBlank { null }

        return MediaInfo(
            url = url,
            title = root.text("title") ?: head.text("title") ?: head.text("id") ?: url,
            uploader = head.text("uploader") ?: head.text("channel") ?: root.text("uploader"),
            thumbnail = head.text("thumbnail") ?: root.text("thumbnail")
                ?: head.optJSONArray("thumbnails")?.let { it.optJSONObject(it.length() - 1)?.text("url") },
            durationSec = head.optDouble("duration", 0.0).toLong(),
            heights = heights,
            itemCount = entries?.length() ?: 1,
        )
    }

    private fun classify(e: YoutubeDLException): EngineException {
        val raw = e.message.orEmpty()
        val line = raw.lineSequence().lastOrNull { it.contains("ERROR") }
            ?.substringAfter("ERROR:")?.trim() ?: raw.trim()
        val l = line.lowercase()
        val kind = when {
            "unsupported url" in l || "no suitable extractor" in l -> ErrorKind.UNSUPPORTED
            listOf("login", "log in", "private", "cookies", "sign in", "not available", "restricted")
                .any { it in l } -> ErrorKind.PRIVATE
            listOf("no video", "no media", "there is no video", "no formats", "not found", "404").any { it in l } ->
                ErrorKind.NO_MEDIA
            listOf(
                "unable to download", "timed out", "name resolution", "connection",
                "network", "urlopen", "getaddrinfo", "ssl",
            ).any { it in l } -> ErrorKind.NETWORK
            else -> ErrorKind.UNKNOWN
        }
        return EngineException(kind, line.take(300).ifBlank { null })
    }

    companion object {
        const val MAX_BATCH = 30
        private val PARTIAL = setOf("part", "ytdl", "temp", "tmp")
    }
}
