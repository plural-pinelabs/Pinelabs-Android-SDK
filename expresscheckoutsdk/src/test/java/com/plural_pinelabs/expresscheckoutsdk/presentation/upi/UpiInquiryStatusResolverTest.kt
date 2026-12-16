package com.plural_pinelabs.expresscheckoutsdk.presentation.upi

import org.junit.Assert.assertEquals
import org.junit.Test

class UpiInquiryStatusResolverTest {
    @Test
    fun `processed order wins over a failed payment attempt`() {
        val result = resolve(orderStatus = "PROCESSED", paymentStatus = "FAILED")

        assertEquals(UpiInquiryOutcome.SUCCESS, result.outcome)
        assertEquals("PROCESSED", result.status)
        assertEquals(UpiStatusSource.ORDER, result.source)
    }

    @Test
    fun `authorized current payment is successful`() {
        val result = resolve(orderStatus = "PENDING", paymentStatus = "authorized")

        assertEquals(UpiInquiryOutcome.SUCCESS, result.outcome)
        assertEquals("AUTHORIZED", result.status)
        assertEquals(UpiStatusSource.PAYMENT, result.source)
    }

    @Test
    fun `failed current attempt opens retry when allowed`() {
        val result = resolve(orderStatus = "ATTEMPTED", paymentStatus = "FAILED", isRetryAvailable = true)

        assertEquals(UpiInquiryOutcome.RETRY, result.outcome)
        assertEquals(UpiStatusSource.PAYMENT, result.source)
    }

    @Test
    fun `attempted current payment without retries is a failure`() {
        val result = resolve(orderStatus = "ATTEMPTED", paymentStatus = "ATTEMPTED")

        assertEquals(UpiInquiryOutcome.FAILURE, result.outcome)
    }

    @Test
    fun `pending order does not offer another attempt even when retry flag is set`() {
        val result = resolve(orderStatus = "PENDING", paymentStatus = "FAILED", isRetryAvailable = true)

        assertEquals(UpiInquiryOutcome.KEEP_POLLING, result.outcome)
    }

    @Test
    fun `attempted order with pending current payment keeps polling`() {
        val result = resolve(orderStatus = "ATTEMPTED", paymentStatus = "PENDING")

        assertEquals(UpiInquiryOutcome.KEEP_POLLING, result.outcome)
    }

    @Test
    fun `created initiated and unknown payment statuses remain unresolved`() {
        listOf("CREATED", "INITIATED", "A_NEW_STATUS", null).forEach { status ->
            assertEquals(
                UpiInquiryOutcome.KEEP_POLLING,
                resolve(orderStatus = "ATTEMPTED", paymentStatus = status).outcome,
            )
        }
    }

    @Test
    fun `failed order is terminal failure even if payment says processed`() {
        val result = resolve(orderStatus = "FAILED", paymentStatus = "PROCESSED", isRetryAvailable = true)

        assertEquals(UpiInquiryOutcome.FAILURE, result.outcome)
        assertEquals(UpiStatusSource.ORDER, result.source)
    }

    @Test
    fun `cancelled order does not open retry even when retry flag is set`() {
        val result = resolve(orderStatus = "CANCELLED", paymentStatus = "FAILED", isRetryAvailable = true)

        assertEquals(UpiInquiryOutcome.FAILURE, result.outcome)
    }

    @Test
    fun `another payment response cannot terminate active inquiry`() {
        val result = resolveUpiInquiryStatus(
            expectedOrderId = "order-1",
            expectedPaymentId = "payment-new",
            responseOrderId = "order-1",
            responsePaymentId = "payment-old",
            orderStatus = "PROCESSED",
            paymentStatus = "PROCESSED",
            isRetryAvailable = true,
        )

        assertEquals(UpiInquiryOutcome.KEEP_POLLING, result.outcome)
        assertEquals(UpiStatusSource.NONE, result.source)
    }

    @Test
    fun `another order response is ignored`() {
        val result = resolveUpiInquiryStatus(
            expectedOrderId = "order-1",
            expectedPaymentId = "payment-1",
            responseOrderId = "order-2",
            responsePaymentId = "payment-1",
            orderStatus = "PROCESSED",
            paymentStatus = "PROCESSED",
            isRetryAvailable = true,
        )

        assertEquals(UpiInquiryOutcome.KEEP_POLLING, result.outcome)
        assertEquals(UpiStatusSource.NONE, result.source)
    }

    @Test
    fun `scoped inquiry may omit response payment id`() {
        val result = resolveUpiInquiryStatus(
            expectedOrderId = "order-1",
            expectedPaymentId = "payment-1",
            responseOrderId = "order-1",
            responsePaymentId = null,
            orderStatus = "ATTEMPTED",
            paymentStatus = "FAILED",
            isRetryAvailable = true,
        )

        assertEquals(UpiInquiryOutcome.RETRY, result.outcome)
    }

    private fun resolve(
        orderStatus: String?,
        paymentStatus: String?,
        isRetryAvailable: Boolean = false,
    ): UpiInquiryResolution {
        return resolveUpiInquiryStatus(
            expectedOrderId = "order-1",
            expectedPaymentId = "payment-1",
            responseOrderId = "order-1",
            responsePaymentId = "payment-1",
            orderStatus = orderStatus,
            paymentStatus = paymentStatus,
            isRetryAvailable = isRetryAvailable,
        )
    }
}
