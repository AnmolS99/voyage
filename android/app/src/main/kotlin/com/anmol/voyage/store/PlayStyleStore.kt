package com.anmol.voyage.store

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.anmol.voyage.state.GlobeStyle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** [StyleStore] over Google Play Billing. */
class PlayStyleStore(context: Context) : StyleStore {

    override var owned by mutableStateOf<Set<GlobeStyle>?>(null)
        private set
    override var prices by mutableStateOf(emptyMap<GlobeStyle, String>())
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var products = emptyMap<GlobeStyle, ProductDetails>()
    private var purchasing: CompletableDeferred<PurchaseOutcome>? = null

    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases -> scope.launch { purchaseFinished(result, purchases.orEmpty()) } }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    init {
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.isOk) refresh()
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** On every foreground: a pending purchase may have been paid, or one refunded. */
    fun refresh() {
        scope.launch {
            val params = QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build()
            val answer = client.queryPurchasesAsync(params)
            if (answer.billingResult.isOk) owned = answer.purchasesList.flatMap { unlock(it) }.toSet()
        }
    }

    override suspend fun loadPrices() {
        val paid = GlobeStyle.entries.filter { it.productId != null }
        if (products.keys.containsAll(paid)) return
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            paid.map {
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(checkNotNull(it.productId))
                    .setProductType(ProductType.INAPP)
                    .build()
            },
        ).build()
        val details = client.queryProductDetails(params).productDetailsList.orEmpty()
        products = paid.mapNotNull { style ->
            details.find { it.productId == style.productId }?.let { style to it }
        }.toMap()
        prices = products.mapNotNull { (style, product) ->
            product.offer?.let { style to it.formattedPrice }
        }.toMap()
    }

    override suspend fun buy(activity: Activity, style: GlobeStyle): PurchaseOutcome {
        val product = products[style] ?: return PurchaseOutcome.Failed
        val item = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(product)
        product.offer?.offerToken?.let(item::setOfferToken)
        val outcome = CompletableDeferred<PurchaseOutcome>()
        purchasing?.complete(PurchaseOutcome.Cancelled)
        purchasing = outcome
        val launched = client.launchBillingFlow(
            activity,
            BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(item.build())).build(),
        )
        if (!launched.isOk) purchaseFinished(launched, emptyList())
        return outcome.await()
    }

    private suspend fun purchaseFinished(result: BillingResult, purchases: List<Purchase>) {
        val outcome = when (result.responseCode) {
            BillingResponseCode.OK -> {
                val unlocked = purchases.flatMap { unlock(it) }
                owned = owned.orEmpty() + unlocked
                if (unlocked.isEmpty()) PurchaseOutcome.Pending else PurchaseOutcome.Unlocked
            }
            BillingResponseCode.USER_CANCELED -> PurchaseOutcome.Cancelled
            else -> {
                if (result.responseCode == BillingResponseCode.ITEM_ALREADY_OWNED) refresh()
                PurchaseOutcome.Failed
            }
        }
        purchasing?.complete(outcome)
        purchasing = null
    }

    /** The styles [purchase] has paid for. Google Play refunds one left unacknowledged for three days. */
    private fun unlock(purchase: Purchase): List<GlobeStyle> {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return emptyList()
        if (!purchase.isAcknowledged) {
            val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
            scope.launch { client.acknowledgePurchase(params) }
        }
        return GlobeStyle.entries.filter { it.productId != null && it.productId in purchase.products }
    }

    companion object {
        lateinit var instance: PlayStyleStore
            private set

        fun install(context: Context) {
            instance = PlayStyleStore(context.applicationContext)
        }
    }
}

private val BillingResult.isOk get() = responseCode == BillingResponseCode.OK

private val ProductDetails.offer get() = oneTimePurchaseOfferDetailsList?.firstOrNull()
