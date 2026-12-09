package com.plural_pinelabs.expresscheckoutsdk.presentation.card

import android.util.Log
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKObject
import com.plural_pinelabs.expresscheckoutsdk.common.Constants
import com.plural_pinelabs.expresscheckoutsdk.common.Utils
import com.plural_pinelabs.expresscheckoutsdk.data.model.CardMetaData
import com.plural_pinelabs.expresscheckoutsdk.data.model.CardTokenData
import com.plural_pinelabs.expresscheckoutsdk.data.model.CustomerData
import com.plural_pinelabs.expresscheckoutsdk.data.model.Extra
import com.plural_pinelabs.expresscheckoutsdk.data.model.ProcessPaymentRequest
import com.plural_pinelabs.expresscheckoutsdk.data.model.SavedCardTokens

internal fun createSavedCardPaymentRequest(card: SavedCardTokens): ProcessPaymentRequest? {
    val fetchData = ExpressSDKObject.getFetchData()
    val paymentData = fetchData?.paymentData ?: run {
        Log.e("ExpressSavedCard", "Saved-card request stopped: payment data missing")
        return null
    }
    val customerInfo = fetchData.customerInfo
    val baseAmount = paymentData.paymentAmount?.amount ?: paymentData.originalTxnAmount?.amount ?: ExpressSDKObject.getAmount()
    val currency = paymentData.paymentAmount?.currency ?: paymentData.originalTxnAmount?.currency ?: ExpressSDKObject.getCurrency()
    if (baseAmount <= 0 || currency.isBlank()) {
        Log.e("ExpressSavedCard", "Saved-card request stopped: amount or currency missing")
        return null
    }
    val selectedFee = resolveSavedCardConvenienceFee(fetchData.convenienceFeesInfo, card.cardData.networkName)
    val amount = resolveCardPaymentAmount(baseAmount, selectedFee, false, 0)
    val request = ProcessPaymentRequest(
        card_token_data = CardTokenData(card.tokenId, card.cvvInput, card.cardData.last4Digit),
        customer_data = CustomerData(
            emailId = listOf(customerInfo?.emailId, customerInfo?.email_id).firstOrNull { !it.isNullOrBlank() } ?: "",
            mobileNo = listOf(customerInfo?.mobileNumber, customerInfo?.mobileNo, customerInfo?.mobile_number).firstOrNull { !it.isNullOrBlank() } ?: "",
            customerId = listOf(customerInfo?.customerId, customerInfo?.customer_id).firstOrNull { !it.isNullOrBlank() } ?: "",
        ),
        extras = Extra(
            payment_mode = arrayListOf(Constants.CREDIT_DEBIT_ID),
            payment_amount = amount,
            payment_currency = currency,
            card_last4 = null,
            redeemable_amount = null,
            registered_mobile_number = null,
            txn_mode = null,
            device_info = null,
            risk_validation_details = null,
            dcc_status = null,
            sdk_data = null,
            is_final_part_payment = null,
        ),
        convenience_fee_data = selectedFee?.let(Utils::getConvenienceFeesRequest),
        card_meta_data = selectedFee?.let { fee ->
            CardMetaData(
                scheme_name = fee.networkType ?: card.cardData.networkName,
                card_type = fee.cardType ?: "CREDIT",
            )
        },
    )
    card.cvvInput = null
    Log.i("ExpressSavedCard", "Saved-card request ready: amountPresent=${amount > 0}, currencyPresent=${currency.isNotBlank()}, convenienceFeePresent=${selectedFee != null}, customerMobilePresent=${!request.customer_data?.mobileNo.isNullOrBlank()}, customerEmailPresent=${!request.customer_data?.emailId.isNullOrBlank()}, customerIdPresent=${!request.customer_data?.customerId.isNullOrBlank()}")
    return request
}
