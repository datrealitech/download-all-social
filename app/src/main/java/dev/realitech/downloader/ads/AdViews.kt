package dev.realitech.downloader.ads

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import dev.realitech.downloader.R

/** Native ad drawn in the app's own card style, clearly labelled as an ad. */
@Composable
fun NativeAdCard(ad: NativeAd, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainer,
    ) {
        AndroidView(
            factory = { ctx -> LayoutInflater.from(ctx).inflate(R.layout.ad_native, null) as NativeAdView },
            update = { view ->
                val headline = view.findViewById<TextView>(R.id.ad_headline)
                val body = view.findViewById<TextView>(R.id.ad_body)
                val icon = view.findViewById<ImageView>(R.id.ad_icon)
                val cta = view.findViewById<Button>(R.id.ad_cta)
                val badge = view.findViewById<TextView>(R.id.ad_badge)
                val media = view.findViewById<MediaView>(R.id.ad_media)

                headline.text = ad.headline
                headline.setTextColor(scheme.onSurface.toArgb())
                body.text = ad.body
                body.setTextColor(scheme.onSurfaceVariant.toArgb())
                body.visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE
                icon.setImageDrawable(ad.icon?.drawable)
                icon.visibility = if (ad.icon == null) View.GONE else View.VISIBLE
                badge.setTextColor(scheme.onTertiaryContainer.toArgb())
                badge.background = GradientDrawable().apply {
                    cornerRadius = radius / 2
                    color = ColorStateList.valueOf(scheme.tertiaryContainer.toArgb())
                }
                cta.text = ad.callToAction
                cta.visibility = if (ad.callToAction.isNullOrBlank()) View.GONE else View.VISIBLE
                cta.setTextColor(scheme.onSecondaryContainer.toArgb())
                cta.background = GradientDrawable().apply {
                    cornerRadius = radius
                    color = ColorStateList.valueOf(scheme.secondaryContainer.toArgb())
                }
                media.visibility = if (ad.mediaContent == null) View.GONE else View.VISIBLE

                view.headlineView = headline
                view.bodyView = body
                view.iconView = icon
                view.callToActionView = cta
                view.mediaView = media
                view.setNativeAd(ad)
            },
        )
    }
}

/** Anchored adaptive banner sized to the screen width. */
@Composable
fun BannerAd(unitId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    val adView = remember(unitId, widthDp) {
        AdView(context).apply {
            adUnitId = unitId
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
            loadAd(AdRequest.Builder().build())
        }
    }
    DisposableEffect(adView) { onDispose { adView.destroy() } }
    AndroidView(factory = { adView }, modifier = modifier.fillMaxWidth())
}
