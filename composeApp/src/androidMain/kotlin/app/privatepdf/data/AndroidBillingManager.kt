package app.privatepdf.data

import android.app.Activity
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class AndroidBillingManager(
    private val activity: Activity,
) {
    suspend fun purchasePro(): PurchaseResult = suspendCancellableCoroutine { continuation ->
        var client: BillingClient? = null
        var completed = false

        fun finish(result: PurchaseResult) {
            if (completed) return
            completed = true
            runCatching { client?.endConnection() }
            if (continuation.isActive) continuation.resume(result)
        }

        fun handlePurchase(purchase: Purchase) {
            if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
                finish(PurchaseResult.Error("Purchase is not complete"))
                return
            }
            if (purchase.isAcknowledged) {
                finish(PurchaseResult.Success)
                return
            }
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            client?.acknowledgePurchase(params) { result ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    finish(PurchaseResult.Success)
                } else {
                    finish(PurchaseResult.Error(result.debugMessage))
                }
            }
        }

        val listener = PurchasesUpdatedListener { result, purchases ->
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    val purchase = purchases?.firstOrNull { PRO_PRODUCT_ID in it.products }
                    if (purchase == null) finish(PurchaseResult.Error("Pro purchase was not returned"))
                    else handlePurchase(purchase)
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> finish(PurchaseResult.Cancelled)
                else -> finish(PurchaseResult.Error(result.debugMessage))
            }
        }
        client = BillingClient.newBuilder(activity)
            .setListener(listener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
            )
            .build()
        val billingClient = client
        continuation.invokeOnCancellation {
            runCatching { billingClient?.endConnection() }
        }
        billingClient?.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    finish(PurchaseResult.Error(result.debugMessage))
                    return
                }
                val product = QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRO_PRODUCT_ID)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
                val params = QueryProductDetailsParams.newBuilder()
                    .setProductList(listOf(product))
                    .build()
                billingClient?.queryProductDetailsAsync(params) { productResult, details ->
                    val productDetails = details.firstOrNull()
                    if (productResult.responseCode != BillingClient.BillingResponseCode.OK || productDetails == null) {
                        finish(
                            PurchaseResult.Error(
                                "Pro product is unavailable. Configure '$PRO_PRODUCT_ID' as a one-time product in Play Console. " +
                                    productResult.debugMessage,
                            ),
                        )
                        return@queryProductDetailsAsync
                    }
                    val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(productDetails)
                        .build()
                    val flowParams = BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(listOf(productParams))
                        .build()
                    activity.runOnUiThread {
                        val flowResult = billingClient?.launchBillingFlow(activity, flowParams)
                        if (flowResult?.responseCode != BillingClient.BillingResponseCode.OK) {
                            finish(PurchaseResult.Error(flowResult?.debugMessage ?: "Unable to launch purchase"))
                        }
                    }
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    suspend fun restorePurchases(): Boolean = suspendCancellableCoroutine { continuation ->
        var client: BillingClient? = null
        var completed = false

        fun finish(restored: Boolean) {
            if (completed) return
            completed = true
            runCatching { client?.endConnection() }
            if (continuation.isActive) continuation.resume(restored)
        }

        client = BillingClient.newBuilder(activity)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
            )
            .build()
        val billingClient = client
        continuation.invokeOnCancellation {
            runCatching { billingClient?.endConnection() }
        }
        billingClient?.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    finish(false)
                    return
                }
                val params = QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
                billingClient?.queryPurchasesAsync(params) { purchaseResult, purchases ->
                    val restored = purchaseResult.responseCode == BillingClient.BillingResponseCode.OK &&
                        purchases.any {
                            PRO_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED
                        }
                    finish(restored)
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private companion object {
        const val PRO_PRODUCT_ID = "pwarpdf_pro"
    }
}
