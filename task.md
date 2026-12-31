# SignalPay · Mobile payments

## Goal

Make the `*99#` and 123PAY flows as close as possible to paying in a UPI app on Android. Use the existing Kotlin and Rust app, public Android features and a bank-linked SIM. Leave offline NFC payments aside. Keep real money authorisation with the user and their bank.

## Work log

- [x] 1. Check the current app, official bank instructions and Android APIs for supported ways to send the recipient and amount, start a session and get a result. Record what can be completed locally before changing the payment flow.
  - Checked [IndusInd’s USSD table](https://www.indusind.bank.in/in/en/personal/mobile-banking-services/indus-mobile-ussd.html) and [PNB’s IVR instructions](https://pnb.bank.in/UPI-One-Two-Three-Pay.html). They publish `*99*1#` for transfers, `*99*6#` for history and `9188123123` for PNB 123PAY. [Android Telecom](https://developer.android.com/reference/android/telecom/TelecomManager) can start a session. [TelephonyManager](https://developer.android.com/reference/android/telephony/TelephonyManager) offers a single USSD request and callback. Neither exposes a portable multi-step bank session or a verified payment result to this app. Leave recipient entry, amount, verification and PIN under user control.
- [x] 2. Open Send Money with `*99*1#` for prepared transfers. Preserve `*99#` for the full menu, including a fallback on unsupported networks. Check the exact direct and dialer destinations.
  - Added fixed Send Money and full-menu destinations. The Android suite passed. Tests checked both Telecom and the dialer, rejected a stale shortcut after switching modes and confirmed that a merchant ID never enters the phone URI.
- [x] 3. Shorten the review flow, expose the live action without scrolling through a tutorial, and offer explicit recipient copying when starting USSD. Check that denied permissions, loss of coverage and unrelated routes cannot trigger clipboard writes.
  - Compact actions and expandable help are in place. All 12 Android UI tests passed, including opt-in copying only on start, independent amount copying, the sensitive preview flag, denied phone permission, switching routes and loss of coverage. Inspected the rendered merchant screen.
- [x] 4. Prepare mobile-number transfers on a single form with amount shortcuts. Keep the home 123PAY flow on PNB even with internet, maintain access to registration, and never insert phone or amount into the IVR destination.
  - The combined mobile form and 123PAY route passed the Android suite, including mobile-only mode, data + coverage together, mobile signal loss with Wi-Fi available, merchant exclusion, and the exact `tel:9188123123` destination.
- [x] 5. Reduce typing for people by offering Android’s single phone-number picker in both mobile forms. Validate one selected number in Rust. Test valid, cancelled and untrusted results without requesting contacts permission.
  - The picker requests a single phone number and rejects unrelated URIs. Both focused Android tests passed after fixing the fake cursor and checking picker intents separately. All seven Rust tests passed, including formatting and dial-control rejection.
- [x] 6. Bring the user directly to their reviewed details after launch. Keep payment status unknown, prevent accidental re-submission with Back or resume, and offer a separate bank history shortcut (`*99*6#`) after the phone session.
  - All 20 Android UI tests passed. Back now goes home after launch. Two separate tests check call and dialer history requests. A stale payment button, returning to the app, duplicate taps and a change to airplane mode cannot re-send a request. History never produces a SignalPay receipt.
- [x] 7. Detect loss of validated internet during review and surface mobile options without a manual refresh. Reuse the last mobile channel within the session for another mobile number. Do not change an available explicit choice or initiate a call on a network event.
  - All 22 Android UI tests passed. A foreground network callback now refreshes available options when data drops. Available choices remain selected. Only the last phone channel is reused for another mobile number while the activity is alive. No tap, call or payment is generated on a connection event.
- [x] 8. Skip the redundant amount screen when a supported merchant QR already provides a locked amount and merchant category. Preserve explicit review, unverified details and the person/merchant question when the QR is ambiguous. Verify exact handoff contents.
  - Fixed merchant QRs now land on review with the amount locked. Both new camera scenarios passed, including a QR without merchant classification. Inspected the 320 dp review screen and verified only the fixed USSD destination reaches Android.
- [x] 9. Promote both mobile actions on the home screen, display current service availability, and update in-app help. Check the small-screen rendering and reconnection behaviour.
  - Moved both service shortcuts below the scanner. All 24 Android UI tests passed. The 320 × 660 dp render shows both buttons, and the status changes when data returns without starting a phone action.
- [x] 10. Verify the release, document exact supported steps and remaining manual steps, run Rust and Android suites and lint, inspect signing, native libraries, ABI alignment and requested permissions, and package the APK and source.
  - First release pass completed with 36 Android/JVM tests and seven Rust tests passing. Lint flagged a clipboard constant introduced in API 33. Switched to its documented string key so the APK remains compatible with API 24.
  - Final build passed 36 Android/JVM and seven Rust tests. Lint reports zero errors and two dependency update warnings. The 1,134,519-byte development-signed APK has the same signing certificate as 0.6.0. Verified version 7, packaging, three JNI entry points and 16 KB alignment. Permissions are camera, network state, NFC and phone calls. The package includes no SMS, contacts, internet, screen-reading or call-log access.
  - Release files are under `dist/SignalPay-0.7.0/` in the workspace, including the APK, its SHA-256 checksum, native project source archive, previews, licences and this log.

## On-device USSD assistance · 0.8.0

- [x] 11. Check the public Android interfaces for the phone dialog shown on the Motorola. Identify which actions can stay local without handling secrets or hiding the bank’s confirmation.
  - Android’s [Phone implementation](https://android.googlesource.com/platform/packages/services/Telephony/+/refs/heads/main/src/com/android/phone/PhoneUtils.java) owns this dialog. The public USSD callback has no session reply API. Android supports [setting text on an exposed editable node](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction#ACTION_SET_TEXT) with separate, user-granted access. Limit this to opt-in non-secret prefill in the visible Phone dialog. Keep every Send and all authorisation manual.
- [x] 12. Build a strict offline rule for the supplied Send Money screen, mobile/UPI ID and amount. Reject mismatched order, ambiguous screens, expired sessions and further prompts. Test the pure rules.
  - Five Kotlin/JNI tests passed. The complete supplied menu determines the first field. A wrong order, expired session, unsupported label or failed fill ends assistance. A window cannot be filled twice. The plan revalidates the recipient through Rust.
- [x] 13. Add an optional Android adapter for visible system Phone dialogs. Restrict events, require a blank non-secret field, check screen lock and timeouts, and test rejection of unrelated windows. Never press Send or use gestures.
  - All nine focused tests passed, including Robolectric checks of the only permitted write action and rejection of password flags, existing text, sensitive fields, wrong IDs and wrong windows. The service is idle until a reviewed request and has no gesture support.
- [x] 14. Add informed setup, visible assisted start, manual fallback and an immediate stop control. Limit prefill to a reviewed direct `*99*1#` start. Ensure permission changes, dialer, voice, full menu and history cannot activate it.
  - All 29 Android UI tests passed with simulated services. They cover separate Android setup and per-transfer opt-in, no launch after granting permission, no clipboard use during prefill, explicit stop, Back, unavailable access and ordinary manual routes. Inspected both setup and assisted review renders.
- [x] 15. Check the session lifecycle and packaged service restrictions. Add tests for real service callbacks using simulated Android connections. Tighten any checks that testing exposes before packaging.
  - The five service tests passed, including full callbacks through a simulated Phone window, expired or interrupted access, screen-off, mismatched and stale dialogs, and Android-only binding metadata. Updated the helper to refresh the prompt and field before every write.
- [x] 16. Run the complete native release checks, verify the APK metadata and certificate, update documentation, package source and copy the APK to the connected phone when storage is available.
  - Release 0.8.0 passed all 55 Android/JVM tests and seven Rust tests. Lint found zero errors and three warnings, two for available upgrades and one for the API 31 accessibility-tool flag on older devices. Verified the development signature against 0.7.0, the service’s Android binding permission, Phone-only XML, disabled gestures, native ABI alignment and JNI entry points. Copied SignalPay-0.8.0.apk to the Motorola Edge 70 Fusion Downloads folder. The file read back from the phone matched SHA-256. Installation, Accessibility consent and live carrier tests remain with the phone owner. No PIN or money was involved.

## Installation and privacy · 0.9.0

- [x] 17. Check the reported Android installation warning against official Play Protect guidance. Audit all sensitive access, SDKs, local retention and external actions before changing the app.
  - The warning matches [Google’s Play Protect guidance](https://developers.google.com/android/play-protect/warning-dev-guidance). [Google’s India notice](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/) identifies Accessibility among the permissions checked. Compared with 0.7.0, the 0.8.0 build added a screen-reading and field-filling service. The local QR, contact, network, NFC, clipboard, UPI app selection and phone routes were reviewed for the policy. The private tester contact route was chosen by the user.
- [ ] 18. Remove the Accessibility service, setup flow, window access and related package query from the active project. Preserve earlier work in the verified 0.8.0 source archive and retain manual USSD, direct user-initiated phone actions, payment review and bank authorisation.

## What still happens outside SignalPay

- **USSD** opens an operator-hosted session. The bank controls the available choices and fields. If the shortcut fails, check for a debit first and use the full menu if appropriate. The optional Android service may prefill a response. It has no USSD session API for answering the bank. The user still checks and sends each reply.
- **123PAY** uses a real phone call. [Android’s in-call interface](https://developer.android.com/reference/android/telecom/InCallService) is normally handled by the phone app. Using timed tones would risk entering digits into the wrong prompt. The user follows the bank’s instructions on their keypad.
- **Payment confirmation** must come from the bank. Returning, closing a menu or opening history proves nothing about settlement. A provider integration would be needed to supply an authenticated result. No live SIM, bank interaction or transfer was used for these tests.

## How this log works

After each change, record the check and its result, then add the next task based on the remaining steps. Verify the final APK and document any bank or device requirements. Tests use simulated Android services and never place a live call or send money.
