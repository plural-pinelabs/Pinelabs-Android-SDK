package com.plural_pinelabs.expresscheckoutsdk.presentation.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKObject
import com.plural_pinelabs.expresscheckoutsdk.R
import com.plural_pinelabs.expresscheckoutsdk.common.BaseResult
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.AUTHORIZED_STATUS
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.BRAND_WALLET_ID
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.NET_BANKING
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PAYMENT_REFERENCE_TYPE_CARD
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_ATTEMPTED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_CANCELLED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_CREATED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_FAILED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_PENDING
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_STATUS
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.UPI_ID
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.WALLET_ID
import com.plural_pinelabs.expresscheckoutsdk.common.NetworkHelper
import com.plural_pinelabs.expresscheckoutsdk.common.SuccessViewModelFactory
import com.plural_pinelabs.expresscheckoutsdk.common.Utils
import com.plural_pinelabs.expresscheckoutsdk.common.Utils.formatToReadableDate
import com.plural_pinelabs.expresscheckoutsdk.data.model.LogResponse
import com.plural_pinelabs.expresscheckoutsdk.data.model.TransactionStatusResponse
import com.plural_pinelabs.expresscheckoutsdk.logger.SdkLogger
import com.plural_pinelabs.expresscheckoutsdk.presentation.LandingActivity
import com.plural_pinelabs.expresscheckoutsdk.presentation.ordersummary.SubtotalRVAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SuccessFragment : Fragment() {
    private lateinit var successParentLayout: ScrollView
    private lateinit var orderNumberLabelText: TextView
    private lateinit var orderNumberValueText: TextView
    private lateinit var dateTimeLabelText: TextView
    private lateinit var dateTimeValueText: TextView
    private lateinit var transactionIdLabelText: TextView
    private lateinit var transactionIdValueText: TextView

    private lateinit var amountPaidValue: TextView

    //  private lateinit var originalPaidValue: TextView
    private lateinit var cardNameView: TextView
    private lateinit var cardLast4DigitsText: TextView
    private lateinit var paymentIcon: ImageView
    private lateinit var cardsDivider: View
    private lateinit var cardDotsView: ImageView
    private lateinit var continueToMerchantButton: TextView
    private lateinit var reDirectingText: TextView
    private lateinit var subtotalRecylerView: RecyclerView

    private lateinit var viewModel: SuccessViewModel
    private var bottomSheetDialog: BottomSheetDialog? = null

    private var timerJob: Job? = null


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        viewModel = ViewModelProvider(
            this, SuccessViewModelFactory(NetworkHelper(requireContext()))
        )[SuccessViewModel::class.java]
        return inflater.inflate(R.layout.fragment_success, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Keep the user here until the existing return-to-merchant flow completes.
                }
            }
        )
        setUpViews(view)
        observeViewModel()
        val confirmedStatus = ExpressSDKObject.getConfirmedTransactionStatus()
        if (confirmedStatus != null) {
            // UPI has already reached an authoritative terminal success. Reuse that exact
            // payment-scoped response instead of issuing a second unscoped inquiry.
            updateViews(
                response = confirmedStatus,
                preferredPaymentId = ExpressSDKObject.getProcessPaymentResponse()?.payment_id,
                includeAuthorized = true,
            )
            handleTimer()
        } else {
            viewModel.getTransactionStatus(ExpressSDKObject.getToken())
        }
    }

    private fun setUpViews(view: View) {
        successParentLayout = view.findViewById(R.id.success_parent_layout)
        orderNumberLabelText = view.findViewById(R.id.order_number_label)
        orderNumberValueText = view.findViewById(R.id.order_number_value)
        dateTimeLabelText = view.findViewById(R.id.date_time_label)
        dateTimeValueText = view.findViewById(R.id.date_time_value)
        transactionIdLabelText = view.findViewById(R.id.transaction_id_label)
        transactionIdValueText = view.findViewById(R.id.transaction_id_value)
        amountPaidValue = view.findViewById(R.id.final_price_value)
        cardNameView = view.findViewById(R.id.card_name)
        cardLast4DigitsText = view.findViewById(R.id.card_number)
        paymentIcon = view.findViewById(R.id.payment_icon)
        cardDotsView = view.findViewById(R.id.card_dots)
        cardsDivider = view.findViewById(R.id.card_divider)
        //    originalPaidValue = view.findViewById(R.id.original_price_value)
        reDirectingText = view.findViewById(R.id.redirecting_text)
        continueToMerchantButton = view.findViewById(R.id.continue_to_merchant_text)
        subtotalRecylerView = view.findViewById(R.id.subtotal_recycler_view)
        continueToMerchantButton.visibility = View.GONE
        continueToMerchantButton.setOnClickListener {
            deliverSuccessCallback()
            requireActivity().finish()
        }


        transactionIdValueText.setOnClickListener {
            val textToCopy = transactionIdValueText.text.toString()
            val clipboard =
                requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Copied Text", textToCopy)
            clipboard.setPrimaryClip(clip)

            Toast.makeText(requireContext(), "Text copied to clipboard", Toast.LENGTH_SHORT).show()
        }
        successParentLayout.visibility = View.GONE
        (activity as LandingActivity).showHideHeaderLayout(false)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.transactionStatusResult.collect {
                    when (it) {
                        is BaseResult.Error -> {
                            bottomSheetDialog?.dismiss()
                            findNavController().navigate(R.id.action_successFragment_to_failureFragment)
                        }

                        is BaseResult.Loading -> {
                            if (bottomSheetDialog?.isShowing == false && it.isLoading) bottomSheetDialog =
                                Utils.showProcessPaymentDialog(requireContext())
                        }

                        is BaseResult.Success<TransactionStatusResponse> -> {
                            bottomSheetDialog?.dismiss()
                            handleTransactionStatus(it.data)
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.logsResult.collect {
                    when (it) {
                        is BaseResult.Error -> {
                            Log.e("SuccessFragment", "Error logging data: ${it.errorDescription}")
                        }

                        is BaseResult.Loading -> {
                            if (bottomSheetDialog?.isShowing == false && it.isLoading) bottomSheetDialog =
                                Utils.showProcessPaymentDialog(requireContext())
                        }

                        is BaseResult.Success<LogResponse> -> {
                            bottomSheetDialog?.dismiss()
                            if (it.data.status.equals("success", true)) {
                                Utils.clearLogs(requireContext())
                                Log.i("SuccessFragment", "Logs reported successfully")
                            } else {
                                Log.e(
                                    "SuccessFragment",
                                    "Failed to report logs: ${it.data.message}"
                                )
                            }

                        }
                    }
                }
            }
        }


    }

    private fun handleTransactionStatus(response: TransactionStatusResponse) {
        val status = response.data.order_summary?.status ?: response.data.status
        when (status) {
            PROCESSED_PENDING -> {
                ExpressSDKObject.setCreatedAt(response.data.order_summary?.created_at)
                findNavController().navigate(R.id.action_successFragment_to_pendingFragment)
            }

            PROCESSED_STATUS, AUTHORIZED_STATUS -> {
                updateViews(response, includeAuthorized = status == AUTHORIZED_STATUS)
                handleTimer()
            }

            PROCESSED_CREATED, PROCESSED_ATTEMPTED -> {
                if (response.data.is_retry_available) {
                    findNavController().navigate(R.id.action_successFragment_to_retryFragment)
                } else {
                    findNavController().navigate(R.id.action_successFragment_to_failureFragment)
                }
                SdkLogger.log(
                    requireContext(),
                    "SUCCESS_TRANSACTION_ATTEMPTED",
                    "Transaction status is $status and retry is ${response.data.is_retry_available}",
                    response.data.order_id,
                    "HIGH",
                    "SDK"
                )
            }

            PROCESSED_FAILED, PROCESSED_CANCELLED -> {
                findNavController().navigate(R.id.action_successFragment_to_failureFragment)
                SdkLogger.log(
                    requireContext(),
                    "SUCCESS_TRANSACTION_FAILED",
                    "Transaction status is $status",
                    response.data.order_id,
                    "HIGH",
                    "SDK"
                )
                viewModel.logData(
                    ExpressSDKObject.getToken(),
                    Utils.getUnSyncedErrors(requireContext())
                )
            }
        }
    }

    private fun updateViews(
        response: TransactionStatusResponse,
        preferredPaymentId: String? = null,
        includeAuthorized: Boolean = false,
    ) {
        val orderSummary = response.data.order_summary
        val paymentsData = orderSummary?.payments?.filter {
            it.status == PROCESSED_STATUS || (includeAuthorized && it.status == AUTHORIZED_STATUS)
        }
        val paymentData = paymentsData?.firstOrNull { it.id == preferredPaymentId }
            ?: paymentsData?.firstOrNull()
        dateTimeValueText.text = formatToReadableDate(orderSummary?.updated_at ?: "")
        orderNumberValueText.text = response.data.order_id
        transactionIdValueText.text = paymentData?.id ?: ""
        if (paymentData != null) {
            cardDotsView.visibility = View.GONE
            cardsDivider.visibility = View.GONE
            amountPaidValue.text =
                Utils.convertToRupeesWithSymobl(requireContext(), paymentData.payment_amount.value)
//            originalPaidValue.text =
//                Utils.convertToRupeesWithSymobl(requireContext(), paymentData.payment_amount.value)
            val valuesMap: ArrayList<Pair<String, Any?>> = arrayListOf()
            val subtotal =
                Pair(
                    getString(R.string.subtotal),
                    Utils.convertToRupeesWithSymobl(
                        requireContext(),
                        ExpressSDKObject.getOriginalOrderAmount()
                    )
                )
            val convenienceFees =
                Pair(
                    getString(R.string.convenience_fee),
                    Utils.convertToRupeesWithSymobl(
                        requireContext(),
                        ExpressSDKObject.getConvenienceFee()
                    )
                )
            val convenienceFeesGST =
                Pair(
                    getString(R.string.convenience_fee_gst),
                    Utils.convertToRupeesWithSymobl(
                        requireContext(),
                        ExpressSDKObject.getConvenienceFeeGst()
                    )
                )
            valuesMap.add(subtotal)
            if (convenienceFees.second.isNotEmpty() && ExpressSDKObject.getConvenienceFee() != null && ExpressSDKObject.getConvenienceFee()!! > 0)
                valuesMap.add(convenienceFees)
            if (convenienceFees.second.isNotEmpty() && ExpressSDKObject.getConvenienceFeeGst() != null && ExpressSDKObject.getConvenienceFeeGst()!! > 0)
                valuesMap.add(convenienceFeesGST)

            val subtotalAdapter = SubtotalRVAdapter(valuesMap, valuesMap.size)
            subtotalRecylerView.layoutManager =
                androidx.recyclerview.widget.LinearLayoutManager(requireContext())
            subtotalRecylerView.adapter = subtotalAdapter


            if (paymentData.payment_method.equals(PAYMENT_REFERENCE_TYPE_CARD, true)) {
                val issuerName = paymentData.payment_option?.card_data?.issuer_name?.let { name ->
                    when {
                        name.isBlank() -> ""
                        name.contains(" ") -> name.substring(0, name.indexOfFirst { it == ' ' })
                        name.length >= 5 -> name.substring(0, 7)
                        else -> name
                    }
                } ?: ""
                cardNameView.text = issuerName
                cardLast4DigitsText.text = paymentData.payment_option?.card_data?.last4_digit ?: ""
                if (cardLast4DigitsText.text.isNullOrBlank()) {
                    cardLast4DigitsText.visibility = View.GONE
                } else {
                    cardLast4DigitsText.visibility = View.VISIBLE
                }
                paymentIcon.setImageResource(R.drawable.ic_cards_colured_icon)
                cardDotsView.visibility = View.VISIBLE
                cardsDivider.visibility = View.VISIBLE
            } else if (paymentData.payment_method.equals(NET_BANKING, true)) {
                paymentIcon.setImageResource(R.drawable.ic_net_banking_coloured)
                cardNameView.text = NET_BANKING
            } else if (paymentData.payment_method.equals(UPI_ID, true)) {
                paymentIcon.setImageResource(R.drawable.ic_upi_tinted)
                cardNameView.text = UPI_ID
            } else if (paymentData.payment_method.equals(WALLET_ID, true)) {
                paymentIcon.setImageResource(R.drawable.ic_wallets_payment_icon)
                cardNameView.text = WALLET_ID
            } else if (paymentData.payment_method.equals(BRAND_WALLET_ID, true)) {
                paymentIcon.setImageResource(R.drawable.ic_wallets_payment_icon)
                cardNameView.text = getString(R.string.brand_wallet_title)
            } else {
                paymentIcon.setImageResource(R.drawable.ic_generic)
                cardNameView.text = paymentData.payment_method
            }
        }
        successParentLayout.visibility = View.VISIBLE

        val logs = Utils.getUnSyncedErrors(requireContext())
        viewModel.logData(ExpressSDKObject.getToken(), logs)
    }


    private fun handleTimer() {
        timerJob?.cancel()
        timerJob = viewLifecycleOwner.lifecycleScope.launch {
            var timeLeft = 5_000L

            while (timeLeft > 0) {
                reDirectingText.text = String.format(
                    getString(R.string.redirecting_to_website_in_x_sec),
                    Utils.formatTimeInMinutes(requireContext(), timeLeft)
                )
                delay(1_000)
                timeLeft -= 1_000
            }

            deliverSuccessCallback()
            requireActivity().finish()
        }
    }

    private fun deliverSuccessCallback() {
        if (!ExpressSDKObject.tryClaimTerminalCallback()) return
        ExpressSDKObject.getCallback()?.onSuccess(
            "200",
            "success",
            "Transaction Successful",
            ExpressSDKObject.getFetchData()?.transactionInfo?.orderId
        )
    }

    override fun onDestroyView() {
        bottomSheetDialog?.dismiss()
        bottomSheetDialog = null
        timerJob?.cancel()
        super.onDestroyView()
    }

}
