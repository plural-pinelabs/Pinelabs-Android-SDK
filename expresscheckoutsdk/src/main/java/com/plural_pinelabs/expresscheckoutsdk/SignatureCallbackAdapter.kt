package com.plural_pinelabs.expresscheckoutsdk

import com.plural_pinelabs.expresscheckoutsdk.common.BaseResult
import com.plural_pinelabs.expresscheckoutsdk.data.model.CancelTransactionResponse
import com.plural_pinelabs.expresscheckoutsdk.data.model.TransactionStatus
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.withTimeoutOrNull

internal class SignatureCallbackAdapter(
    private val callback: ExpressSDKCallbackWithSignature,
) : ExpressSDKCallback {
    private val delivered = AtomicBoolean(false)
    @Volatile private var inquiry: Inquiry? = null
    @Volatile var inquiryGeneration: Int = 0
        private set

    private data class Inquiry(
        val orderId: String,
        val status: String,
        val paymentStatus: String?,
        val signature: String?,
    ) {
        // A failed card attempt can leave the order open for another payment.
        val isFailure: Boolean
            get() = status == "FAILED" || (status == "ATTEMPTED" && paymentStatus == "FAILED")
    }

    @Synchronized
    fun clearInquiry() {
        inquiryGeneration++
        inquiry = null
    }

    @Synchronized
    fun recordInquiry(
        response: TransactionStatus,
        expectedOrder: String? = ExpressSDKObject.getFetchData()?.transactionInfo?.orderId,
        generation: Int = inquiryGeneration,
    ) {
        if (generation != inquiryGeneration || response.order_id != expectedOrder) return
        inquiry = Inquiry(response.order_id, response.status, response.paymentStatus, response.signature)
    }

    override fun onError(errorCode: String?, errorMessage: String?, errorDescription: String?, orderId: String?) {
        if (!delivered.compareAndSet(false, true)) return
        val signature = inquiry?.takeIf {
            it.orderId == orderId && if (errorCode == "1003") it.status == "PENDING" else it.isFailure
        }?.signature
        callback.onError(errorCode, errorMessage, errorDescription, orderId, signature)
    }

    override fun onSuccess(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?) {
        if (!delivered.compareAndSet(false, true)) return
        val signature = inquiry?.takeIf {
            it.orderId == orderId && (it.status == "PROCESSED" || it.status == "AUTHORIZED")
        }?.signature
        callback.onSuccess(responseCode, responseMessage, responseDescription, orderId, signature)
    }

    override fun onCancel(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?) {
        deliverCancel(responseCode, responseMessage, responseDescription, orderId, null)
    }

    private fun deliverCancel(code: String?, message: String?, description: String?, orderId: String?, signature: String?) {
        if (delivered.compareAndSet(false, true)) {
            callback.onCancel(code, message, description, orderId, signature)
        }
    }

    suspend fun deliverCheckoutCancellation(
        orderId: String?,
        response: Deferred<BaseResult<CancelTransactionResponse>?>,
        timeoutMillis: Long = 3_000,
    ) {
        val result = withTimeoutOrNull(timeoutMillis) { response.await() }
        val signature = (result as? BaseResult.Success)?.data?.signatureFor(orderId)
        deliverCancel("1001", "Cancelled", "Transaction Cancelled by User", orderId, signature)
    }
}
