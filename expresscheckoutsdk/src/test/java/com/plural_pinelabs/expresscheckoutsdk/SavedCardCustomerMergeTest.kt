package com.plural_pinelabs.expresscheckoutsdk

import com.plural_pinelabs.expresscheckoutsdk.data.model.CustomerInfo
import com.plural_pinelabs.expresscheckoutsdk.data.model.SavedCardDataObject
import com.plural_pinelabs.expresscheckoutsdk.data.model.SavedCardTokens
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedCardCustomerMergeTest {
    private val savedCard = SavedCardTokens(
        tokenId = "test-token",
        expiredAt = "",
        cardData = SavedCardDataObject("1234", "VISA", "Test Bank", true),
    )

    @Test
    fun `address response without tokens keeps cards from fetch`() {
        val fetched = CustomerInfo(tokens = listOf(savedCard), totalTokens = 1, mobileNo = "9999999999")
        val addressResponse = CustomerInfo(emailId = "customer@example.com")

        val merged = mergeCustomerInfoPreservingSavedCards(fetched, addressResponse)

        assertEquals(listOf(savedCard), merged?.tokens)
        assertEquals(1, merged?.totalTokens)
        assertEquals("9999999999", merged?.mobileNo)
        assertEquals("customer@example.com", merged?.emailId)
    }

    @Test
    fun `explicit empty token list from server clears previous cards`() {
        val fetched = CustomerInfo(tokens = listOf(savedCard), totalTokens = 1)
        val addressResponse = CustomerInfo(tokens = emptyList(), totalTokens = 0)

        val merged = mergeCustomerInfoPreservingSavedCards(fetched, addressResponse)

        assertEquals(emptyList<SavedCardTokens>(), merged?.tokens)
        assertEquals(0, merged?.totalTokens)
    }
}
