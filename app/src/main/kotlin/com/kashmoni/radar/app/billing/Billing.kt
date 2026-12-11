package com.kashmoni.radar.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v2.0 — Radar Pro through Google Play Billing (one monthly subscription, [PRO]).
 * Play handles payment, renewal, cancellation and promo codes; this only asks "is Pro active?"
 * and starts the purchase. [onPro] is told the result (and the purchase token for the server).
 */
object Billing : PurchasesUpdatedListener {
    const val PRO = "radar_pro_monthly"

    private val _pro = MutableStateFlow<Boolean?>(null)      // null = not known yet (offline / no Play)
    val pro: StateFlow<Boolean?> = _pro.asStateFlow()
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()
    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    @Volatile var lastError: String? = null
        private set

    private var client: BillingClient? = null
    private var details: ProductDetails? = null
    private var onPro: (Boolean, String) -> Unit = { _, _ -> }

    fun init(context: Context, onPro: (active: Boolean, token: String) -> Unit) {
        if (client != null) return
        this.onPro = onPro
        client = BillingClient.newBuilder(context.applicationContext)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        connect()
    }

    private fun connect() {
        val c = client ?: return
        if (c.isReady) { refresh(); loadDetails(); return }
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                _available.value = result.responseCode == BillingClient.BillingResponseCode.OK
                if (_available.value) {
                    refresh()
                    loadDetails()
                } else {
                    lastError = result.debugMessage
                }
            }

            override fun onBillingServiceDisconnected() {
                _available.value = false
            }
        })
    }

    /** Re-reads the subscription from Play (app start, resume, "Restore purchase"). */
    fun refresh() {
        val c = client ?: return
        if (!c.isReady) { connect(); return }
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        c.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, fromQuery = true)
        }
    }

    private fun loadDetails() {
        val c = client ?: return
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRO)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        c.queryProductDetailsAsync(params) { result, found ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                lastError = result.debugMessage
                return@queryProductDetailsAsync
            }
            val d = found.productDetailsList.firstOrNull() ?: return@queryProductDetailsAsync
            details = d
            _price.value = d.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
        }
    }

    /** Opens Google Play's purchase sheet. Returns a reason when it can't. */
    fun buy(activity: Activity): String? {
        val c = client ?: return "Google Play isn't available on this phone."
        val d = details ?: run { connect(); return "Couldn't reach Google Play yet — try again in a moment." }
        val offer = d.subscriptionOfferDetails?.firstOrNull()?.offerToken ?: return "This subscription isn't on sale yet."
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(d)
                        .setOfferToken(offer)
                        .build(),
                ),
            )
            .build()
        val r = c.launchBillingFlow(activity, params)
        return if (r.responseCode == BillingClient.BillingResponseCode.OK) null else r.debugMessage.ifBlank { "Couldn't start the purchase." }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) handle(purchases, fromQuery = false)
    }

    private fun handle(purchases: List<Purchase>, fromQuery: Boolean) {
        val mine = purchases.filter { PRO in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        for (p in mine) {
            if (!p.isAcknowledged) {
                // an unacknowledged subscription is refunded by Play after 3 days
                client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
            }
        }
        val active = mine.isNotEmpty()
        if (active || fromQuery) {
            _pro.value = active
            onPro(active, mine.firstOrNull()?.purchaseToken.orEmpty())
        }
    }
}
