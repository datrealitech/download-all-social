package dev.realitech.downloader.core

import android.net.Uri
import dev.realitech.downloader.BuildConfig

/** Platforms we recognise by host. Anything else is still handed to the extractor as [OTHER]. */
enum class Platform(val id: String, val label: String, vararg hosts: String) {
    TIKTOK("tiktok", "TikTok", "tiktok.com"),
    DOUYIN("douyin", "Douyin", "douyin.com", "iesdouyin.com"),
    INSTAGRAM("instagram", "Instagram", "instagram.com", "instagr.am"),
    FACEBOOK("facebook", "Facebook", "facebook.com", "fb.watch", "fb.com"),
    X("x", "X", "x.com", "twitter.com", "t.co"),
    YOUTUBE("youtube", "YouTube", "youtube.com", "youtu.be"),
    PINTEREST("pinterest", "Pinterest", "pin.it"),
    REDDIT("reddit", "Reddit", "reddit.com", "redd.it"),
    SNAPCHAT("snapchat", "Snapchat", "snapchat.com"),
    LINKEDIN("linkedin", "LinkedIn", "linkedin.com"),
    BLUESKY("bluesky", "Bluesky", "bsky.app"),
    VIMEO("vimeo", "Vimeo", "vimeo.com"),
    DAILYMOTION("dailymotion", "Dailymotion", "dailymotion.com", "dai.ly"),
    TWITCH("twitch", "Twitch", "twitch.tv"),
    TUMBLR("tumblr", "Tumblr", "tumblr.com"),
    BILIBILI("bilibili", "Bilibili", "bilibili.com", "b23.tv"),
    VK("vk", "VK", "vk.com", "vkvideo.ru"),
    SOUNDCLOUD("soundcloud", "SoundCloud", "soundcloud.com"),
    OTHER("other", "Web");

    val hosts: List<String> = hosts.toList()

    private fun matches(host: String): Boolean =
        hosts.any { host == it || host.endsWith(".$it") } ||
            // Pinterest uses one domain per country (pinterest.co.uk, pinterest.de, ...)
            (this == PINTEREST && (host.startsWith("pinterest.") || host.contains(".pinterest.")))

    companion object {
        fun byId(id: String): Platform? = entries.firstOrNull { it.id == id }

        fun of(url: String): Platform {
            val host = runCatching { Uri.parse(url).host }.getOrNull()?.lowercase() ?: return OTHER
            return entries.firstOrNull { it != OTHER && it.matches(host) } ?: OTHER
        }
    }
}

/** What this build of the series is: which platforms it takes and what it is called on disk. */
object Brand {
    const val FOLDER = "SaveKit"
    const val PREMIUM_SKU = "premium_lifetime"
    const val UNIVERSAL_APP_ID = "dev.realitech.downloader.universal"

    val platforms: List<Platform> =
        BuildConfig.BRAND_PLATFORMS.split(',').mapNotNull { Platform.byId(it.trim()) }

    val isUniversal: Boolean get() = platforms.isEmpty()

    fun accepts(p: Platform): Boolean = isUniversal || p in platforms

    /** Platforms advertised on the home screen. */
    val showcase: List<Platform>
        get() = if (isUniversal) {
            listOf(
                Platform.TIKTOK, Platform.INSTAGRAM, Platform.FACEBOOK, Platform.X,
                Platform.PINTEREST, Platform.REDDIT, Platform.LINKEDIN, Platform.BLUESKY,
            )
        } else platforms
}

enum class ErrorKind {
    INVALID_LINK, WRONG_APP, YOUTUBE_BLOCKED,
    UNSUPPORTED, PRIVATE, NETWORK, NO_MEDIA, INTERRUPTED, UNKNOWN;

    companion object {
        fun parse(stored: String?): Pair<ErrorKind, String?> {
            if (stored == null) return UNKNOWN to null
            val name = stored.substringBefore('|')
            val detail = stored.substringAfter('|', "").ifBlank { null }
            return (entries.firstOrNull { it.name == name } ?: UNKNOWN) to detail
        }
    }
}

object Links {
    private val URL = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** Share sheets usually send "caption text https://link", so pull the link out. */
    fun extract(text: String?): String? =
        text?.let { URL.find(it)?.value?.trimEnd('.', ',', ')', '!', '?') }

    /** Validates a link for this build; null means good to go. */
    fun reject(url: String): ErrorKind? {
        val p = Platform.of(url)
        return when {
            p == Platform.YOUTUBE && !BuildConfig.ALLOW_YOUTUBE -> ErrorKind.YOUTUBE_BLOCKED
            !Brand.accepts(p) -> ErrorKind.WRONG_APP
            else -> null
        }
    }
}
