package com.plural_pinelabs.expresscheckoutsdk.presentation.splash

import android.animation.Animator
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.airbnb.lottie.LottieAnimationView
import com.plural_pinelabs.expresscheckoutsdk.BuildConfig
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKObject
import com.plural_pinelabs.expresscheckoutsdk.R
import com.plural_pinelabs.expresscheckoutsdk.common.BaseResult
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.ERROR_DESCRIPTION_KEY
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.ERROR_KEY
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.ERROR_MESSAGE_KEY
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_ATTEMPTED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_FAILED
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_PENDING
import com.plural_pinelabs.expresscheckoutsdk.common.Constants.PROCESSED_STATUS
import com.plural_pinelabs.expresscheckoutsdk.common.Utils
import com.plural_pinelabs.expresscheckoutsdk.common.NetworkHelper
import com.plural_pinelabs.expresscheckoutsdk.common.SplashViewModelFactory
import com.plural_pinelabs.expresscheckoutsdk.data.model.FetchResponseDTO
import com.plural_pinelabs.expresscheckoutsdk.data.model.TransactionStatusResponse
import com.plural_pinelabs.expresscheckoutsdk.logger.SdkLogger
import com.plural_pinelabs.expresscheckoutsdk.presentation.LandingActivity
import kotlinx.coroutines.launch

class SplashFragment : Fragment() {
    private var isDataFetched = false

    private var isRevealShown = false
    private var logoAnimation: LottieAnimationView? = null

    private lateinit var viewModel: SplashViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ViewModelProvider(
            this,
            SplashViewModelFactory(NetworkHelper(requireContext()))
        )[SplashViewModel::class.java]
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_splash, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setLottieAnimation(view)
        observeViewModel()

