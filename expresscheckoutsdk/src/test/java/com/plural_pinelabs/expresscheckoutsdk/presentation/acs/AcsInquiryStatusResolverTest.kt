package com.plural_pinelabs.expresscheckoutsdk.presentation.acs

import org.junit.Assert.assertEquals
import org.junit.Test

class AcsInquiryStatusResolverTest {
    @Test
    fun `processed and authorized are successful`() {
        assertEquals(AcsInquiryOutcome.SUCCESS, resolveAcsInquiryStatus("PROCESSED", "PENDING", false))
        assertEquals(AcsInquiryOutcome.SUCCESS, resolveAcsInquiryStatus("AUTHORIZED", "PENDING", true))
    }

    @Test
    fun `attempted order retries only when allowed`() {
        assertEquals(AcsInquiryOutcome.RETRY, resolveAcsInquiryStatus("ATTEMPTED", "FAILED", true))
        assertEquals(AcsInquiryOutcome.FAILURE, resolveAcsInquiryStatus("ATTEMPTED", "FAILED", false))
    }

    @Test
    fun `order status takes precedence over payment attempt status`() {
        assertEquals(AcsInquiryOutcome.FAILURE, resolveAcsInquiryStatus("FAILED", "PROCESSED", true))
        assertEquals(AcsInquiryOutcome.FAILURE, resolveAcsInquiryStatus("CANCELLED", "ATTEMPTED", true))
    }

    @Test
    fun `pending statuses keep polling`() {
        assertEquals(AcsInquiryOutcome.KEEP_POLLING, resolveAcsInquiryStatus("PENDING", "PENDING", true))
        assertEquals(AcsInquiryOutcome.KEEP_POLLING, resolveAcsInquiryStatus(null, "CREATED", false))
    }
}
