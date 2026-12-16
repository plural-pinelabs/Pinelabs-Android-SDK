package com.plural_pinelabs.expresscheckoutsdk.presentation.acs

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.airbnb.lottie.LottieAnimationView
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKObject
import com.plural_pinelabs.expresscheckoutsdk.SignatureCallbackAdapter
import com.plural_pinelabs.expresscheckoutsdk.R
import com.plural_pinelabs.expresscheckoutsdk.common.ACSViewModelFactory
import com.plural_pinelabs.expresscheckoutsdk.common.BaseResult
import com.plural_pinelabs.expresscheckoutsdk.common.Constants
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.BFF_RESPONSE_HANDLER_ENDPOINT
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.IMAGE_LOGO
import com.plural_pinelabs.expresscheckoutsdk.common.NetworkHelper
import com.plural_pinelabs.expresscheckoutsdk.common.Utils.MTAG
import com.plural_pinelabs.expresscheckoutsdk.data.model.SDKData
import com.plural_pinelabs.expresscheckoutsdk.data.model.TransactionStatusResponse
import com.plural_pinelabs.expresscheckoutsdk.logger.SdkLogger
import com.plural_pinelabs.expresscheckoutsdk.presentation.LandingActivity
import kotlinx.coroutines.launch

internal class ACSFragment : Fragment() {

    private lateinit var webAcs: WebView
    private lateinit var constrainSuccess: ConstraintLayout
    private lateinit var logoAnimation: LottieAnimationView
    private lateinit var redirectUrl: String
    private lateinit var viewModel: ACSFragmentViewModel