        viewModel.fetchData(ExpressSDKObject.getToken() ?: "")

    }

    private fun setLottieAnimation(view: View) {

        logoAnimation = view.findViewById(R.id.img_logo)
        if (logoAnimation == null) {
            return
        }
        logoAnimation?.setAnimation(R.raw.reveal)
        logoAnimation?.playAnimation()


        logoAnimation?.addAnimatorListener(object : Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {

            }

            override fun onAnimationEnd(animation: Animator) {
                if (isDataFetched) {
                    logoAnimation?.pauseAnimation()
                }
            }

            override fun onAnimationCancel(animation: Animator) {

            }

            override fun onAnimationRepeat(animation: Animator) {
                if (isDataFetched) {
                    logoAnimation?.pauseAnimation()
                }
                if (!isRevealShown) {
                    isRevealShown = true
                    logoAnimation?.setAnimation(R.raw.logo)
                    logoAnimation?.playAnimation()
                }

            }

        })

    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.fetchDataResult.collect { result ->
                    when (result) {
                        is BaseResult.Error -> {
                            isDataFetched = true
                            Log.e("ExpressSavedCard", "Fetch failed: code=${result.errorCode}")
                            val environment =
                                if (ExpressSDKObject.isSandBoxMode()) "UAT" else "PRODUCTION"
                            val category = result.errorMessage ?: "UNKNOWN"
                            SdkLogger.log(
                                requireContext(),
                                result.errorCode,
                                "Initialization failed; sdk=${BuildConfig.SDK_VERSION}; " +
                                    "environment=$environment; category=$category",
                                "",
                                "HIGH",
                                "SDK"
                            )
                            val errorArguments = Bundle().apply {
                                putString(ERROR_KEY, result.errorCode)
                                putString(ERROR_MESSAGE_KEY, category)
                                putString(
                                    ERROR_DESCRIPTION_KEY,
                                    result.errorDescription ?: "Unable to initialize checkout."
                                )
                            }
                            findNavController().navigate(
                                R.id.action_splashFragment_to_failureFragment,
                                errorArguments
                            )

                        }

                        is BaseResult.Success<FetchResponseDTO> -> {
                            isDataFetched = true
                            Log.i("ExpressSavedCard", "Fetch succeeded: customerPresent=${result.data.customerInfo != null}, cards=${result.data.customerInfo?.tokens?.size ?: 0}, reportedTotal=${result.data.customerInfo?.totalTokens}, savedCardFlag=${result.data.merchantInfo?.featureFlags?.isSavedCardEnabled}")
                            // Handle success
                            result.data.let { it ->
                                // Process the data
                                ExpressSDKObject.setFetchData(it)
                                (activity as? LandingActivity)?.updateValueForHeaderLayout(it)
                                if (it?.transactionInfo?.orderStatus?.equals(
                                        PROCESSED_STATUS,
                                        true
                                    ) == true
                                ) {
                                    // order is already processed check with the inquiry to confirm
                                    viewModel.getTransactionStatus(ExpressSDKObject.getToken())
                                } else {
                                    // directly handle nav
                                    handleNav()
                                }
//
                            }
                        }

                        is BaseResult.Loading -> {
                            // handle loading
                            Log.d("Loading", "Loading data...")
                            result.isLoading
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED)
            {
                viewModel.transactionStatusResult.collect {
                    when (it) {
                        is BaseResult.Error -> {
                            //TODO  discuss in case of error what to do
                            findNavController().navigate(R.id.action_splashFragment_to_successFragment)
                        }

                        is BaseResult.Loading -> {
                            // nothing to do since we already show the process payment dialog
                        }

                        is BaseResult.Success<TransactionStatusResponse> -> {
                            val status = it.data.data.status
                            when (status) {
                                PROCESSED_PENDING, PROCESSED_ATTEMPTED -> {
                                    // continue
                                    handleNav()
                                }

                                PROCESSED_STATUS -> {
                                    findNavController().navigate(R.id.action_splashFragment_to_successFragment)
                                }

                                PROCESSED_FAILED -> {
                                    findNavController().navigate(R.id.action_splashFragment_to_successFragment)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun handleNav() {
        if (ExpressSDKObject.isMCCTransaction()) {
            Log.i("ExpressSavedCard", "MCC transaction routes directly to new-card screen")
            findNavController().navigate(R.id.action_splashFragment_to_cardFragment)
            return
        }

        // TODO Finalize the condition for the d2c flow
//                                if (it.customerInfo?.customerId.isNullOrEmpty()) {
//                                    // no customer id new user
//                                    //  findNavController().navigate(R.id.action_splashFragment_to_phoneNumberFragment)
        //   findNavController().navigate(R.id.action_splashFragment_to_paymentModeFragment)
//                                } else
//                                // TODO UNCOMMENT NAVIGATION TO LANDING AND REMOVE THIS
        //    findNavController().navigate(R.id.action_splashFragment_to_paymentModeFragment)
        //    findNavController().navigate(R.id.action_splashFragment_to_phoneNumberFragment)
        navD2C()
    }

    private fun navD2C() {
        val mobileNo = ExpressSDKObject.getFetchData()?.customerInfo?.mobileNo
        val address = ExpressSDKObject.getFetchData()?.shippingAddress
        val goToPaymentLanding = {
            if (Utils.isOnlyUpiAvailable()) {
                ExpressSDKObject.setSelectedMode(null)
                findNavController().navigate(R.id.action_splashFragment_to_UPIFragment)
            } else {
                findNavController().navigate(R.id.action_splashFragment_to_paymentModeFragment)
            }
        }
        val addressCollectionFlag =
            ExpressSDKObject.getFetchData()?.merchantMetadata?.express_checkout_allowed_action?.contains(
                "checkoutCollectAddress"
            )
        val mobileCollectionFlag =
            ExpressSDKObject.getFetchData()?.merchantMetadata?.express_checkout_allowed_action?.contains(
                "checkoutCollectMobile"
            )

        if (address?.address1 != null && !mobileNo.isNullOrBlank()) {
            ExpressSDKObject.setSelectedAddress(ExpressSDKObject.getFetchData()?.shippingAddress)
            goToPaymentLanding()
        } else if (address?.id == null && addressCollectionFlag == true) {
            findNavController().navigate(R.id.action_splashFragment_to_phoneNumberFragment)
            // navigate to phone
        } else if (mobileNo.isNullOrBlank() && mobileCollectionFlag == true) {
            // navigate to phone
            findNavController().navigate(R.id.action_splashFragment_to_phoneNumberFragment)
        } else {
            goToPaymentLanding()
        }
    }

}
