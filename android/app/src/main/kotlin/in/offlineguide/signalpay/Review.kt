package `in`.offlineguide.signalpay

import android.Manifest
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.graphics.Color
import android.widget.CheckBox
import android.widget.LinearLayout

/** Every handoff is explicit. A return from another app is never proof of a debit. */
class Review(
    private val activity: MainActivity, private val transfer: Transfer?,
    private val shortcut: Route? = null
) {
    private val screen = activity.page(when (shortcut) {
        Route.MENU -> "Use *99#"
        Route.VOICE -> "UPI 123PAY"
        else -> "Review transfer"
    })
    private val routes = activity.routes
    private val content = screen.body.put(activity.column())
    private var selected: Route? = null
    private var confirmed = false
    private var sendMoney = transfer != null
    private var copyOnStart = false
    private var showGuide = false
    private var waiting = false
    private var message: String? = null
    private var apps: List<HandlerApp>? = null

    init {
        screen.refresh = {
            if (!waiting) {
                confirmed = false
                apps = null
                render()
            }
        }
        render()
    }

    private fun options(state: Connection) = state.options(transfer?.payee, shortcut, confirmed)

    private fun select(route: Route?) {
        selected = route
        apps = null
        showGuide = false
        copyOnStart = false
    }

    private fun render() {
        if (!activity.isTop(screen)) return
        val state = routes.status()
        if (state.service != Service.UNKNOWN) confirmed = false
        val choices = options(state)
        if (selected !in choices) {
            val previous = routes.lastMobileChannel?.takeIf {
                !state.online && transfer?.payee?.mobile == true && it in choices
            }
            select(previous ?: choices.firstOrNull())
        }
        with(content) {
            removeAllViews()
            if (transfer != null) details(activity, transfer) else {
                val voice = shortcut == Route.VOICE
                panel().apply {
                    text(if (voice) "PUNJAB NATIONAL BANK" else "USSD BANKING", 12, true, MUTED).letterSpacing = .08f
                    gap(5)
                    text(if (voice) "9188 123 123" else "*99#", 29, true)
                    gap(7)
                    text(if (voice) "For mobile-number transfers. Verify this number on PNB’s official website before calling."
                        else "Use the interactive bank menu with your bank-linked SIM and a mobile signal. No internet needed.", 14, color = MUTED)
                    if (voice) {
                        gap(8)
                        text("https://pnb.bank.in/UPI-One-Two-Three-Pay.html", 13, color = FOREST).setTextIsSelectable(true)
                    }
                }
            }
            gap(16)
            put(activity.row()).apply {
                icon(Glyph.SIGNAL, 33, FOREST, Color.TRANSPARENT)
                gap(4)
                text(when {
                    shortcut != null && state.service == Service.AVAILABLE -> "Mobile service available"
                    shortcut != null && state.service == Service.NONE -> "No mobile service"
                    shortcut == null && state.online -> "Internet available"
                    state.service == Service.AVAILABLE -> "Mobile signal only"
                    state.service == Service.NONE -> "No connection"
                    confirmed -> "Signal confirmed by you"
                    else -> "Mobile signal unknown"
                }, 16, true, weight = 1f)
                iconAction(Glyph.RELOAD, "Check connection again") {
                    confirmed = false
                    apps = null
                    message = null
                    render()
                }
            }
            if (state.service == Service.UNKNOWN && !confirmed) {
                link("My bank-linked SIM has signal") { confirmed = true; message = null; render() }
            }
            if (choices.size > 1) {
                gap(8)
                choices(choices.map { it.label }, choices.indexOf(selected)) { i ->
                    select(choices[i])
                    message = null
                    render()
                }
            }
            gap(16)
            message?.let { note(it, true); gap(12) }
            when (selected) {
                null -> note(if (shortcut != null)
                    "This bank service needs mobile coverage. Check your bank-linked SIM and refresh."
                    else "Transfer blocked. Connect to the internet or restore mobile service. Nothing was sent or queued.", true)
                Route.UPI -> online(requireNotNull(transfer))
                Route.MENU -> bank(false)
                Route.VOICE -> bank(true)
            }
            gap(12)
        }
    }

    private fun LinearLayout.online(t: Transfer) {
        val available = apps
        if (available != null) {
            text("Choose a UPI app", 18, true)
            gap(10)
            note("Only choose an app you recognise and trust. SignalPay cannot verify these apps.", true)
            for (app in available) {
                gap(10)
                panel(padding = 16).apply {
                    press(Color.WHITE, 18, LINE) { dispatch(Route.UPI, app = app) }
                    text(app.name, 16, true)
                    text(app.pkg, 13, color = MUTED)
                }
            }
            link("Cancel") { apps = null; render() }
        } else {
            text(if (t.payee.mobile) "Enter the number in your app" else "Finish in your UPI app", 18, true)
            gap(10)
            text(if (t.payee.mobile) "Only the app will open. Enter the number and amount there. Check the bank’s recipient name before approving."
                else "Your chosen app receives the UPI ID, amount and any QR name or category. Verify the name and amount there. Some apps may decline direct transfers.")
            gap(18)
            action("Choose UPI app") { dispatch(Route.UPI) }
        }
    }

    private fun LinearLayout.bank(voice: Boolean) {
        val target = if (voice) Route.VOICE else Route.MENU
        val service = BankService.forRoute(target, sendMoney)
        if (transfer != null) {
            val field = transfer.payee.addressType
            if (voice) {
                text("PNB voice banking", 18, true)
                gap(6)
                text("Use your bank-linked SIM. Key in the number and amount when prompted. Verify the name and amount before approval. Call charges may apply.", 14, color = MUTED)
                gap(6)
                text("Check 9188 123 123 at pnb.bank.in before calling.", 13, true, FOREST)
            } else {
                choices(listOf("Send money", "Full menu"), if (sendMoney) 0 else 1) {
                    sendMoney = it == 0
                    message = null
                    render()
                }
                gap(12)
                val path = if (sendMoney) field else "Send Money → $field"
                val choice = if (transfer.payee.mobile) "1 · Mobile No." else "3 · UPI ID"
                if (sendMoney) text("On the matching menu, choose $choice", 14, true, FOREST)
                gap(6)
                text(when {
                    sendMoney -> "Use your bank-linked SIM. Check the recipient and amount in the bank menu before approval."
                    else -> "Choose $path on your bank-linked SIM. Verify the recipient and amount before approval."
                }, 14, color = MUTED)
                put(CheckBox(context)).apply {
                    text = if (transfer.payee.mobile) "Copy mobile number when starting" else "Copy UPI ID when starting"
                    isSaveEnabled = false
                    buttonTintList = ColorStateList.valueOf(FOREST)
                    setTextColor(FOREST)
                    typeface = context.face(true)
                    textSize = 14f
                    minHeight = context.dp(48)
                    isChecked = copyOnStart
                    setOnCheckedChangeListener { _, enabled -> copyOnStart = enabled }
                }
            }
        }
        gap(12)
        action(if (voice) "Call PNB · 9188 123 123" else "Start ${service.number}") {
            dispatch(target, direct = true, service = service)
        }
        link(if (voice) "Open dialer · 9188 123 123" else "Use dialer instead") { dispatch(target, service = service) }
        text(if (voice) "Android may show the call screen. Never say your PIN aloud."
            else if (sendMoney) "If your carrier rejects the shortcut, use *99#. Never share your PIN."
            else "Use the bank-linked SIM. Enter your PIN only in the official bank menu.", 13, color = MUTED)
        link(if (showGuide) "Hide steps" else "How to finish") {
            showGuide = !showGuide
            render()
        }
        if (showGuide) {
            panel().apply {
                text("Use the SIM linked to your bank. Phone permission allows direct start. The dialer works without it.", 14)
                gap(10)
                text(if (voice) "Follow PNB’s prompts to choose your bank and register if needed. Select mobile transfer and use the call keypad when asked."
                    else "Use Send Money, then choose UPI ID or Mobile number where supported. Paste only if the menu allows it. Check pasted text. Your clipboard can retain copied details.", 14)
                gap(10)
                text("Cancel if the bank does not confirm the correct name and amount. Only approve inside the official bank service.", 14, true)
            }
        }
    }

    private fun dispatch(target: Route, direct: Boolean = false, app: HandlerApp? = null,
                         service: BankService? = null) {
        if (waiting || !activity.isTop(screen) || target != selected) return
        if (target != Route.UPI && service != BankService.forRoute(target, sendMoney)) return
        if (target !in options(routes.status())) {
            message = "Your connection changed. Nothing was sent. Check the options again."
            apps = null
            render()
            return
        }
        if (target != Route.UPI && direct && activity.checkSelfPermission(Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            waiting = true
            activity.requestPhone { allowed ->
                waiting = false
                message = if (allowed) "Phone permission enabled. Tap again to start the service."
                    else "Phone permission is off. You can still use the dialer below."
                render()
            }
            return
        }
        waiting = true
        message = null
        var launched = false
        try {
            if (target == Route.UPI) {
                val t = requireNotNull(transfer)
                if (app == null) {
                    apps = routes.apps(t.payee.mobile).takeIf { it.isNotEmpty() }
                    if (apps == null) message = "No compatible UPI app found. Nothing was sent."
                    return
                }
                check(apps?.contains(app) == true)
                routes.open(t, app)
            } else {
                val recipient = transfer?.payee?.id
                if (copyOnStart && target == Route.MENU && recipient != null) {
                    if (!activity.hasWindowFocus() || runCatching { activity.copyForBank(recipient) }.isFailure) {
                        message = "Couldn’t copy. Turn off copying to enter the recipient manually."
                        return
                    }
                }
                routes.bank(requireNotNull(service), direct)
                if (transfer?.payee?.mobile == true) routes.rememberMobileChannel(target)
            }
            launched = true
        } catch (_: RuntimeException) {
            apps = null
            message = when {
                target == Route.UPI -> "Couldn’t open a UPI app. Check your bank history before trying again."
                direct -> "Direct start unavailable. Check your SIM or use the dialer."
                else -> "Dialer unavailable. Use a supported phone."
            }
            return
        } finally {
            waiting = false
            if (!launched) render()
        }
        activity.afterLaunch(transfer, target, direct)
    }
}
