package com.plural_pinelabs.native_express_sdk

import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKCallbackWithSignature
import com.plural_pinelabs.expresscheckoutsdk.ExpressSDKInitializer
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private data class SignatureResult(val outcomeRes: Int, val signature: String?)

    private companion object {
        // A checkout callback can arrive after the demo activity has been recreated.
        val latestSignatureResult = MutableStateFlow<SignatureResult?>(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setViews()

    }

    private fun setViews() {
        val tokenEt = findViewById<EditText>(R.id.edt_redirect_url)
        val useUatSwitch = findViewById<MaterialSwitch>(R.id.switch_use_uat)
        val startSDKBtn = findViewById<Button>(R.id.btn_start_sdk)
        val signatureResult = findViewById<TextView>(R.id.txt_signature_result)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                latestSignatureResult.collect { result ->
                    signatureResult.text = result?.let {
                        getString(
                            R.string.signature_result,
                            getString(it.outcomeRes),
                            it.signature ?: getString(R.string.signature_missing)
                        )
                    }.orEmpty()
                    signatureResult.visibility = if (result == null) View.GONE else View.VISIBLE
                }
            }
        }
        startSDKBtn.setOnClickListener {
            latestSignatureResult.value = null
            ExpressSDKInitializer().initializeSDK(
                this@MainActivity,
                "${tokenEt.text}",
                object : ExpressSDKCallbackWithSignature {
                    override fun onError(
                        errorCode: String?,
                        errorMessage: String?,
                        errorDescription: String?,
                        orderId: String?,
                        signature: String?
                    ) {
                        val summary = "Error: $errorCode, $errorMessage, $errorDescription"
                        Log.e("ExpressSDK", summary)
                        showResult("onError", R.string.signature_failure, summary, signature)
                    }

                    override fun onSuccess(
                        responseCode: String?,
                        responseMessage: String?,
                        responseDescription: String?,
                        orderId: String?,
                        signature: String?
                    ) {
                        val summary = "Success: $responseCode, $responseMessage, $responseDescription"
                        Log.i("ExpressSDK", summary)
                        showResult("onSuccess", R.string.signature_success, summary, signature)
                    }

                    override fun onCancel(
                        responseCode: String?,
                        responseMessage: String?,
                        responseDescription: String?,
                        orderId: String?,
                        signature: String?
                    ) {
                        val summary = "Cancelled: $responseCode, $responseMessage, $responseDescription"
                        Log.d("ExpressSDK", summary)
                        showResult("onCancel", R.string.signature_cancelled, summary, signature)
                    }

                    override fun onError(
                        errorCode: String?,
                        errorMessage: String?,
                        errorDescription: String?,
                        orderId: String?
                    ) = onError(errorCode, errorMessage, errorDescription, orderId, null)

                    override fun onSuccess(
                        responseCode: String?,
                        responseMessage: String?,
                        responseDescription: String?,
                        orderId: String?
                    ) = onSuccess(responseCode, responseMessage, responseDescription, orderId, null)

                    override fun onCancel(
                        responseCode: String?,
                        responseMessage: String?,
                        responseDescription: String?,
                        orderId: String?
                    ) = onCancel(responseCode, responseMessage, responseDescription, orderId, null)
                }, useUatSwitch.isChecked
            )
        }
    }

    private fun showResult(callback: String, outcomeRes: Int, summary: String, signature: String?) {
        val message = if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            val state = signature?.let { "present (${it.length} characters)" } ?: "null"
            Log.d("ExpressSDKSignature", "$callback signature: $state")
            latestSignatureResult.value = SignatureResult(outcomeRes, signature)
            getString(R.string.signature_toast, getString(outcomeRes), signature ?: "null")
        } else {
            summary
        }
        runOnUiThread {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }
}
