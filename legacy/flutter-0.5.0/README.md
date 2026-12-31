# SignalPay 0.5.0

An Android app for preparing direct UPI payments to people and merchants. **The bank or your chosen UPI app handles authorisation.** This development-signed build has real phone and UPI app actions. It has no practice mode. It cannot hold or preload money, issue receipts or see another app’s transactions.

## Try it on a phone

Use `SignalPay-0.5.0-arm64.apk` for an Android device supporting `arm64-v8a`. It is 17.1 MB. If you are unsure, use the 48.9 MB universal `SignalPay-0.5.0.apk`. Both are builds of the same app with the same permissions and signing certificate. Choose just one.

1. Install the selected APK on Android 7 or later. Check that the bank-linked SIM is active and that your bank and mobile operator support the service. With two SIMs, make sure you select the bank-linked one.
2. For a test without internet, switch off Wi-Fi and mobile data. Leave mobile service on. Avoid airplane mode.
3. Scan the recipient’s simple UPI QR, open an image, read a compatible NFC address, or enter a personal mobile number or UPI ID. For a shop, confirm that a direct transfer is acceptable. Use the shop’s checkout for an order or invoice.
4. Review the address and amount. A QR name is unverified. Use the refresh button if your connection has changed.
5. Choose an available option below. **Stop before the call or app handoff if you only want to inspect SignalPay.** For a real payment, check the recipient and amount independently in the trusted UPI app or bank flow. Cancel if they are wrong or missing. Never enter your PIN, card details or OTP in SignalPay or tell them to a caller.
6. Check your bank history and confirm with the recipient. SignalPay shows **Status unknown** after a handoff, even when you cancel. If anything is unclear, check with your bank before trying again.

## Payment options

| Connection | What happens |
| --- | --- |
| Validated internet | **Choose UPI app** lists handlers installed on the phone. Select only an app you trust. |
| Mobile signal | **Start `*99#`** asks Android to start the interactive bank menu. A mobile number also offers **123PAY** through PNB. |
| Android cannot confirm mobile service | Check your bank-linked SIM and confirm coverage before starting a phone option. |
| Neither internet nor signal | The transfer is blocked. Nothing is queued or sent automatically when service returns. |

**Online.** For a UPI ID the selected app gets the reviewed address, INR amount and any name and merchant category from the QR. For a mobile number it opens without payment details. Enter them yourself. SignalPay cannot verify that a handler is genuine. Some apps may decline direct transfers or require registered merchant details. See [Google’s Android UPI intent guide](https://developers.google.com/pay/india/api/android/in-app-payments).

**Bank menu.** Use [BHIM’s `*99#` service](https://www.bhimupi.org.in/steps-to-use-99) with your bank-linked SIM. Choose Send Money, then UPI ID or Mobile Number where supported. Enter the recipient and amount yourself. If a menu does not support the required option, stop. Use **Use dialer instead** for manual dialling.

**Voice call.** The 123PAY route calls [Punjab National Bank’s published IVR](https://pnb.bank.in/UPI-One-Two-Three-Pay.html). Verify 9188 123 123 on the bank’s website before calling. Follow the prompts for a mobile-number transfer. You may need to register. Call charges may apply. **Open dialer** lets you check the number and press Call yourself.

**Direct start.** The home shortcuts open instructions. On the review screen, **Start `*99#`** or **Call PNB** can immediately request the service if phone permission is already granted. Granting permission alone never starts a call. Tap the action again after granting permission. You can also decline and use the dialer. The phone actions accept only the two fixed destinations, with no payment details or extra digits. Android may show a SIM picker, phone UI or USSD dialog. SignalPay cannot complete the bank prompts for you.

## QR, NFC and privacy

- Simple `upi://pay` links are checked locally. A supplied amount is locked. The app declines order references, signed or conflicting instructions, mandates, unsupported fields, non-INR links and old sample IDs ending in `@example`. It cannot reliably identify every order QR. The app’s ₹5,000 limit is a design choice. Bank limits may differ.
- **Show my QR** prepares a code with your own UPI ID, name and optional amount. Verify the ID before sharing. You never need to enter a PIN to receive a direct transfer.
- **Read by NFC** reads a single NDEF UPI URI tag or a nearby SignalPay phone. On the receiving phone choose **Show my QR → Share by NFC → Start sharing**. On the payer’s phone choose **Read by NFC → Read a phone**. Both need NFC and the sharing phone needs Android host card emulation. Any compatible reader nearby could read the details while sharing. Sharing ends on one matching request, cancellation, leaving the foreground or 30 seconds. An NFC tap shares an address only.
- The release APK requests optional camera and phone permissions, NFC and network state access. It has no internet, SMS, contacts, accessibility, phone-state or broad storage permission. SignalPay saves no payment history. Your clipboard, phone app or chosen UPI provider may retain information. [Android network capabilities](https://developer.android.com/develop/connectivity/network-ops/reading-network-state) provide connectivity hints. They do not verify your bank or SIM.
- See [Offline payments and custody](OFFLINE.md) for service limitations and how official UPI Lite funding works.

## Build and verify

The project uses Flutter 3.41.5, Dart 3.11.3, Android SDK 36 and JDK 21. All runtime assets, including the QR decoder, are bundled. The first development build needs access to the package repositories.

```powershell
flutter pub get
flutter analyze
flutter test
flutter test tool/preview.dart
flutter build apk --release
Push-Location android
.\gradlew.bat :app:testReleaseUnitTest
Pop-Location
```

The APK is written to `build/app/outputs/flutter-apk/app-release.apk`. To make the smaller package, save the universal APK first and then use `flutter build apk --release --target-platform android-arm64`. Both builds write to the same output path. Local UI renders go to `build/previews`. Java tests cover the QR reader, NFC exchange and UPI request fields. Flutter tests use mock Android channels and exercise payment routing, interrupted flows and test-only balance models. No live call or bank transfer is part of these tests.

The test-only models live under `test/models` and are excluded from the APK. On-device network and provider behaviour require separate verification.

## Project map

- `lib/payment.dart` parses UPI addresses and exact amounts in paise.
- `lib/routing.dart` handles connection choices and app selection. `lib/guides.dart` provides entry, review, permission handling and instructions.
- `lib/main.dart`, `lib/design.dart`, `lib/nfc.dart` and `lib/receive.dart` implement home, shared components, NFC and QR sharing.
- `android/app/src/main/java/in/offlineguide/signalpay/` contains the camera, QR, NFC, network, UPI handoff and fixed phone actions.
- [Manrope](assets/fonts/OFL.txt) provides the typeface. ZXing Core and ZXing Android Embedded use the [Apache 2.0 licence](assets/apache-2.0.txt).
