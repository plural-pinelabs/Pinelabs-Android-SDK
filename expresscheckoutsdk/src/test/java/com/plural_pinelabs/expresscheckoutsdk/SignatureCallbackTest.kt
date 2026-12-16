package com.plural_pinelabs.expresscheckoutsdk

import com.google.gson.Gson
import com.plural_pinelabs.expresscheckoutsdk.common.BaseResult
import com.plural_pinelabs.expresscheckoutsdk.data.model.CancelTransactionResponse
import com.plural_pinelabs.expresscheckoutsdk.data.model.TransactionStatusResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignatureCallbackTest {
    @Test
    fun successUsesInquiryWithoutRequiringPaymentId() {
        val response = inquiry("AUTHORIZED", "\"backend-signature\"")
        val callback = RecordingCallback()
        val adapter = SignatureCallbackAdapter(callback)
        adapter.recordInquiry(response.data, "order")
        adapter.onSuccess("200", "success", "Transaction Successful", "order")
        assertEquals(listOf("backend-signature"), callback.successSignatures)
        assertNull(inquiry("AUTHORIZED", "null").data.signature)
        assertNull(inquiry("AUTHORIZED", """{"unexpected":true}""").data.signature)
    }

    @Test
    fun failureUsesLatestFailedInquiryForTheSameOrder() {
        for ((latest, expected) in listOf(
            inquiry("FAILED", "\"failed\"") to "failed",
            inquiry("FAILED", "null") to null,
            inquiry("PENDING", "\"pending\"") to null,
            inquiry("FAILED", "\"other\"", orderId = "other") to null,
        )) {
            val callback = RecordingCallback()
            val adapter = SignatureCallbackAdapter(callback)
            adapter.recordInquiry(inquiry("PENDING", "\"old\"").data, "order")
            adapter.recordInquiry(latest.data, "order")
            adapter.onError("1000", "Failure", "Description", "order")
            assertEquals(listOf(expected), callback.errorSignatures)
            assertEquals(listOf("1000", "Failure", "Description", "order"), callback.lastErrorFields)
        }
    }

    @Test
    fun failureUsesSignatureWhenTheOrderIsAttemptedAndThePaymentFailed() {
        for ((paymentStatus, expected) in listOf("FAILED" to "attempt-signature", "PENDING" to null)) {
            val response = Gson().fromJson(
                """{"data":{"order_id":"order","status":"ATTEMPTED","payment_status":"$paymentStatus","signature":"attempt-signature"}}""",
                TransactionStatusResponse::class.java,
            )
            val callback = RecordingCallback()
            val adapter = SignatureCallbackAdapter(callback)
            adapter.recordInquiry(response.data, "order")
            adapter.onError("1000", "Failure", "Description", "order")

            assertEquals(listOf(expected), callback.errorSignatures)
            assertEquals(listOf("1000", "Failure", "Description", "order"), callback.lastErrorFields)
        }
    }

    @Test
    fun retryIgnoresPreviousAttemptInquiry() {
        val callback = RecordingCallback()
        val adapter = SignatureCallbackAdapter(callback)
        val oldGeneration = adapter.inquiryGeneration
        adapter.clearInquiry()
        adapter.recordInquiry(inquiry("FAILED", "\"old\"").data, "order", oldGeneration)
        adapter.onError("1000", "Failure", "Description", "order")
        assertEquals(listOf(null), callback.errorSignatures)
    }

    @Test
    fun cancelUsesApiResponseAndIgnoresMismatchedOrder() = runBlocking {
        for ((body, expected) in listOf(
            """{"responseData":{"order_id":"order","signature":"cancel"}}""" to "cancel",
            """{"data":{"responseData":{"order_id":"order","signature":"wrapped"}}}""" to "wrapped",
            """{"data":{"order_id":"order","signature":"direct"}}""" to "direct",
            """{"responseData":{"order_id":"other","signature":"unrelated"}}""" to null,
            """{"response_code":1,"response_message":"SUCCESS"}""" to null,
        )) {
            val callback = RecordingCallback()
            val adapter = SignatureCallbackAdapter(callback)
            adapter.recordInquiry(inquiry("FAILED", "\"inquiry-signature\"").data, "order")
            val response = Gson().fromJson(body, CancelTransactionResponse::class.java)
            adapter.deliverCheckoutCancellation("order", CompletableDeferred(BaseResult.Success(response)))
            assertEquals(listOf(expected), callback.cancelSignatures)
        }
    }

    @Test
    fun cancelErrorAndTimeoutDeliverNullOnlyOnce() = runBlocking {
        val callback = RecordingCallback()
        val adapter = SignatureCallbackAdapter(callback)
        val lateResponse = CompletableDeferred<BaseResult<CancelTransactionResponse>?>()
        adapter.deliverCheckoutCancellation("order", lateResponse, timeoutMillis = 1)
        lateResponse.complete(BaseResult.Success(CancelTransactionResponse(1, "SUCCESS")))
        adapter.deliverCheckoutCancellation("order", lateResponse)
        assertEquals(listOf(null), callback.cancelSignatures)

        val errorCallback = RecordingCallback()
        SignatureCallbackAdapter(errorCallback).deliverCheckoutCancellation(
            "order", CompletableDeferred(BaseResult.Error("500", "HTTP_ERROR", "Server error")),
        )
        assertEquals(listOf(null), errorCallback.cancelSignatures)
    }

    @Test
    fun merchantCanOptIntoOnlySuccessAndKeepOriginalErrorAndCancelMethods() {
        val callback = object : LegacyCallback(), ExpressSDKCallbackWithSignature {
            override fun onSuccess(
                responseCode: String?, responseMessage: String?, responseDescription: String?,
                orderId: String?, signature: String?,
            ) = Unit
        }
        SignatureCallbackAdapter(callback).onError("1000", "Failure", "Description", "order")
        SignatureCallbackAdapter(callback).onCancel("1001", "Cancelled", "Description", "order")
        assertEquals(listOf("1000", "Failure", "Description", "order"), callback.lastErrorFields)
        assertEquals(1, callback.cancelCount)
    }

    private fun inquiry(status: String, signature: String, orderId: String = "order"): TransactionStatusResponse =
        Gson().fromJson(
            """{"data":{"order_id":"$orderId","status":"$status","signature":$signature}}""",
            TransactionStatusResponse::class.java,
        )

    private open class LegacyCallback : ExpressSDKCallback {
        var lastErrorFields: List<String?> = emptyList()
        var cancelCount = 0

        override fun onSuccess(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?) = Unit

        override fun onError(errorCode: String?, errorMessage: String?, errorDescription: String?, orderId: String?) {
            lastErrorFields = listOf(errorCode, errorMessage, errorDescription, orderId)
        }

        override fun onCancel(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?) {
            cancelCount++
        }
    }

    private class RecordingCallback : LegacyCallback(), ExpressSDKCallbackWithSignature {
        val successSignatures = mutableListOf<String?>()
        val errorSignatures = mutableListOf<String?>()
        val cancelSignatures = mutableListOf<String?>()

        override fun onSuccess(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?, signature: String?) {
            successSignatures.add(signature)
        }

        override fun onError(errorCode: String?, errorMessage: String?, errorDescription: String?, orderId: String?, signature: String?) {
            onError(errorCode, errorMessage, errorDescription, orderId)
            errorSignatures.add(signature)
        }

        override fun onCancel(responseCode: String?, responseMessage: String?, responseDescription: String?, orderId: String?, signature: String?) {
            cancelSignatures.add(signature)
        }
    }
}
