# SignalPay 0.8.0

A native Kotlin and Rust Android app for preparing direct UPI payments to people and merchants. **The bank or your chosen UPI app handles authorisation.** This development-signed build has real phone and UPI app actions. It has no practice mode. It cannot hold or preload money, issue receipts or see another app’s transactions.

## Try it on a phone

Install `SignalPay-0.8.0.apk`. One package supports `arm64-v8a`, `armeabi-v7a` and `x86_64`. The package name remains `in.offlineguide.signalpay` and the version code is 8.

1. Use Android 7 or later. Check that the bank-linked SIM is active and that your bank and mobile operator support the service. With two SIMs, make sure you select the bank-linked one.
2. For a test without internet, switch off Wi-Fi and mobile data. Leave mobile service on. Avoid airplane mode.
3. Scan the recipient’s simple UPI QR, open an image, read a compatible NFC address, or enter a personal mobile number or UPI ID. For a shop, confirm that a direct transfer is acceptable. Use the shop’s checkout for an order or invoice.
4. Review the address and amount. A QR name is unverified. Simple merchant codes with a category and fixed amount go directly to review. If the recipient type is missing, choose Person or Merchant. The connection indicator updates while the app is open. You can also refresh it manually.
5. Choose an available option below. **Stop before the call or app handoff if you only want to inspect SignalPay.** For a real payment, check the recipient and amount independently in the trusted UPI app or bank flow. Cancel if they are wrong or missing. Never enter your PIN, card details or OTP in SignalPay or tell them to a caller.
6. Check your bank history and confirm with the recipient. SignalPay shows **Status unknown** after a handoff, even when you cancel. If anything is unclear, check with your bank before trying again.

## Optional on-device USSD prefill

This experimental helper requires a separate choice in Android Accessibility settings. **Accessibility is a powerful permission that gives an app screen access.** Leave it off if you prefer manual entry. If Android restricts access or the bank rejects the service, use the normal manual flow.

1. Open **Use `*99#` → Set up USSD prefill** in SignalPay. Read the disclosure. If you choose to enable it, open Android Accessibility settings, select **SignalPay USSD prefill** and return to SignalPay. Android keeps the service enabled until you turn it off.
2. Scan a simple merchant QR or prepare a mobile or UPI ID payment. Enter the amount if needed. Review the exact details. Choose **`*99#` → Send money** when multiple methods appear.
3. **Start with prefill** requests the real `*99*1#` menu. Granting phone permission alone starts nothing. Only this specific button arms the helper. The dialer, full menu, history, UPI apps and 123PAY are separate.
4. In the visible Phone dialog, the helper can fill **3** for UPI ID or **1** for Mobile No. on the exact English menu supplied for this build. It may then fill the reviewed address and amount on matching subsequent prompts. **You check each field and press Send.** For a first compatibility check you can simply observe the initial choice and cancel without sending it.
5. Check the recipient name and amount in the official bank flow. If either is wrong or missing, cancel. Enter a PIN only in the bank’s official prompt. Never give it to SignalPay. Payment status stays unknown until you verify it with the bank.
6. **Stop prefill** ends local assistance only. Cancel a live USSD session in the phone dialog. **Manage USSD prefill → Turn off USSD prefill** disables the Android service. You can also turn it off in Settings.

