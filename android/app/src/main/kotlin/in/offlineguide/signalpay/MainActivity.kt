package `in`.offlineguide.signalpay

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.util.concurrent.Executors

private const val CAMERA = 101
private const val IMAGE = 102
private const val CALL = 103
private const val CONTACT = 104
private const val ADDRESS = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
private const val MONEY = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

class MainActivity : Activity() {
    class Screen(val view: ScrollView, val body: LinearLayout) {
        var refresh: (() -> Unit)? = null
    }
    private val stack = mutableListOf<Screen>()
    private val decoder = Executors.newSingleThreadExecutor()
    private lateinit var root: FrameLayout
    private lateinit var nfc: NfcSession
    lateinit var routes: PaymentRoutes
        private set
    private var permissionCallback: ((Boolean) -> Unit)? = null
    private var contactField: EditText? = null
    private var reading = false
    private var resumed = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        root = FrameLayout(this).apply {
            setBackgroundColor(PAPER)
            if (Build.VERSION.SDK_INT >= 35) {
                setOnApplyWindowInsetsListener { view, insets ->
                    val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                    view.setPadding(b.left, b.top, b.right, b.bottom)
                    insets
                }
            }
        }
        setContentView(root)
        nfc = NfcSession(this)
        routes = PaymentRoutes(this) { stack.lastOrNull()?.refresh?.invoke() }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { back() }
        }
        home()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        routes.start()
        stack.lastOrNull()?.refresh?.invoke()
    }

    override fun onPause() {
        resumed = false
        routes.stop()
        nfc.stop()
        super.onPause()
    }

    override fun onDestroy() {
        decoder.shutdownNow()
        contactField = null
        permissionCallback = null
        stack.clear()
        super.onDestroy()
    }

    // API 33+ uses the platform dispatcher registered in onCreate. Older
    // devices have only the legacy Activity callback.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Deprecated("Compatibility fallback for API 24 through 32")
    override fun onBackPressed() { back() }

    fun isTop(screen: Screen) = stack.lastOrNull() === screen

    internal fun back() {
        if (stack.size <= 1) { finish(); return }
        nfc.stop()
        stack.removeAt(stack.lastIndex)
        show(stack.last())
        stack.last().refresh?.invoke()
    }

    internal fun discardForm() {
        nfc.stop()
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun goHome() {
        discardForm()
        show(stack.first())
        stack.first().refresh?.invoke()
    }

    private fun show(screen: Screen) {
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(root.windowToken, 0)
        root.removeAllViews()
        root.addView(screen.view, FrameLayout.LayoutParams(-1, -1))
    }

    fun page(title: String? = null): Screen {
        val body = column().apply { pad(20, 16) }
        val center = FrameLayout(this)
        val maxWidth = if (resources.configuration.screenWidthDp > 520) dp(520) else -1
        center.addView(body, FrameLayout.LayoutParams(maxWidth, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        val view = ScrollView(this).apply {
            isSaveEnabled = false
            addView(center, FrameLayout.LayoutParams(-1, -2))
        }
        if (title != null) {
            body.put(row()).apply {
                iconAction(Glyph.BACK, "Go back") { back() }
                gap(12)
                text(title, 21, true, weight = 1f)
            }
            body.gap(22)
        }
        return Screen(view, body).also { stack.add(it); show(it) }
    }

    fun problem(message: String, title: String = "Check the details") {
        if (!resumed || isFinishing || isDestroyed) return
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("Close", null).show()
    }

    private fun validate(block: () -> Unit) {
        try { block() } catch (e: IllegalArgumentException) {
            problem(e.message ?: "Check the payment details.")
        }
    }

    private fun home() {
        val screen = page()
        screen.body.homeLayout(screen)
    }

    private fun LinearLayout.homeLayout(screen: Screen) {
        put(row()).apply {
            icon(Glyph.SIGNAL, 40, LIME, FOREST)
            gap(10)
            text("SignalPay", 24, true, weight = 1f)
            iconAction(Glyph.HELP, "How it works") { help() }
        }
        gap(16)
        put(HeroPanel(context)).apply {
            val status = label("", 11, true, LIME).apply { letterSpacing = .09f }
            put(row()).apply {
                icon(Glyph.SIGNAL, 28, LIME, FOREST)
                gap(4)
                put(status, 1f)
            }
            gap(8)
            val width = resources.configuration.screenWidthDp
            put(row()).apply {
                text("Pay with\nUPI", if (width < 370) 27 else 31, true, Color.WHITE, 1f)
                if (width >= 350 && resources.configuration.fontScale <= 1.15f) {
                    put(CardArt(context), width = if (width < 380) 78 else 98, height = if (width < 380) 83 else 104)
                }
            }
            gap(12)
            val hint = text("", 14, color = 0xffd5eae2.toInt())
            screen.refresh = {
                val state = routes.status()
                status.text = when {
                    state.online -> "INTERNET AVAILABLE"
                    state.service == Service.AVAILABLE -> "MOBILE SIGNAL ONLY"
                    state.service == Service.NONE -> "NO CONNECTION"
                    else -> "CHECK MOBILE SIGNAL"
                }
                hint.text = when {
                    state.online -> "Scan to use your UPI app. With a bank-linked SIM, you can also use *99# or 123PAY."
                    state.service == Service.NONE -> "You can prepare a transfer. Restore mobile service or internet to continue."
                    else -> "Use *99# for a UPI ID or call 123PAY for a mobile number. Both need a bank-linked SIM."
                }
            }
            screen.refresh?.invoke()
            gap(19)
            put(row()).apply {
                val scan = put(row(), 1f).apply {
                    gravity = Gravity.CENTER
                    minimumHeight = dp(58)
                    pad(8, 6)
                    press(LIME, 16) { getQr(CAMERA) }
                }
                scan.icon(Glyph.SCAN, 37, FOREST, Color.TRANSPARENT)
                scan.text("Scan UPI QR", 16, true, FOREST, 0f).apply {
                    layoutParams.width = -2
                }
                gap(10)
                iconAction(Glyph.IMAGE, "Choose QR image", 58, Color.WHITE, 0xff225a51.toInt()) { getQr(IMAGE) }
            }
        }
        gap(12)
        put(row()).apply {
            action("Use *99#", MINT, FOREST, 1f) { Review(this@MainActivity, null, Route.MENU) }.textSize = 14f
            gap(10)
            action("UPI 123PAY", MINT, FOREST, 1f) { page("UPI 123PAY").body.mobileForm(voice = true) }.textSize = 14f
        }
        gap(20)
        text("Send or receive", 18, true)
        gap(12)
        panel(padding = 0).apply {
            option(Glyph.PERSON, "Pay a person", "Mobile number or UPI ID") { enter(Kind.PERSON) }
            option(Glyph.SHOP, "Pay a merchant", "Enter a shop’s UPI ID or link") { enter(Kind.MERCHANT) }
            option(Glyph.QR, "Show my QR", "Share your UPI ID by QR or NFC") { receive() }
            option(Glyph.NFC, "Read by NFC", "Get a UPI ID from a phone or tag") { nfcPage() }
        }
        gap(10)
    }

    private fun LinearLayout.option(glyph: Glyph, title: String, detail: String, onTap: () -> Unit) {
        if (childCount > 0) put(View(context), height = 1).apply {
            setBackgroundColor(LINE)
            (layoutParams as LinearLayout.LayoutParams).leftMargin = dp(71)
        }
        put(row()).apply {
            press(Color.TRANSPARENT, 18, click = onTap)
            pad(14, 13)
            icon(glyph)
            gap(12)
            put(column(), 1f).apply {
                text(title, 16, true)
                gap(3)
                text(detail, 13, color = MUTED)
            }
            put(Symbol(context, Glyph.NEXT, MUTED), width = 28, height = 36)
        }
    }

    @Suppress("DEPRECATION")
    private fun getQr(request: Int) {
        if (reading) return
        val intent = if (request == CAMERA) Intent(this, ScanActivity::class.java)
            else Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        try {
            reading = true
            startActivityForResult(intent, request)
        } catch (_: RuntimeException) {
            reading = false
            problem("Scanner unavailable. Enter the UPI ID manually.")
        }
    }

    @Suppress("DEPRECATION")
    private fun pickPhone(field: EditText) {
        if (contactField != null || !field.isAttachedToWindow) return
        contactField = field
        try {
            startActivityForResult(Intent(Intent.ACTION_PICK).setType(Phone.CONTENT_TYPE), CONTACT)
        } catch (_: RuntimeException) {
            contactField = null
            problem("Number picker unavailable. Type a mobile number instead.")
        }
    }

    private fun phonePicked(result: Int, data: Intent?) {
        val field = contactField ?: return
        if (result != RESULT_OK) { contactField = null; return }
        val before = field.text.toString()
        val uri = data?.data
        decoder.execute {
            val number = runCatching {
                require(uri != null && uri.scheme == "content" && uri.authority == ContactsContract.AUTHORITY)
                contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)?.use { cursor ->
                    require(cursor.moveToFirst() && cursor.isLast)
                    val raw = cursor.getString(cursor.getColumnIndexOrThrow(Phone.NUMBER))
                    require(raw != null && raw.length <= 32)
                    PaymentCore.mobile(raw).id
                }
            }.getOrNull()
            runOnUiThread {
                if (contactField !== field) return@runOnUiThread
                contactField = null
                if (!field.isAttachedToWindow || field.text.toString() != before) return@runOnUiThread
                if (number == null) problem("Choose a 10-digit Indian mobile number or enter it manually.")
                else {
                    field.setText(number)
                    field.setSelection(number.length)
                }
            }
        }
    }

    @Deprecated("Local camera, contact and document picker results")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request == CONTACT) { phonePicked(result, data); return }
        if (!reading || (request != CAMERA && request != IMAGE)) return
        val screen = stack.last()
        fun deliver(value: String?) {
            root.post {
                reading = false
                if (!isTop(screen) || isDestroyed || isFinishing) return@post
                if (value == null) problem("Choose a clear image with one UPI QR code or enter the UPI ID.", "Couldn’t read QR")
                else validate {
                    val payee = PaymentCore.parse(value, scanned = true)
                    if (payee.fixed != null && payee.kind == Kind.MERCHANT) {
                        Review(this@MainActivity, Transfer(payee, payee.fixed, Kind.MERCHANT))
                    } else amount(payee)
                }
            }
        }
        if (result != RESULT_OK) {
            reading = false
            if (request == CAMERA && result == RESULT_FIRST_USER) {
                root.post { problem("Allow camera permission or choose a local QR image.", "Camera unavailable") }
            }
        } else if (request == CAMERA) deliver(data?.getStringExtra("qr"))
        else {
            val uri = data?.data
            if (uri == null) { deliver(null); return }
            decoder.execute {
                val value = try { Qr.read(contentResolver, uri) } catch (_: Exception) { null }
                runOnUiThread { if (isTop(screen)) deliver(value) else reading = false }
            }
        }
    }

    fun requestPhone(reply: (Boolean) -> Unit) {
        if (permissionCallback != null) return
        permissionCallback = reply
        try { requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), CALL) }
        catch (_: RuntimeException) { permissionCallback = null; reply(false) }
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if (code == CALL) {
            val reply = permissionCallback
            permissionCallback = null
            reply?.invoke(grants.singleOrNull() == PackageManager.PERMISSION_GRANTED)
        }
    }

    private fun LinearLayout.amountChips(value: EditText) {
        gap(10)
        put(row()).apply {
            listOf("50", "100", "500").forEachIndexed { i, v ->
                if (i > 0) gap(8)
                action("₹$v", MINT, FOREST, 1f) { value.setText(v); value.setSelection(v.length) }.apply {
                    minHeight = dp(44)
                    textSize = 14f
                }
            }
        }
    }

    private fun LinearLayout.mobileForm(voice: Boolean) {
        text("UPI-linked mobile number", 15, true)
        gap(10)
        val number = put(row()).run {
            val input = field("10-digit number", InputType.TYPE_CLASS_PHONE, 32)
            input.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            gap(10)
            iconAction(Glyph.PERSON, "Pick a mobile number", 54) { pickPhone(input) }
            input
        }
        gap(18)
        text("Amount in rupees", 15, true)
        gap(10)
        val money = field("₹ 0.00", MONEY, 10, large = true)
        number.imeOptions = (number.imeOptions and android.view.inputmethod.EditorInfo.IME_MASK_ACTION.inv()) or
            android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
        amountChips(money)
        gap(12)
        text("App limit ₹5,000. Your bank may set a lower limit.", 13, color = MUTED)
        gap(18)
        action("Review transfer") {
            validate {
                require(contactField !== number) { "Wait for the selected number to load." }
                val recipient = PaymentCore.mobile(number.text.toString())
                val paise = PaymentCore.paise(money.text.toString())
                Review(this@MainActivity, Transfer(recipient, paise, Kind.PERSON), if (voice) Route.VOICE else null)
            }
        }
        if (voice) {
            link("Registration and other PNB services") { Review(this@MainActivity, null, Route.VOICE) }
        }
        gap(12)
        note(if (voice) "123PAY uses a phone call. Keep your bank-linked SIM active. Enter the details on the call when prompted."
            else "Check the number with the recipient. If your bank does not support mobile transfers, ask for their UPI ID.")
    }

    private fun enter(kind: Kind) = with(page(if (kind == Kind.PERSON) "Pay a person" else "Pay a merchant").body) {
        var mobile = kind == Kind.PERSON
        val fields = column()
        fun showFields() {
            fields.removeAllViews()
            if (mobile) {
                fields.mobileForm(voice = false)
                return
            }
            fields.text("Recipient’s UPI ID or link", 15, true)
            fields.gap(10)
            val input = fields.field("name@bank", ADDRESS, 2048)
            fields.gap(18)
            fields.action("Continue") {
                validate {
                    val raw = input.text.toString()
                    amount(PaymentCore.parse(raw, kind = kind))
                }
            }
            fields.gap(18)
            fields.note("Use a direct UPI ID or simple upi://pay link. Never enter a PIN, OTP or card details here.")
        }
        if (kind == Kind.PERSON) {
            choices(listOf("Mobile", "UPI ID"), 0) { mobile = it == 0; showFields() }
            gap(22)
        }
        put(fields)
        showFields()
    }

    private fun amount(payee: Payee) = with(page("Transfer details").body) {
        panel().apply {
            text("${payee.addressType.uppercase()}  •  UNVERIFIED", 11, true, MUTED).letterSpacing = .08f
            gap(8)
            text(payee.id, 21, true)
            if (payee.name.isNotEmpty()) { gap(5); text("QR label · ${payee.name}", 14, color = MUTED) }
        }
        var recipient = payee.kind
        if (recipient == null) {
            gap(18)
            text("Who are you paying?", 15, true)
            gap(9)
            choices(listOf("Person", "Merchant"), -1) {
                recipient = if (it == 0) Kind.PERSON else Kind.MERCHANT
            }
        }
        gap(24)
        text(if (payee.fixed == null) "Amount in rupees" else "Amount from QR · locked", 15, true)
        gap(10)
        val value = if (payee.fixed == null) field("₹ 0.00", MONEY, 10, large = true) else null
        if (value != null) amountChips(value)
        else panel().text("₹ ${rupees(requireNotNull(payee.fixed))}", 28, true)
        gap(12)
        text("App limit ₹5,000. Your bank may set a lower limit.", 13, color = MUTED)
        gap(20)
        action("Review transfer") {
            validate {
                val kind = requireNotNull(recipient) { "Choose Person or Merchant first." }
                val paise = payee.fixed ?: PaymentCore.paise(value!!.text.toString())
                Review(this@MainActivity, Transfer(payee, paise, kind))
            }
        }
        gap(18)
        note("Confirm the name and amount in the bank flow. Use a merchant’s own checkout for orders or invoices.", true)
    }

    private fun receive() = with(page("Show my QR").body) {
        text("Your UPI ID", 15, true)
        gap(8)
        val id = field("name@bank", ADDRESS, 129)
        gap(17)
        text("Name registered with your bank", 15, true)
        gap(8)
        val name = field("Full name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, 60)
        gap(17)
        text("Amount in rupees · optional", 15, true)
        gap(8)
        val money = field("Any amount", MONEY, 10)
        gap(22)
        action("Create personal QR") {
            validate {
                val link = PaymentCore.receive(id.text.toString(), name.text.toString(), money.text.toString())
                val me = PaymentCore.parse(link, scanned = true)
                val grid = try { Qr.encode(link) } catch (_: Exception) {
                    problem("Could not create the QR. Check the details.")
                    return@validate
                }
                with(page("My personal QR").body) {
                    panel().apply {
                        text("CHECK YOUR UPI ID", 12, true, MUTED).gravity = Gravity.CENTER
                        gap(8)
                        text(me.id, 20, true).gravity = Gravity.CENTER
                        text(me.name, 15, color = MUTED).gravity = Gravity.CENTER
                        put(QrView(context, grid)).contentDescription = "Your personal UPI QR"
                        me.fixed?.let { text("₹${rupees(it)}", 22, true).gravity = Gravity.CENTER }
                    }
                    gap(14)
                    note("Never enter a PIN to receive money. Check for a credit in your bank account.")
                    gap(16)
                    action("Share by NFC") { nfcPage(link) }
                    link("Done") { goHome() }
                }
            }
        }
        gap(16)
        note("Verify your UPI ID before sharing. SignalPay creates the code locally and cannot verify your account.")
    }

    private fun nfcPage(address: String? = null) {
        val sharing = address != null
        val screen = page(if (sharing) "Share by NFC" else "Read by NFC")
        var message: String? = null
        fun draw() {
            if (!isTop(screen)) return
            with(screen.body) {
                while (childCount > 2) removeViewAt(2)
                val enabled = nfc.enabled && (!sharing || nfc.canShare)
                panel().apply {
                    put(row()).apply {
                        icon(Glyph.NFC)
                        gap(10)
                        text(if (enabled) "NFC is on" else "NFC unavailable", 17, true, weight = 1f)
                        if (!nfc.busy) iconAction(Glyph.RELOAD, "Refresh NFC") { draw() }
                    }
                    gap(14)
                    text(when {
                        nfc.busy -> "Hold the devices close together. Keep both screens unlocked."
                        !enabled -> "Check your NFC settings or use a QR instead."
                        sharing -> "One nearby reader can read your UPI ID, name and optional amount for 30 seconds. Start only when ready."
                        else -> "Read a UPI tag or ask the other person to choose Show my QR, then Share by NFC."
                    }, 15, color = MUTED)
                }
                gap(18)
                fun begin(tap: Tap) {
                    message = null
                    nfc.start(tap, address) { uri, failure ->
                        if (!isTop(screen)) return@start
                        message = failure ?: if (sharing) "Address shared. Check your bank for any credit." else null
                        draw()
                        if (uri != null) validate {
                            amount(PaymentCore.parse(uri, true, if (tap == Tap.PHONE) Kind.PERSON else null))
                        }
                    }
                    if (nfc.busy) draw()
                }
                if (nfc.busy) action("Cancel tap") { nfc.stop(); draw() }
                else if (enabled) {
                    if (sharing) action("Start sharing") { begin(Tap.SHARE) }
                    else {
                        action("Read a phone") { begin(Tap.PHONE) }
                        gap(10)
                        action("Read a UPI tag", Color.WHITE, FOREST) { begin(Tap.TAG) }
                    }
                }
                message?.let { gap(12); note(it, true) }
                gap(16)
                note("NFC shares recipient details only. To pay, use your UPI app online or the bank menu with a mobile signal.")
            }
        }
        screen.refresh = { if (!nfc.busy) draw() }
        draw()
    }

    private fun help() = with(page("How it works").body) {
        note("Your bank or UPI app handles payment approval. SignalPay cannot confirm a transfer or verify an account.")
        for ((heading, body) in listOf(
            "Pay a person or shop" to "Scan a simple UPI QR or enter a UPI ID. For order codes, invoices or signed requests, use the merchant’s checkout. Never rely on a QR name alone.",
            "Pay without data" to "Use your bank-linked SIM with mobile signal. Check the default SIM for calls. Your bank and operator must support the chosen service. Registration or charges may apply.",
            "What does phone permission do?" to "Start *99*1# requests Send Money. Use *99# for the full menu. Call PNB places a real 123PAY call. Use the dialer to continue without phone permission.",
            "What do I enter?" to "Enter the recipient and amount in the bank menu or on PNB’s keypad. Some menus allow pasting. Always check the bank’s recipient name and amount. Only approve in the official service.",
            "What if I lose service?" to "With no mobile signal or internet, transfers are blocked. Nothing is queued. This app has no stored balance.",
            "Did my payment go through?" to "Verify the name and amount with your bank before approval. Afterwards, use *99*6# where supported or check your bank statement. Confirm receipt. If unclear, contact your bank before trying again.",
            "What stays private?" to "SignalPay saves no payment history. A chosen UPI app receives the ID, amount and any QR label or category. The contact picker reads one number you choose. Your last mobile method is remembered for this session. The clipboard and phone app may retain data. Never share a PIN or OTP with anyone."
        )) {
            gap(20)
            text(heading, 17, true)
            gap(5)
            text(body, 15, color = MUTED)
        }
        gap(16)
        for ((heading, path) in listOf("Manrope licence" to "fonts/OFL.txt", "ZXing licence" to "apache-2.0.txt")) {
            link(heading) {
                val license = assets.open(path).bufferedReader().use { it.readText() }
                page(heading).body.text(license, 13)
            }
        }
    }
}
