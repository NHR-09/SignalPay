# Offline payments and custody

## What works without mobile data

SignalPay reads simple QR codes and NFC addresses locally. With mobile coverage and a supported bank-linked SIM, **Start `*99*1#`** requests the Send Money menu. **Full menu** opens [BHIM’s interactive `*99#` menu](https://www.bhimupi.org.in/steps-to-use-99). After the session you can request history with `*99*6#`. [IndusInd Bank lists both shortcuts](https://www.indusind.bank.in/in/en/personal/mobile-banking-services/indus-mobile-ussd.html). Your operator or bank may only offer the main menu. **Call PNB** places a call to [Punjab National Bank’s UPI 123PAY voice service](https://pnb.bank.in/UPI-One-Two-Three-Pay.html). A phone can reach the banking system this way even when mobile data is off. The bank still decides whether funds are available.

[Android Telecom](https://developer.android.com/reference/android/telecom/TelecomManager#placeCall(android.net.Uri,%20android.os.Bundle)) can start the request after an explicit tap and phone permission. Android may show a SIM chooser, USSD dialog or phone call screen. If a mobile provider or phone does not support direct start, use the dialer. [Android’s public USSD API](https://developer.android.com/reference/android/telephony/TelephonyManager#sendUssdRequest(java.lang.String,%20android.telephony.TelephonyManager.UssdResponseCallback,%20android.os.Handler)) provides a request and callback. It does not supply a general interface for navigating a multi-step bank session, entering a UPI PIN or obtaining a bank-confirmed receipt.

The four dial destinations are fixed. You can elect to copy a recipient for manual pasting in supported menus. With separate Android Accessibility consent and a reviewed direct start, [optional USSD prefill](README.md#optional-on-device-ussd-prefill) checks visible Phone prompt labels and can fill three non-secret fields. The user must check and send each reply. SignalPay cannot verify the transaction or control the 123PAY call. [Android’s in-call interface](https://developer.android.com/reference/android/telecom/InCallService) normally belongs to the phone app. SignalPay does not record calls, submit PINs or send keypad tones. [NPCI describes other 123PAY approaches](https://www.npci.org.in/uploads/UPI_OC_NO_209_FY_24_25_Guidelines_on_UPI_features_for_UPI_123_Pay_028aef71ad.pdf) which require participation by a payment provider. To keep more of the flow inside this app, obtain an authorised mobile banking or UPI provider integration supporting the intended channel.

## Where preloaded money goes

**SignalPay has no wallet, top-up address or deposit account.** It cannot accept a preload. Do not transfer funds to someone claiming to activate SignalPay.

In the [UPI Lite funding model documented by NPCI](https://www.npci.org.in/uploads/UPI_OC_138_Introduction_of_On_Device_wallet_UPI_Lite_for_Small_Value_Transactions_a0930bbc3d.pdf#page=1), the user’s bank holds funds in an escrow, pooled or designated account. The supported app’s UPI Common Library keeps the spendable balance on the phone. The app developer does not receive the funds. See also [NPCI’s product booklet](https://www.npci.org.in/uploads/Product_Booklet_1b11326abc.pdf#page=3).

For example, if you have ₹500 available and successfully load all ₹500 into an official wallet, ₹0 of those funds remains available for a regular bank-account payment. The wallet now has ₹500 of spending power, subject to provider limits. The same ₹500 cannot remain available for ordinary UPI as well. If you use two regular bank channels instead, the bank must decide between competing debit requests. SignalPay cannot enforce this across apps or predict the exact error message.

## With no mobile service and no internet

This release blocks the transfer. It never treats a cached balance, NFC address, SMS, or handoff as proof of payment. A QR or tap can identify a recipient without authorising a debit.

[NPCI’s UPI Lite X guide](https://www.npci.org.in/uploads/UPI_LITE_X_Brand_Guidelines_b5007d7240.pdf#page=10) illustrates offline payment flows. The guide alone cannot provision real funds. Live use requires a participating provider’s approved onboarding, funding, device protection, recipient acceptance and reconciliation. This app has no such integration.

## Receipt guarantee for a future offline wallet

**Destroying the payer’s phone must never invalidate a legitimate receipt the recipient already holds.** This is a requirement for a future issuer agreement and implementation. SignalPay 0.8.0 does not issue these receipts. The proposed rules below do not describe an existing NPCI guarantee.

### Who can settle a payment

1. At funding, the issuer sets aside ₹500 and provisions a wallet with ₹500 of spending authority. Until settlement, the issuer records how much funding remains outstanding. It cannot infer how much the device can still spend.
2. At payment, the approved wallet must durably consume the amount before releasing a self-contained receipt. It must prevent reuse after a restore or device replacement. The receipt must bind a unique payment ID, the funded wallet and its issuance period, the amount and currency, and the intended recipient. It must include independently verifiable issuer-backed proof. A saved balance, screenshot or app-generated signature alone is insufficient.
3. The recipient verifies and durably saves the complete receipt before acknowledging acceptance. The issuer must be able to verify it later even after the original phone is disabled or replaced. Redemption requires no payer upload, second signature, acknowledgement or working handset. An interrupted tap without a saved, verified receipt stays unresolved. No party should automatically repeat or reverse it.
4. The recipient or an authorised relay submits the receipt once connected. The issuer records redemption, reduces the outstanding funding and credits the named recipient exactly once. Repeated uploads return the original result. A different claim using the same identifier enters dispute handling. The issuer must protect a legitimate recipient even if a conflicting claim appears first. A payer loss report cannot cancel a pre-existing claim.
5. The provider must guarantee those claims and fund any shortfall. Until that commitment exists, describe offline acceptance as pending and do not offer a guaranteed payment. This release blocks the transaction entirely when both networks are unavailable.

### What a loss report can and cannot change

A loss report should suspend new provisioning against the same funds and block future use where possible. A disconnected phone may not receive a revocation immediately. The provider must distinguish earlier valid receipts from later misuse without relying solely on the payer’s clock. Time limits for creating new payments must not silently erase an accepted claim.

For a single preload, the issuer tracks **outstanding reserve = amount funded − total of distinct receipts settled**. It cannot display the reserve as the payer’s available balance. Suppose the payer spends all ₹500 offline and the second recipient reconnects first.

| Event | Payer can still spend offline | Issuer holds outstanding | Issuer has credited |
| --- | ---: | ---: | ---: |
| Load ₹500 | ₹500 | ₹500 | ₹0 |
| Pay the shop ₹200, then Shravani ₹300 | ₹0 | ₹500 | ₹0 |
| Payer destroys the phone | No device | ₹500 | ₹0 |
| Shravani submits her receipt alone | No device | ₹200 | ₹300 |
| The shop submits its receipt | No device | ₹0 | ₹500 |

Shravani need not wait for the shop’s earlier receipt or the payer’s transaction history. If the shop’s receipt never arrives, the remaining ₹200 stays unresolved. A missing payer upload is never grounds for an automatic refund. Any earlier discretionary reimbursement must be backed separately so the provider can still honour valid receipts. The provider must define how to handle unresolved funds, disputes and late claims under applicable rules.

### If both devices disappear

If the last copy of every payment record is destroyed before any upload, the issuer sees identical evidence whether money changed hands or no payment ever occurred. There is no reliable way to reconstruct who should receive how much. Keep the allocation unresolved and use the provider’s loss and unclaimed-funds process. Never treat silence as proof of payment or proof that funds were unused.

To promise recovery after both phones are lost, require an independent, durable copy **before showing that recovery is guaranteed**. A merchant terminal or a separate offline device can store an encrypted receipt that the issuer can recover without either phone. A backup key available only on one of the two phones defeats this protection. The copy may deliver a claim only to the originally named recipient. For person-to-person transfers without a third store, require connectivity for that stronger guarantee.

### Provider acceptance tests

| Event after a payment | Required result |
| --- | --- |
| Payer disappears permanently, recipient uploads alone | Verify the receipt and pay the named recipient once. |
| Payer reports loss, receives a replacement phone, then the receipt arrives | Honour the prior receipt. Do not reissue the same outstanding funds to the new wallet. |
| Either side resubmits a receipt after an interrupted sync | Return the existing result without another credit. |
| Both phones disappear but an independent copy survives | Recover the claim without either handset and pay only the named recipient. |
| Both phones and every independent record disappear | No automatic credit or refund. Use the approved unresolved-funds process. |

The older Flutter project under `legacy/flutter-0.5.0/` in the original workspace includes an accounting model and settlement tests. They assume a trusted wallet and verified receipts. The Kotlin and Rust release and its source archive exclude that project.

The [Federal Reserve’s analysis of offline payment data loss](https://www.federalreserve.gov/econres/notes/feds-notes/offline-payments-implications-for-reliability-and-resiliency-in-digital-payment-systems-20240816.html) explains why a provider may be unable to verify a lost device’s balance. For India, review any proposed implementation and loss policy with the authorised provider under the [RBI offline payment framework](https://www.rbi.org.in/Scripts/NotificationUser.aspx?Id=12215&Mode=0).