    private var orderId: String? = null
    private var paymentId: String? = null
    var token: String? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        viewModel = ViewModelProvider(
            this,
            ACSViewModelFactory(NetworkHelper(requireContext()))
        )[ACSFragmentViewModel::class.java]
        return inflater.inflate(R.layout.fragment_a_c_s, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Do nothing or show a message
                    // This disables the back press
                }
            }
        )
        (activity as LandingActivity).showHideHeaderLayout(false)
        if (!initializeValueFromProcessPaymentResponse()) {
            return
        }
        setUpViews(view)
        observeViewModel()
        setUpWebView()
        SdkLogger.log(
            requireContext(),
            "ACS_LOADED",
            "ACS WebView loaded with URL: $redirectUrl",
            orderId,
            "INFO",
            "SDK"
        )
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED)
            {
                viewModel.transactionStatusResult.collect {
                    if (findNavController().currentDestination?.id != R.id.ACSFragment) return@collect
                    when (it) {
                        is BaseResult.Error -> {
                            Log.e("ExpressSavedCard", "ACS inquiry failed: code=${it.errorCode}")
                            //Throw error and exit SDK
                            SdkLogger.log(
                                requireContext(),
                                "ACS_TRANSACTION_STATUS_ERROR",
                                "Error fetching transaction status: ${it.errorCode}, ${it.errorMessage}, ${it.errorDescription} ",
                                orderId,
                                "HIGH",
                                "SDK"
                            )
                            findNavController().navigate(R.id.action_ACSFragment_to_failureFragment)
                        }

                        is BaseResult.Loading -> {
                            // nothing to do since we already show the process payment dialog
                        }

                        is BaseResult.Success<TransactionStatusResponse> -> {
                            val transaction = it.data.data
                            val status = transaction.order_summary?.status ?: transaction.status
                            Log.i("ExpressSavedCard", "ACS inquiry: status=$status")
                            SdkLogger.log(
                                requireContext(),
                                "ACS_TRANSACTION_STATUS_SUCCESS",
                                "Transaction status fetched successfully: $status",
                                orderId,
                                "INFO",
                                "SDK"
                            )
                            when (
                                resolveAcsInquiryStatus(
                                    orderStatus = transaction.order_summary?.status,
                                    paymentStatus = transaction.status,
                                    isRetryAvailable = transaction.is_retry_available,
                                )
                            ) {
                                AcsInquiryOutcome.KEEP_POLLING -> {
                                    // Do nothing, we will keep polling for the transaction status
                                }

                                AcsInquiryOutcome.SUCCESS -> {
                                    if (ExpressSDKObject.getCallback() is SignatureCallbackAdapter) {
                                        ExpressSDKObject.setConfirmedTransactionStatus(it.data)
                                    }
                                    viewModel.stopPolling()
                                    findNavController().navigate(R.id.action_ACSFragment_to_successFragment)
                                }

                                AcsInquiryOutcome.FAILURE -> {
                                    viewModel.stopPolling()
                                    findNavController().navigate(R.id.action_ACSFragment_to_failureFragment)
                                }

                                AcsInquiryOutcome.RETRY -> {
                                    viewModel.stopPolling()
                                    findNavController().navigate(R.id.action_ACSFragment_to_retryFragment)
                                }
                            }
                        }
                    }
                }
            }
        }

    }


    private fun initializeValueFromProcessPaymentResponse(): Boolean {
        val processPaymentResponse = ExpressSDKObject.getProcessPaymentResponse()
        processPaymentResponse?.let {
            orderId = it.order_id
            paymentId = it.payment_id
            token = ExpressSDKObject.getToken()
            redirectUrl = it.redirect_url ?: ""
            if (redirectUrl.isBlank()) {
                SdkLogger.log(
                    requireContext(),
                    "ACS_REDIRECT_URL_MISSING",
                    "Redirect URL is missing for ACS flow",
                    orderId,
                    "HIGH",
                    "SDK"
                )
                findNavController().navigate(R.id.action_ACSFragment_to_failureFragment)
                return false
            }
            return true
        } ?: run {
            findNavController().navigate(R.id.action_ACSFragment_to_failureFragment)
            return false
        }
    }

    private fun setUpViews(view: View) {
        webAcs = view.findViewById(R.id.web_acs)
        constrainSuccess = view.findViewById(R.id.constrain_success)
        logoAnimation = view.findViewById(R.id.img_success_logo)
        logoAnimation.setAnimationFromUrl(IMAGE_LOGO)
    }


    @SuppressLint("SetJavaScriptEnabled")
    private fun setUpWebView() {
        Log.i("ExpressSavedCard", "Opening ACS: redirectHost=${Uri.parse(redirectUrl).host ?: "missing"}, paymentIdPresent=${!paymentId.isNullOrBlank()}")
        webAcs.settings.javaScriptEnabled = true
        webAcs.settings.loadWithOverviewMode = true
        webAcs.settings.useWideViewPort = true
        webAcs.settings.setSupportZoom(true)
        webAcs.settings.builtInZoomControls = true
        webAcs.settings.javaScriptCanOpenWindowsAutomatically = true
        webAcs.settings.displayZoomControls = false
        webAcs.settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        webAcs.clearCache(true)
        webAcs.clearHistory()
        webAcs.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webAcs.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                Log.i("ExpressSavedCard", "ACS page started: host=${url?.let { Uri.parse(it).host } ?: "missing"}, responseHandler=${url?.contains(BFF_RESPONSE_HANDLER_ENDPOINT, ignoreCase = true) == true}")
                if (url?.contains(BFF_RESPONSE_HANDLER_ENDPOINT, ignoreCase = true) == true) {
                    webAcs.visibility = View.GONE
                    constrainSuccess.visibility = View.VISIBLE
                    // viewModel.getTransactionStatus(ExpressSDKObject.getToken())
                    viewModel.startPolling(token, orderId, paymentId)

                }
            }
        }
        webAcs.addJavascriptInterface(
            WebAppInterface(),
            Constants.ACS_JAVA_SCRIPT_INTERFACE
        )
        webAcs.loadUrl(redirectUrl)
    }


    inner class WebAppInterface {
        @JavascriptInterface
        fun postMessage(response: String?) {
            Log.i("ExpressSavedCard", "ACS JavaScript completion received; starting inquiry")
            Log.d(MTAG, "ACS Interface response $response")
            webAcs.visibility = View.GONE
            constrainSuccess.visibility = View.VISIBLE
            viewModel.startPolling(token, orderId, paymentId)
        }
    }


}
