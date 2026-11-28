package dev.realitech.downloader.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import dev.realitech.downloader.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Ads for free users: a native card on Home, a banner on Downloads and a capped
 * interstitial after starting a download. Premium users never load the SDK's ads.
 */
class AdsManager(
    private val app: Context,
    private val premium: StateFlow<Boolean>,
    private val scope: CoroutineScope,
) {
    private val _native = MutableStateFlow<NativeAd?>(null)
    val native: StateFlow<NativeAd?> = _native

    private val _ready = MutableStateFlow(false)
    /** True once consent is settled and the SDK may request ads. */
    val ready: StateFlow<Boolean> = _ready

    private val _privacyOptions = MutableStateFlow(false)
    /** Whether the user must be offered a way to change ad privacy choices (GDPR etc.). */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptions

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var downloadsStarted = 0
    private var lastInterstitialAt = 0L

    val bannerUnit: String get() = unit(BuildConfig.ADMOB_BANNER, "ca-app-pub-3940256099942544/9214589741")
    private val nativeUnit get() = unit(BuildConfig.ADMOB_NATIVE, "ca-app-pub-3940256099942544/2247696110")
    private val interstitialUnit get() = unit(BuildConfig.ADMOB_INTERSTITIAL, "ca-app-pub-3940256099942544/1033173712")

    // Debug builds must never request real ads: clicks from testing get accounts suspended.
    private fun unit(real: String, test: String) = if (BuildConfig.DEBUG) test else real

    init {
        scope.launch {
            premium.collect { isPremium ->
                if (isPremium) {
                    _native.value?.destroy()
                    _native.value = null
                    interstitial = null
                }
            }
        }
    }

    /** Runs the consent flow (shown only where the law requires it), then starts the SDK. */
    fun start(activity: Activity) {
        if (premium.value || _ready.value) return
        val consent = UserMessagingPlatform.getConsentInformation(app)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    onConsentSettled(consent)
                }
            },
            { onConsentSettled(consent) },
        )
        // Consent from an earlier session is still valid, so don't wait for the network.
        onConsentSettled(consent)
    }

    private fun onConsentSettled(consent: ConsentInformation) {
        _privacyOptions.value = consent.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        if (!consent.canRequestAds() || _ready.value || premium.value) return
        _ready.value = true
        scope.launch(Dispatchers.IO) {
            MobileAds.initialize(app) {}
            launch(Dispatchers.Main) {
                loadNative()
                loadInterstitial()
            }
        }
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {}
    }

    fun loadNative() {
        if (premium.value || !_ready.value) return
        AdLoader.Builder(app, nativeUnit)
            .forNativeAd { ad ->
                if (premium.value) return@forNativeAd ad.destroy()
                _native.value?.destroy()
                _native.value = ad
            }
            .build()
            .loadAd(AdRequest.Builder().build())
    }

    private fun loadInterstitial() {
        if (premium.value || !_ready.value || interstitial != null || loadingInterstitial) return
        loadingInterstitial = true
        InterstitialAd.load(
            app, interstitialUnit, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    loadingInterstitial = false
                    interstitial = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loadingInterstitial = false
                }
            },
        )
    }

    /**
     * Call when a download has been started. Shows a full-screen ad on every second
     * download at most, never on the first, and never within [MIN_GAP_MS] of the last.
     */
    fun onDownloadStarted(activity: Activity) {
        if (premium.value) return
        downloadsStarted++
        val now = SystemClock.elapsedRealtime()
        val due = downloadsStarted % 2 == 0 && (lastInterstitialAt == 0L || now - lastInterstitialAt > MIN_GAP_MS)
        val ad = interstitial
        if (!due || ad == null) return loadInterstitial()
        interstitial = null
        lastInterstitialAt = now
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = loadInterstitial()
        }
        ad.show(activity)
    }

    private companion object {
        const val MIN_GAP_MS = 90_000L
    }
}
