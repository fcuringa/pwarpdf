package app.privatepdf.data

import platform.Foundation.NSError
import platform.StoreKit.SKErrorCode
import platform.StoreKit.SKPayment
import platform.StoreKit.SKPaymentQueue
import platform.StoreKit.SKPaymentTransaction
import platform.StoreKit.SKPaymentTransactionObserverProtocol
import platform.StoreKit.SKPaymentTransactionState
import platform.StoreKit.SKProduct
import platform.StoreKit.SKProductsRequest
import platform.StoreKit.SKProductsRequestDelegateProtocol
import platform.StoreKit.SKProductsResponse
import platform.StoreKit.SKRequest
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class IOSBillingManager(
    private val presenter: UIViewController,
) {
    private var productsDelegate: Any? = null
    private var transactionObserver: SKPaymentTransactionObserverProtocol? = null

    suspend fun purchasePro(): PurchaseResult = suspendCancellableCoroutine { continuation ->
        var completed = false

        fun finish(result: PurchaseResult) {
            if (completed) return
            completed = true
            transactionObserver?.let { SKPaymentQueue.defaultQueue().removeTransactionObserver(it) }
            transactionObserver = null
            productsDelegate = null
            if (continuation.isActive) continuation.resume(result)
        }

        val observer = object : NSObject(), SKPaymentTransactionObserverProtocol {
            override fun paymentQueue(queue: SKPaymentQueue, updatedTransactions: List<*>) {
                updatedTransactions.forEach { item ->
                    val transaction = item as? SKPaymentTransaction ?: return@forEach
                    when (transaction.transactionState) {
                        SKPaymentTransactionState.SKPaymentTransactionStatePurchased,
                        SKPaymentTransactionState.SKPaymentTransactionStateRestored,
                        -> {
                            queue.finishTransaction(transaction)
                            finish(PurchaseResult.Success)
                        }
                        SKPaymentTransactionState.SKPaymentTransactionStateFailed -> {
                            queue.finishTransaction(transaction)
                            val error = transaction.error
                            if (error?.code == SKErrorCode.SKErrorPaymentCancelled.value) {
                                finish(PurchaseResult.Cancelled)
                            } else {
                                finish(PurchaseResult.Error(error?.localizedDescription ?: "Purchase failed"))
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
        transactionObserver = observer
        SKPaymentQueue.defaultQueue().addTransactionObserver(observer)

        val delegate = object : NSObject(), SKProductsRequestDelegateProtocol {
            override fun productsRequest(request: SKProductsRequest, didReceiveResponse: SKProductsResponse) {
                val product = didReceiveResponse.products.firstOrNull() as? SKProduct
                if (product == null) {
                    finish(
                        PurchaseResult.Error(
                            "Pro product is unavailable. Configure '$PRO_PRODUCT_ID' in App Store Connect.",
                        ),
                    )
                    return
                }
                SKPaymentQueue.defaultQueue().addPayment(SKPayment.paymentWithProduct(product))
            }

            override fun request(request: SKRequest, didFailWithError: NSError) {
                finish(PurchaseResult.Error(didFailWithError.localizedDescription))
            }
        }
        productsDelegate = delegate
        val request = SKProductsRequest(productIdentifiers = setOf(PRO_PRODUCT_ID))
        request.delegate = delegate
        continuation.invokeOnCancellation {
            request.cancel()
            SKPaymentQueue.defaultQueue().removeTransactionObserver(observer)
        }
        request.start()
    }

    suspend fun restorePurchases(): Boolean = suspendCancellableCoroutine { continuation ->
        var completed = false
        var restored = false

        fun finish(value: Boolean) {
            if (completed) return
            completed = true
            transactionObserver?.let { SKPaymentQueue.defaultQueue().removeTransactionObserver(it) }
            transactionObserver = null
            if (continuation.isActive) continuation.resume(value)
        }

        val observer = object : NSObject(), SKPaymentTransactionObserverProtocol {
            override fun paymentQueue(queue: SKPaymentQueue, updatedTransactions: List<*>) {
                updatedTransactions.forEach { item ->
                    val transaction = item as? SKPaymentTransaction ?: return@forEach
                    when (transaction.transactionState) {
                        SKPaymentTransactionState.SKPaymentTransactionStateRestored,
                        SKPaymentTransactionState.SKPaymentTransactionStatePurchased,
                        -> {
                            restored = true
                            queue.finishTransaction(transaction)
                        }
                        SKPaymentTransactionState.SKPaymentTransactionStateFailed -> queue.finishTransaction(transaction)
                        else -> Unit
                    }
                }
            }

            override fun paymentQueueRestoreCompletedTransactionsFinished(queue: SKPaymentQueue) {
                finish(restored)
            }

            override fun paymentQueue(
                queue: SKPaymentQueue,
                restoreCompletedTransactionsFailedWithError: NSError,
            ) {
                finish(false)
            }
        }
        transactionObserver = observer
        SKPaymentQueue.defaultQueue().addTransactionObserver(observer)
        continuation.invokeOnCancellation {
            SKPaymentQueue.defaultQueue().removeTransactionObserver(observer)
        }
        SKPaymentQueue.defaultQueue().restoreCompletedTransactions()
    }

    private companion object {
        const val PRO_PRODUCT_ID = "pwarpdf_pro"
    }
}
