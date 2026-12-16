package com.plural_pinelabs.expresscheckoutsdk.presentation.upi

import com.plural_pinelabs.expresscheckoutsdk.common.Constants.AUTHORIZED_STATUS
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_ATTEMPTED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_CANCELLED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_CREATED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_FAILED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_INITIATED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_PENDING
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_STATUS
import java.util.Locale

internal enum class UpiInquiryOutcome {
    KEEP_POLLING,
    SUCCESS,
    RETRY,
    ATTEMPT_FAILED,
    FAILURE,
}

internal data class UpiInquiryResolution(
    val outcome: UpiInquiryOutcome,
    val status: String?,
    val source: UpiStatusSource,
)

internal enum class UpiStatusSource {
    NONE,
    ORDER,
    PAYMENT,
}

/**
 * Resolves an inquiry without allowing another order or payment attempt to end this UPI flow.
 *
 * Terminal order states take precedence over the payment attempt. A failed attempt can only
 * offer retry when the backend allows it and the order is no longer pending.
 */
internal fun resolveUpiInquiryStatus(
    expectedOrderId: String?,
    expectedPaymentId: String?,
    responseOrderId: String?,
    responsePaymentId: String?,
    orderStatus: String?,
    paymentStatus: String?,
    isRetryAvailable: Boolean,
): UpiInquiryResolution {
    if (!expectedOrderId.isNullOrBlank() &&
        !expectedOrderId.equals(responseOrderId, ignoreCase = true)
    ) {
        return UpiInquiryResolution(
            UpiInquiryOutcome.KEEP_POLLING,
            null,
            UpiStatusSource.NONE,
        )
    }

    if (!expectedPaymentId.isNullOrBlank() &&
        !responsePaymentId.isNullOrBlank() &&
        !expectedPaymentId.equals(responsePaymentId, ignoreCase = true)
    ) {
        return UpiInquiryResolution(
            UpiInquiryOutcome.KEEP_POLLING,
            null,
            UpiStatusSource.NONE,
        )
    }

    val normalizedOrderStatus = orderStatus.normalizedStatus()
    when (normalizedOrderStatus) {
        PROCESSED_STATUS, AUTHORIZED_STATUS -> return UpiInquiryResolution(
            UpiInquiryOutcome.SUCCESS,
            normalizedOrderStatus,
            UpiStatusSource.ORDER,
        )

        PROCESSED_FAILED, PROCESSED_CANCELLED -> return UpiInquiryResolution(
            UpiInquiryOutcome.FAILURE,
            normalizedOrderStatus,
            UpiStatusSource.ORDER,
        )
    }

    val normalizedPaymentStatus = paymentStatus.normalizedStatus()
    val paymentOutcome = normalizedPaymentStatus.toPaymentOutcome()
    val outcome = if (paymentOutcome == UpiInquiryOutcome.ATTEMPT_FAILED) {
        when {
            normalizedOrderStatus == PROCESSED_PENDING -> UpiInquiryOutcome.KEEP_POLLING
            isRetryAvailable -> UpiInquiryOutcome.RETRY
            normalizedOrderStatus == PROCESSED_ATTEMPTED -> UpiInquiryOutcome.FAILURE
            else -> UpiInquiryOutcome.ATTEMPT_FAILED
        }
    } else {
        paymentOutcome
    }
    return UpiInquiryResolution(
        outcome = outcome,
        status = normalizedPaymentStatus,
        source = if (normalizedPaymentStatus == null) {
            UpiStatusSource.NONE
        } else {
            UpiStatusSource.PAYMENT
        },
    )
}

private fun String?.normalizedStatus(): String? = this
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?.uppercase(Locale.ROOT)

private fun String?.toPaymentOutcome(): UpiInquiryOutcome = when (this) {
    PROCESSED_STATUS, AUTHORIZED_STATUS -> UpiInquiryOutcome.SUCCESS
    PROCESSED_FAILED, PROCESSED_CANCELLED, PROCESSED_ATTEMPTED ->
        UpiInquiryOutcome.ATTEMPT_FAILED
    PROCESSED_PENDING, PROCESSED_CREATED, PROCESSED_INITIATED, null ->
        UpiInquiryOutcome.KEEP_POLLING
    else -> UpiInquiryOutcome.KEEP_POLLING
}
