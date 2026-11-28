package dev.realitech.downloader.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.realitech.downloader.App
import dev.realitech.downloader.core.ErrorKind
import dev.realitech.downloader.core.Links
import dev.realitech.downloader.data.DownloadItem
import dev.realitech.downloader.engine.EngineException
import dev.realitech.downloader.engine.MediaInfo
import dev.realitech.downloader.engine.Quality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FetchState {
    data object Idle : FetchState
    data object Loading : FetchState
    data class Ready(val info: MediaInfo) : FetchState
    data class Failed(val kind: ErrorKind, val detail: String? = null) : FetchState
}

enum class EngineUpdate { IDLE, RUNNING, UPDATED, LATEST, FAILED }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as App).container

    var url by mutableStateOf("")
        private set
    var fetch by mutableStateOf<FetchState>(FetchState.Idle)
        private set
    var engineUpdate by mutableStateOf(EngineUpdate.IDLE)
        private set
    var engineVersion by mutableStateOf("–")
        private set

    private var fetchJob: Job? = null

    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val downloads = c.repo.items.state(emptyList())
    val progress = c.repo.progress
    val premium = c.billing.premium
    val price = c.billing.price
    /** null until read from disk, so the first frame doesn't flash the wrong screen. */
    val onboarded = c.prefs.onboarded.let { flow ->
        kotlinx.coroutines.flow.flow<Boolean?> { flow.collect { emit(it) } }.state(null)
    }
    val privateDefault = c.prefs.privateDefault.state(false)
    val debugPremium = c.prefs.debugPremium.state(false)
    val ads get() = c.ads
    val billing get() = c.billing
    val saver get() = c.saver

    fun onUrlChange(text: String) {
        url = text
        if (fetch is FetchState.Failed) fetch = FetchState.Idle
    }

    /** A link arrived from the share sheet or clipboard: fill it in and go. */
    fun onIncomingText(text: String?): Boolean {
        val link = Links.extract(text) ?: return false
        url = link
        submit()
        return true
    }

    fun submit() {
        val link = Links.extract(url.trim())
        if (link == null) {
            fetch = FetchState.Failed(ErrorKind.INVALID_LINK)
            return
        }
        Links.reject(link)?.let {
            fetch = FetchState.Failed(it)
            return
        }
        fetchJob?.cancel()
        fetch = FetchState.Loading
        fetchJob = viewModelScope.launch {
            fetch = try {
                FetchState.Ready(c.engine.fetchInfo(link))
            } catch (e: EngineException) {
                FetchState.Failed(e.kind, e.detail)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                FetchState.Failed(ErrorKind.UNKNOWN, e.message)
            }
        }
    }

    fun dismissFetch() {
        fetchJob?.cancel()
        fetch = FetchState.Idle
    }

    fun startDownload(info: MediaInfo, quality: Quality, batch: Boolean, private: Boolean) {
        val isPremium = premium.value
        viewModelScope.launch {
            // Premium features are re-checked here, not only in the UI.
            c.repo.enqueue(info, quality, batch && isPremium, private && isPremium)
        }
        url = ""
        fetch = FetchState.Idle
    }

    /** Link the user was looking up when a site demanded a login; drives the sign-in screen. */
    var signInFor by mutableStateOf<String?>(null)
        private set
    var signedIn by mutableStateOf(c.logins.hasAny)
        private set

    fun loginUrl(url: String) = c.logins.loginUrl(url)

    fun startSignIn() {
        signInFor = Links.extract(url.trim())
    }

    fun cancelSignIn() {
        signInFor = null
    }

    /** Stores the session the user just created and tries the link again with it. */
    fun finishSignIn() {
        val link = signInFor ?: return
        signInFor = null
        viewModelScope.launch {
            withContext(Dispatchers.IO) { c.logins.capture(c.logins.domainsFor(link)) }
            signedIn = c.logins.hasAny
            submit()
        }
    }

    fun signOutEverywhere() {
        c.logins.clear()
        signedIn = false
    }

    suspend fun resumeQueued() = c.repo.resumeQueued()

    fun retry(item: DownloadItem) = viewModelScope.launch { c.repo.retry(item) }
    fun cancel(item: DownloadItem) = viewModelScope.launch { c.repo.cancel(item) }
    fun delete(item: DownloadItem) = viewModelScope.launch { c.repo.delete(item) }

    fun finishOnboarding() = viewModelScope.launch { c.prefs.setOnboarded() }
    fun setPrivateDefault(v: Boolean) = viewModelScope.launch { c.prefs.setPrivateDefault(v) }
    fun setDebugPremium(v: Boolean) = viewModelScope.launch { c.prefs.setDebugPremium(v) }

    fun loadEngineVersion() = viewModelScope.launch { engineVersion = c.engine.version() }

    fun updateEngine() {
        if (engineUpdate == EngineUpdate.RUNNING) return
        engineUpdate = EngineUpdate.RUNNING
        viewModelScope.launch {
            engineUpdate = runCatching { c.engine.update() }.fold(
                onSuccess = {
                    c.prefs.setLastEngineUpdate(System.currentTimeMillis())
                    if (it) EngineUpdate.UPDATED else EngineUpdate.LATEST
                },
                onFailure = { EngineUpdate.FAILED },
            )
            engineVersion = c.engine.version()
        }
    }
}
