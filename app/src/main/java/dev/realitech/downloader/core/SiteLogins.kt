package dev.realitech.downloader.core

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import java.io.File

/**
 * Many platforms only serve video to a signed-in browser. The user signs in on the site
 * itself inside a WebView; the resulting session cookies are written to a cookie file the
 * extractor reads. Cookies never leave the device.
 */
class SiteLogins(context: Context) {
    /** Netscape-format cookie file, the format the extractor's `--cookies` option takes. */
    val file = File(context.filesDir, "cookies.txt")

    val hasAny: Boolean get() = file.length() > HEADER.length

    /** Where to send the user to sign in for [url]'s site. */
    fun loginUrl(url: String): String = when (Platform.of(url)) {
        Platform.INSTAGRAM -> "https://www.instagram.com/accounts/login/"
        Platform.FACEBOOK -> "https://m.facebook.com/login/"
        Platform.X -> "https://x.com/i/flow/login"
        Platform.TIKTOK -> "https://www.tiktok.com/login"
        Platform.REDDIT -> "https://www.reddit.com/login/"
        Platform.LINKEDIN -> "https://www.linkedin.com/login"
        Platform.VIMEO -> "https://vimeo.com/log_in"
        Platform.PINTEREST -> "https://www.pinterest.com/login/"
        // Elsewhere, the post itself: the site will ask for a login if it wants one.
        else -> url
    }

    /** Sites whose cookies matter for [url]: the platform's known domains plus the link's own. */
    fun domainsFor(url: String): List<String> {
        val own = runCatching { Uri.parse(url).host }.getOrNull()?.lowercase()?.removePrefix("www.")
        return (Platform.of(url).hosts + listOfNotNull(own)).distinct()
    }

    /** Copies the WebView's current cookies for [domains] into the cookie file. */
    fun capture(domains: List<String>) {
        val manager = CookieManager.getInstance()
        manager.flush()
        val kept = existingLines().filterNot { line -> domains.any { line.startsWith(".$it\t") } }
        val fresh = domains.flatMap { domain ->
            // CookieManager only answers per URL and drops attributes, so ask for the usual
            // hosts and record each cookie against the whole domain.
            listOf("https://$domain/", "https://www.$domain/", "https://m.$domain/")
                .flatMap { manager.getCookie(it)?.split(';').orEmpty() }
                .mapNotNull { pair ->
                    val name = pair.substringBefore('=').trim()
                    val value = pair.substringAfter('=', "").trim()
                    if (name.isEmpty() || '\t' in name || '\t' in value) null else name to value
                }
                .distinctBy { it.first }
                .map { (name, value) -> listOf(".$domain", "TRUE", "/", "TRUE", EXPIRES, name, value).joinToString("\t") }
        }
        file.writeText(HEADER + (kept + fresh).joinToString("") { "$it\n" })
    }

    /** Signs out everywhere: forgets the WebView's cookies and the exported file. */
    fun clear() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        file.delete()
    }

    private fun existingLines(): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() && !it.startsWith("#") } else emptyList()

    private companion object {
        const val HEADER = "# Netscape HTTP Cookie File\n"
        // Session cookies carry no expiry in CookieManager; give them one so they are not discarded.
        val EXPIRES = (System.currentTimeMillis() / 1000 + 180L * 24 * 3600).toString()
    }
}
