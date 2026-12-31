package `in`.offlineguide.signalpay

import android.Manifest
import android.content.pm.PackageManager
import android.widget.LinearLayout
import android.widget.Toast

internal fun LinearLayout.details(activity: MainActivity, t: Transfer) = panel().apply {
    text(if (t.kind == Kind.MERCHANT) "MERCHANT TRANSFER" else "PERSONAL TRANSFER", 11, true, MUTED).letterSpacing = .09f
    gap(6)
    put(activity.row()).apply {
        val number = rupees(t.paise)
        text("₹$number", 34, true, weight = 1f)
        copyButton(activity, "amount", number)
    }
    gap(4)
    put(activity.row()).apply {
        text(t.payee.id, 17, true, weight = 1f)
        copyButton(activity, t.payee.addressType, t.payee.id)
    }
    if (t.payee.fixed != null) text("Amount locked · verify with the recipient", 13, true, FOREST)
    if (t.payee.name.isNotEmpty()) text("Unverified label · ${t.payee.name}", 13, color = MUTED)
}

private fun LinearLayout.copyButton(activity: MainActivity, field: String, value: String) {
    iconAction(Glyph.COPY, "Copy $field") {
        if (!isAttachedToWindow || !activity.hasWindowFocus()) return@iconAction
        val result = runCatching { activity.copyForBank(value) }
        Toast.makeText(activity, if (result.isSuccess) "Check the value after pasting." else "Copy unavailable.",
            Toast.LENGTH_SHORT).show()
    }
}

// Discard the submitted form. Back, resume and repeated taps cannot replay a transfer.
internal fun MainActivity.afterLaunch(transfer: Transfer?, route: Route, direct: Boolean) {
    discardForm()
    val screen = page(if (transfer == null) "Bank service" else "Check payment")
    val content = screen.body.put(column())
    var historyRequested = false
    var error: String? = null
    var confirmed = false

    fun draw() {
        if (!isTop(screen)) return
        val signal = routes.status().service
        if (signal != Service.UNKNOWN) confirmed = false
        with(content) {
            removeAllViews()
            if (transfer != null) {
                details(this@afterLaunch, transfer)
                gap(16)
            }
            note("Status unknown. SignalPay can’t see the bank result. Check your bank history and confirm receipt before trying again.", true)
            gap(16)
            text(when (route) {
                Route.VOICE -> "Use your phone’s keypad when PNB asks. You can listen to history on the call. End the call before opening another bank service."
                Route.MENU -> "Finish in the bank menu. If your network rejects the shortcut, use *99# from Home. Check for a debit first."
                Route.UPI -> "Check the transaction in your UPI app or bank account."
            }, 14, color = MUTED)
            gap(16)
            if (route != Route.UPI) {
                error?.let { note(it, true); gap(10) }
                when {
                    historyRequested -> text("History requested. Only the bank can confirm a debit.", 14, true)
                    signal == Service.NONE -> text("Mobile service is required for *99*6#.", 14, color = MUTED)
                    signal == Service.UNKNOWN && !confirmed ->
                        link("My bank-linked SIM has signal") { confirmed = true; draw() }
                    else -> {
                        val start = direct && checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                        action(if (start) "Bank history · *99*6#" else "Dial history · *99*6#", MINT, FOREST) {
                            if (!isTop(screen) || historyRequested) return@action
                            val current = routes.status().service
                            if (current == Service.NONE || current == Service.UNKNOWN && !confirmed) {
                                draw()
                                return@action
                            }
                            historyRequested = true
                            error = null
                            try {
                                routes.bank(BankService.HISTORY, start)
                            } catch (_: RuntimeException) {
                                historyRequested = false
                                error = "History unavailable. Check with your bank before trying another transfer."
                            }
                            draw()
                        }
                    }
                }
                gap(12)
            }
            action("Back to home") { goHome() }
        }
    }
    screen.refresh = { confirmed = false; draw() }
    draw()
}
