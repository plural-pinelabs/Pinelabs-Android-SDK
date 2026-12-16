package com.plural_pinelabs.expresscheckoutsdk;

import androidx.annotation.Nullable;

/**
 * Optional signature overloads for the existing SDK initializer.
 * Keep the original callback methods and override any overload you need.
 */
public interface ExpressSDKCallbackWithSignature extends ExpressSDKCallback {
    default void onError(@Nullable String errorCode, @Nullable String errorMessage,
                         @Nullable String errorDescription, @Nullable String orderId,
                         @Nullable String signature) {
        onError(errorCode, errorMessage, errorDescription, orderId);
    }

    default void onSuccess(@Nullable String responseCode, @Nullable String responseMessage,
                           @Nullable String responseDescription, @Nullable String orderId,
                           @Nullable String signature) {
        onSuccess(responseCode, responseMessage, responseDescription, orderId);
    }

    default void onCancel(@Nullable String responseCode, @Nullable String responseMessage,
                          @Nullable String responseDescription, @Nullable String orderId,
                          @Nullable String signature) {
        onCancel(responseCode, responseMessage, responseDescription, orderId);
    }
}
