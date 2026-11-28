package dev.realitech.downloader.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import dev.realitech.downloader.BuildConfig
import dev.realitech.downloader.core.Brand
import dev.realitech.downloader.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One-time "premium_lifetime" purchase through Google Play.
 * Play is the source of truth; the last confirmed answer is cached so Premium works offline.
 */
class BillingManager(
    context: Context,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    val premium: StateFlow<Boolean> =
        combine(prefs.premiumCached, prefs.debugPremium) { owned, debug ->
            owned || (BuildConfig.DEBUG && debug)
        }.stateIn(scope, SharingStarted.Eagerly, false)

    private val _price = MutableStateFlow<String?>(null)
    /** Localised price from Play, null until the product has loaded. */
    val price: StateFlow<String?> = _price

    private var product: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        if (client.isReady) return refresh()
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingResponseCode.OK) refresh()
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** Entitlement as last stored on disk; [premium] starts false until this has been read. */
    suspend fun isPremiumCached(): Boolean =
        prefs.premiumCached.first() || (BuildConfig.DEBUG && prefs.debugPremium.first())

    /**
     * Re-reads product and ownership from Play.
     * [onResult] gets true/false for owned/not owned, or null when Play couldn't be asked.
     */
    fun refresh(onResult: ((Boolean?) -> Unit)? = null) {
        if (!client.isReady) {
            onResult?.invoke(null)
            return connect()
        }
        val products = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(Brand.PREMIUM_SKU)
                .setProductType(ProductType.INAPP)
                .build(),
        )
        client.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(products).build(),
        ) { result, details ->
            if (result.responseCode == BillingResponseCode.OK) {
                product = details.productDetailsList.firstOrNull()
                _price.value = product?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build(),
        ) { result, purchases ->
            if (result.responseCode == BillingResponseCode.OK) {
                // An OK answer without the product also covers refunds and revocations.
                val owned = handle(purchases)
                scope.launch { prefs.setPremiumCached(owned) }
                onResult?.invoke(owned)
            } else {
                onResult?.invoke(null)
            }
        }
    }

    /** @return false when the purchase sheet could not be shown. */
    fun purchase(activity: Activity): Boolean {
        val details = product ?: run { connect(); return false }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .apply { details.oneTimePurchaseOfferDetails?.offerToken?.let(::setOfferToken) }
                        .build(),
                ),
            )
            .build()
        return client.launchBillingFlow(activity, params).responseCode == BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingResponseCode.OK && purchases != null) {
            if (handle(purchases)) scope.launch { prefs.setPremiumCached(true) }
        } else if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) {
            refresh()
        }
    }

    private fun handle(purchases: List<Purchase>): Boolean {
        val owned = purchases.filter {
            Brand.PREMIUM_SKU in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED
        }
        // Play refunds purchases that aren't acknowledged within three days.
        owned.filterNot { it.isAcknowledged }.forEach {
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(it.purchaseToken).build(),
            ) {}
        }
        return owned.isNotEmpty()
    }
}