The service watches only for window changes from the system Phone package during a reviewed request. It checks specific visible dialog labels and fields locally. It requests no gestures, records no prompts and sends no screen data off the device. A blank supported field, recognised prompt and expected order are all required. Android’s [set-text action](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction#ACTION_SET_TEXT) cannot guarantee that the phone exposes this layout. Manufacturer changes, localisation, protected fields and different bank wording can all leave the field blank. Complete those steps manually. The helper stops on a failed match, a failed fill, screen lock, after the amount or after 75 seconds. It waits at most 20 seconds for the initial menu. The carrier controls its own timeout.

Android's [AccessibilityService documentation](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService) describes the scope of this access. This is a local development build. The service is not declared as a disability accessibility tool. Public distribution requires a separate review of [Google Play's use and disclosure requirements](https://support.google.com/googleplay/android-developer/answer/10964491).

## Payment options

| Connection | What happens |
| --- | --- |
| Validated internet | **Choose UPI app** lists handlers installed on the phone. Select only an app you trust. |
| Mobile signal | **Start `*99*1#`** requests Send Money. **Full menu** uses `*99#`. A mobile number also offers **123PAY** through PNB. |
| Android cannot confirm mobile service | Check your bank-linked SIM and confirm coverage before starting a phone option. |
| Neither internet nor signal | The transfer is blocked. Nothing is queued or sent automatically when service returns. |

**Online.** For a UPI ID the selected app gets the reviewed address, INR amount and any name and merchant category from the QR. For a mobile number it opens without payment details. Enter them yourself. SignalPay cannot verify that a handler is genuine. Some apps may decline direct transfers or require registered merchant details. See [Google’s Android UPI intent guide](https://developers.google.com/pay/india/api/android/in-app-payments).

### Using your SIM

**People.** Enter a mobile number or use [Android’s phone-number picker](https://developer.android.com/guide/components/intents-common#Contacts) to select one number, then enter the amount on the same form. Verify the digits yourself. With data off, SignalPay preselects the last mobile method you opened for a mobile recipient in this session. A UPI ID or merchant code never routes to PNB voice. No call starts on selection, scanning, granting permission or a network change.

**Bank menu.** After review, choose **Send money** for `*99*1#` or **Full menu** for [BHIM’s `*99#` service](https://www.bhimupi.org.in/steps-to-use-99). [IndusInd Bank lists the transfer and history shortcuts](https://www.indusind.bank.in/in/en/personal/mobile-banking-services/indus-mobile-ussd.html). Menu availability depends on the bank and operator. Select Send Money if needed, then UPI ID or Mobile number. Enter the recipient and amount. Check the bank’s displayed name and amount before approving. A locked QR amount only locks SignalPay’s review. The bank menu cannot enforce that amount on this app’s behalf.

**Copying.** The two copy buttons copy just the reviewed recipient or numeric amount. For bank menus you can also enable recipient copying with the start action. This is off by default and resets when you change methods. Paste only in the right field, where supported. Verify the pasted value. The app marks the [clipboard preview as sensitive](https://developer.android.com/privacy-and-security/risks/secure-clipboard-handling), but Android or a keyboard may retain copied data. The app never reads the clipboard.

**Voice call.** Choose **UPI 123PAY** from Home or **123PAY** during mobile review. Independently verify **9188 123 123** against [Punjab National Bank’s published IVR](https://pnb.bank.in/UPI-One-Two-Three-Pay.html). Use the phone keypad when prompted. The app cannot hear prompts or key in the number or amount for you. Registration and call charges may apply. Use **Registration and other PNB services** to reach the number without preparing a transfer.

**Phone permission.** With phone permission, tapping **Start** or **Call PNB** requests a real session immediately. After granting permission, tap again to start. The dialer option does not need this permission. Check the code or phone number before pressing Call. Phone actions allow only the four fixed destinations listed above and below, with no extra digits, recipient, amount or PIN. Android may display its SIM picker, phone app or USSD interface. SignalPay does not take over the phone app.

**After the handoff.** Return to SignalPay to see the reviewed details and **Status unknown**. Finish the active session first. Where supported, check **Bank history** or **Dial history** (`*99*6#`) separately with the same SIM. PNB also offers history through its voice menu. Confirm with the bank and recipient before considering another attempt. A missing history record alone is inconclusive. Back goes home and the previous form cannot automatically retry. SignalPay cannot certify whether a debit or credit occurred.

## QR, NFC and privacy

- Simple `upi://pay` links are checked locally. A supplied amount is locked. The app declines order references, signed or conflicting instructions, mandates, unsupported fields, non-INR links and old sample IDs ending in `@example`. It cannot reliably identify every order QR. The app’s ₹5,000 limit is a design choice. Bank limits may differ.
- **Show my QR** prepares a code with your own UPI ID, name and optional amount. Verify the ID before sharing. You never need to enter a PIN to receive a direct transfer.
- **Read by NFC** reads a single NDEF UPI URI tag or a nearby SignalPay phone. On the receiving phone choose **Show my QR → Share by NFC → Start sharing**. On the payer’s phone choose **Read by NFC → Read a phone**. Both need NFC and the sharing phone needs Android host card emulation. Any compatible reader nearby could read the details while sharing. Sharing ends on one matching request, cancellation, leaving the foreground or 30 seconds. An NFC tap shares an address only.
- The release APK requests optional camera and phone permissions, NFC and network state access. The optional prefill service needs separate Android Accessibility approval. The app has no internet, SMS, contacts, phone-state or broad storage permission. SignalPay saves no payment history. Your clipboard, phone app or chosen UPI provider may retain information. [Android network capabilities](https://developer.android.com/develop/connectivity/network-ops/reading-network-state) provide connectivity hints. They do not verify your bank or SIM.
- See [Offline payments and custody](OFFLINE.md) for service limitations and how official UPI Lite funding works.

## Build and verify

Open the `android` directory in Android Studio. The app uses Kotlin, Android platform views, ZXing and a Rust library loaded through JNI. Gradle builds the three Rust targets, packages them and builds a separate host library for the Android JVM tests. The app needs no Flutter or Dart installation.

Use a JDK 21 environment with Android SDK 36, Android NDK 28.2.13676358, Rust stable and the standard host linker. On Windows, install the Visual Studio C++ build tools with the Windows SDK. The provided PowerShell helper also recognises the workspace’s local SDK import libraries under `build/host-sdk`. Use `ANDROID_HOME` or set `sdk.dir` in `android/local.properties`. The first build requires access to Gradle, Cargo and Robolectric repositories.

```powershell
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
.\build-android.ps1
```

After all dependencies have been cached, use `.\build-android.ps1 -Offline`. To run the equivalent steps directly from an environment with the host linker configured, use the following.

```powershell
cargo test --locked --manifest-path core/Cargo.toml
.\android\gradlew.bat -p android :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
```

The release APK is written to `android/app/build/outputs/apk/release/app-release.apk`. This local evaluation build uses the Android development signing key. Configure private production signing and verify provider behaviour before distribution.

The instrumented Android framework tests use Robolectric with native graphics and the compiled host Rust library. They simulate Android intent handling, service state, permissions and Telecom. They do not make calls or transactions. UI previews are written to `android/app/build/previews`. A device is required to validate actual USSD prompt access and compatibility, real carrier coverage, the camera, NFC and installed UPI provider behaviour. See [the mobile automation work log](task.md) for the checks and their limits.

## Project map

- `core/src/lib.rs` validates IDs, QR fields and Indian mobile numbers, calculates integer paise and constructs direct INR payment links. Its JNI interface returns validated values or a typed Android exception.
- `android/app/src/main/kotlin/in/offlineguide/signalpay/` holds the Android UI, QR scanner, address sharing, permissions, network checks, explicit app selection and phone actions.
- `core/src/tests.rs` and `android/app/src/test/kotlin/in/offlineguide/signalpay/` hold the Rust and Android tests.
- `legacy/flutter-0.5.0/` retains earlier source files for reference. The native build excludes this directory.
- [Manrope](assets/fonts/OFL.txt) provides the typeface. ZXing Core and ZXing Android Embedded use the [Apache 2.0 licence](assets/apache-2.0.txt).
