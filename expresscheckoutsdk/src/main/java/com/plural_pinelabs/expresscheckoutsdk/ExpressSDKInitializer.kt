package com.plural_pinelabs.expresscheckoutsdk

import android.content.Context
import android.content.Intent
import android.util.Log
import com.plural_pinelabs.expresscheckoutsdk.common.ErrorCode
import com.plural_pinelabs.expresscheckoutsdk.common.NetworkHelper
import com.plural_pinelabs.expresscheckoutsdk.common.RootUtil
import com.plural_pinelabs.expresscheckoutsdk.common.Utils.MTAG
import com.plural_pinelabs.expresscheckoutsdk.presentation.LandingActivity

class ExpressSDKInitializer {

    fun initializeSDK(
        context: Context,
        token: String,
        sdkCallback: ExpressSDKCallback,
        runInSandBoxMode: Boolean = false
    ) {
        val callback = if (sdkCallback is ExpressSDKCallbackWithSignature) {
            SignatureCallbackAdapter(sdkCallback)
        } else {
            sdkCallback
        }
        //TODO remove after testing
        //navigateToLandingActivity(context, sdkCallback, token, runInSandBoxMode)
        //return
        if (!NetworkHelper(context).hasInternetConnection()) {
            callback.onError(
                ErrorCode.INVALID_TOKEN.code, "-1",
                context.getString(R.string.no_internet_connection)
            )
        } else if (RootUtil.isDeviceIsRooted()) {
            callback.onError(
                ErrorCode.INVALID_TOKEN.code, "-2",
                context.getString(R.string.device_is_rooted)
            )
        } else if (token.isEmpty()) {
            callback.onError(
                ErrorCode.INVALID_TOKEN.code, "-3",
                context.getString(R.string.invalid_token)
            )
        } else {
            navigateToLandingActivity(context, callback, token, runInSandBoxMode)
        }
    }


    private fun navigateToLandingActivity(
        context: Context,
        sdkCallback: ExpressSDKCallback,
        token: String,
        runInSandBoxMode: Boolean
    ) {
        ExpressSDKObject.initialize(context, sdkCallback, token, runInSandBoxMode)
        Log.i(MTAG, "SDK Initialized successfully")
        val intent = Intent(context, LandingActivity::class.java)
        context.startActivity(intent)
    }
}