# Pine Labs Express Checkout Android SDK

Android SDK for integrating Pine Labs Express Checkout.

## Release coordinates

- Repository: JitPack
- Group: `com.github.plural-pinelabs`
- Artifact: `Pinelabs-Android-SDK`
- Version: `2.0.1`
- Minimum Android SDK: 26

Add JitPack to the merchant application's repositories:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Add the SDK dependency:

```kotlin
dependencies {
    implementation("com.github.plural-pinelabs:Pinelabs-Android-SDK:2.0.1")
}
```

## Version 2.0.1

- Block Android Back on the payment success screen until the SDK returns to the merchant.
- Shorten the success-screen return countdown from ten seconds to five.

## Version 1.5.9

- Fixed saved-card visibility and payment routing, including bank ACS and native OTP handling.
- Added saved-card flow diagnostics.

## Version 1.5.8

- Fixed production checkout initialization when the API returns a convenience-fee maximum amount larger than the 32-bit integer range.
- Preserved the full maximum-fee value when sending the process-payment request.
