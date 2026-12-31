package `in`.offlineguide.signalpay

import android.Manifest
import android.app.Activity
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.content.ComponentName
import android.content.pm.ResolveInfo
import android.net.Uri
import android.telecom.TelecomManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Looper
import android.provider.Settings
import android.telephony.ServiceState
import android.telephony.TelephonyManager
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Suppress("DEPRECATION")
class AppTest {
    private lateinit var controller: ActivityController<MainActivity>
    private lateinit var activity: MainActivity
    private val root get() = activity.findViewById<ViewGroup>(android.R.id.content)

    @Before fun setup() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup().windowFocusChanged(true)
        activity = controller.get()
        idle()
    }
    @After fun close() { controller.pause().stop().destroy() }

    private fun View.descendants(): List<View> {
        val result = mutableListOf(this)
        if (this is ViewGroup) for (i in 0 until childCount) result.addAll(getChildAt(i).descendants())
        return result
    }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun all() = root.descendants()
    private fun find(title: String) = all().firstOrNull { (it as? TextView)?.text?.toString() == title || it.contentDescription == title }
    private fun exists(part: String) = all().filterIsInstance<TextView>().any { it.text.toString().contains(part) }
    private fun tap(title: String) {
        var v = requireNotNull(find(title)) { "No $title in ${all().filterIsInstance<TextView>().map { it.text }}" }
        while (!v.isClickable) v = v.parent as View
        if (v is android.widget.CheckBox) {
            val before = v.isChecked
            v.performClick()
            assertNotEquals(before, v.isChecked)
        } else assertTrue(v.performClick())
        idle()
    }
    private fun type(value: String, index: Int = 0) { all().filterIsInstance<EditText>()[index].setText(value) }

    private fun render(name: String, width: Int = 390, height: Int = 850) {
        idle()
        val w = activity.dp(width)
        val h = activity.dp(height)
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(image))
        val file = File("build/previews/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }

    private fun signal() {
        shadowOf(activity.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        val telephony = activity.getSystemService(TelephonyManager::class.java)!!
        shadowOf(telephony).setServiceState(ServiceState().apply { state = ServiceState.STATE_IN_SERVICE })
        idle()
        assertEquals(Service.AVAILABLE, activity.routes.status().service)
    }
    private fun airplane() {
        Settings.Global.putInt(activity.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        assertEquals(Service.NONE, activity.routes.status().service)
    }
    private fun online() {
        val manager = activity.getSystemService(ConnectivityManager::class.java)!!
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, caps)
        assertTrue(activity.routes.status().online)
    }
    private fun merchant() {
        tap("Pay a merchant")
        type("shop@bank")
        tap("Continue")
        tap("₹100")
        tap("Review transfer")
    }

    @Test fun homeAndDetails() {
        render("home")
        render("small", 320, 660)
        assertFalse(exists("demo"))
        tap("How it works")
        assertTrue(exists("cannot confirm"))
        tap("Go back")
        tap("Pay a person")
        render("person")
        tap("UPI ID")
        type("anita@bank")
        tap("Continue")
        tap("₹500")
        render("amount")
        tap("Review transfer")
        assertTrue(exists("PERSONAL TRANSFER"))
        assertTrue(exists("₹500"))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun receiveAndNfc() {
        tap("Show my QR")
        render("receive")
        type("anita@bank")
        type("Anita", 1)
        type("55.50", 2)
        tap("Create personal QR")
        assertTrue(exists("₹55.50"))
        assertNotNull(find("Your personal UPI QR"))
        tap("Share by NFC")
        assertTrue(exists("NFC shares recipient details only"))
        tap("Go back")
        tap("Done")
        tap("Read by NFC")
        render("nfc")
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun noSignalNeverHandsOff() {
        airplane()
        merchant()
        assertTrue(exists("Transfer blocked"))
        assertNull(find("Start *99*1#"))
        assertNull(find("Choose UPI app"))
        render("blocked")
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun menuAndDialerPlacement() {
        signal()
        merchant()
        render("mobile")
        tap("Use dialer instead")
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("*99*1#", intent.data!!.schemeSpecificPart)
        assertFalse(intent.toString().contains("shop@bank"))
        assertTrue(exists("Status unknown"))
        assertNull(find("Start *99#"))
        tap("Back to home")
        assertNotNull(find("Scan UPI QR"))
    }

    @Test fun sendMoneyShortCodeAndMenuFallback() {
        signal()
        shadowOf(activity.application).grantPermissions(Manifest.permission.CALL_PHONE)
        val telecom = shadowOf(activity.getSystemService(TelecomManager::class.java)!!)
        merchant()
        val old = requireNotNull(find("Start *99*1#"))
        tap("Full menu")
        old.performClick()
        assertTrue(telecom.allOutgoingCalls.isEmpty())
        tap("Start *99#")
        assertEquals("*99#", telecom.onlyOutgoingCall.address.schemeSpecificPart)
        tap("Back to home")
        tap("Use *99#")
        tap("Use dialer instead")
        assertEquals("*99#", shadowOf(activity).nextStartedActivity.data!!.schemeSpecificPart)
        tap("Back to home")
        merchant()
        tap("Start *99*1#")
        assertEquals(listOf("*99#", "*99*1#"), telecom.allOutgoingCalls.map { it.address.schemeSpecificPart })
    }

    @Test fun voicePermissionDoesNotDial() {
        signal()
        tap("UPI 123PAY")
        tap("Registration and other PNB services")
        render("voice")
        tap("Call PNB · 9188 123 123")
        assertNotNull(shadowOf(activity).lastRequestedPermission)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(activity).nextStartedActivity.action)
        shadowOf(activity.application).grantPermissions(Manifest.permission.CALL_PHONE)
        activity.onRequestPermissionsResult(103, arrayOf(Manifest.permission.CALL_PHONE), intArrayOf(PackageManager.PERMISSION_GRANTED))
        val telecom = shadowOf(activity.getSystemService(TelecomManager::class.java)!!)
        assertTrue(telecom.allOutgoingCalls.isEmpty())
        assertNull(shadowOf(activity).nextStartedActivity)
        assertTrue(exists("Tap again"))
        tap("Call PNB · 9188 123 123")
        assertEquals("9188123123", telecom.onlyOutgoingCall.address.schemeSpecificPart)
        assertNull(find("Call PNB · 9188 123 123"))
    }

    @Test fun deniedPermissionLeavesDialer() {
        signal()
        tap("UPI 123PAY")
        tap("Registration and other PNB services")
        tap("Call PNB · 9188 123 123")
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(activity).nextStartedActivity.action)
        activity.onRequestPermissionsResult(103, arrayOf(Manifest.permission.CALL_PHONE), intArrayOf(PackageManager.PERMISSION_DENIED))
        assertTrue(exists("permission is off"))
        tap("Open dialer · 9188 123 123")
        assertEquals("9188123123", shadowOf(activity).nextStartedActivity.data!!.schemeSpecificPart)
    }

    @Test fun explicitUpiAppSelectionOnly() {
        online()
        val packages = shadowOf(activity.packageManager)
        val a = packages.addActivityIfNotPresent(ComponentName("test.bank.app", "test.bank.app.Pay"))
        a.applicationInfo.nonLocalizedLabel = "Test Bank"
        a.exported = true
        a.enabled = true
        packages.addResolveInfoForIntent(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")),
            ResolveInfo().apply { activityInfo = a; isDefault = true })
        merchant()
        tap("Choose UPI app")
        assertNull(shadowOf(activity).nextStartedActivity)
        tap("Cancel")
        assertNull(shadowOf(activity).nextStartedActivity)
        tap("Choose UPI app")
        tap("Test Bank")
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals("test.bank.app", intent.`package`)
        assertEquals("upi://pay?pa=shop%40bank&cu=INR&am=100.00", intent.dataString)
        assertTrue(exists("Status unknown"))
        assertNull(find("Choose UPI app"))
    }

    @Test fun onlineMerchantAndLossOfSignal() {
        signal()
        online()
        merchant()
        render("merchant")
        assertNotNull(find("Choose UPI app"))
        assertNull(find("123PAY"))
        tap("*99#")
        airplane()
        tap("Start *99*1#")
        assertTrue(exists("Your connection changed"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test fun amountFromCameraCannotBeReplaced() {
        signal()
        tap("Scan UPI QR")
        val scanner = shadowOf(activity).nextStartedActivityForResult
        assertEquals(ScanActivity::class.java.name, scanner.intent.component!!.className)
        shadowOf(activity).receiveResult(scanner.intent, Activity.RESULT_OK,
            Intent().putExtra("qr", "upi://pay?pa=shop@bank&am=12.90&mc=5812"))
        idle()
        assertTrue(exists("locked"))
        assertTrue(all().none { it is EditText })
        assertTrue(exists("₹12.90"))
        assertTrue(exists("MERCHANT TRANSFER"))
        assertNotNull(find("Start *99*1#"))
        assertNull(find("123PAY"))
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertEquals(ScanActivity::class.java.name, shadowOf(activity).nextStartedActivity.component!!.className)
        assertNull(shadowOf(activity).nextStartedActivity)
        render("merchant-fixed", 320, 660)
        tap("Use dialer instead")
        assertEquals("*99*1#", shadowOf(activity).nextStartedActivity.data!!.schemeSpecificPart)
        assertTrue(exists("₹12.90"))
    }

    private val clipboard get() = activity.getSystemService(ClipboardManager::class.java)!!
    private fun copied() = clipboard.primaryClip?.getItemAt(0)?.text?.toString()

    @Test fun clipboardIsExplicitAndFieldSpecific() {
        signal()
        merchant()
        assertNull(copied())
        tap("Copy UPI ID when starting")
        assertNull(copied())
        tap("Start *99*1#")
        assertNull(copied())
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(activity).nextStartedActivity.action)
        activity.onRequestPermissionsResult(103, arrayOf(Manifest.permission.CALL_PHONE), intArrayOf(PackageManager.PERMISSION_DENIED))
        assertNull(copied())
        tap("Use dialer instead")
        assertEquals("shop@bank", copied())
        assertTrue(clipboard.primaryClipDescription!!.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        assertEquals("*99*1#", shadowOf(activity).nextStartedActivity.data!!.schemeSpecificPart)
        tap("Copy amount")
        assertEquals("100", copied())
        tap("Copy UPI ID")
        assertEquals("shop@bank", copied())
    }

    @Test fun lostSignalOrChangedRouteNeverCopies() {
        signal()
        online()
        merchant()
        tap("*99#")
        tap("Copy UPI ID when starting")
        tap("UPI app")
        tap("*99#")
        assertFalse((find("Copy UPI ID when starting") as android.widget.CheckBox).isChecked)
        tap("Copy UPI ID when starting")
        airplane()
        tap("Use dialer instead")
        assertNull(copied())
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun voiceTransferUsesOnlyPnbNumberEvenOnline() {
        signal()
        online()
        tap("UPI 123PAY")
        type("+91 90000 00001")
        type("123.40", 1)
        render("voice-form")
        tap("Review transfer")
        assertNotNull(find("9000000001"))
        assertNotNull(find("₹123.40"))
        assertNull(find("Choose UPI app"))
        assertNull(find("Start *99*1#"))
        assertNull(shadowOf(activity).nextStartedActivity)
        render("voice-review")
        tap("Open dialer · 9188 123 123")
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("tel:9188123123", intent.dataString)
        assertNull(copied())
        assertTrue(exists("Status unknown"))
        assertNotNull(find("9000000001"))
    }

    @Test fun mobileNumberWorksForBothChannels() {
        signal()
        tap("Pay a person")
        type("9000000001")
        tap("₹500")
        tap("Review transfer")
        assertNotNull(find("₹500"))
        assertNotNull(find("Start *99*1#"))
        tap("Copy mobile number when starting")
        tap("123PAY")
        assertNull(find("Start *99*1#"))
        tap("Open dialer · 9188 123 123")
        assertNull(copied())
        assertEquals("tel:9188123123", shadowOf(activity).nextStartedActivity.dataString)
    }

    @Test fun voiceShortcutRequiresServiceEvenOnline() {
        airplane()
        online()
        tap("UPI 123PAY")
        type("9000000001")
        tap("₹50")
        tap("Review transfer")
        assertTrue(exists("needs mobile coverage"))
        assertNull(find("Choose UPI app"))
        assertNull(find("Call PNB · 9188 123 123"))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun pickOneNumberChecksAndNormalisesWithoutDialling() {
        signal()
        tap("UPI 123PAY")
        tap("Pick a mobile number")
        val picker = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_PICK, shadowOf(activity).nextStartedActivity.action)
        assertEquals(Intent.ACTION_PICK, picker.intent.action)
        assertEquals(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE, picker.intent.type)
        val uri = Uri.parse("content://com.android.contacts/data/9")
        shadowOf(activity.contentResolver).setCursor(uri, object : org.robolectric.fakes.BaseCursor() {
            override fun close() = Unit
            override fun moveToFirst() = true
            override fun isLast() = true
            override fun getColumnIndexOrThrow(name: String) = if (name == "data1") 0 else error(name)
            override fun getString(index: Int) = "(+91) 90000-00001"
        })
        shadowOf(activity).receiveResult(picker.intent, Activity.RESULT_OK, Intent().setData(uri))
        awaitUi { find("9000000001") != null }
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(shadowOf(activity).lastRequestedPermission)
        tap("₹100")
        tap("Review transfer")
        assertNotNull(find("9000000001"))
        assertNotNull(find("Call PNB · 9188 123 123"))
    }

    @Test fun pickerCancelAndUntrustedResultLeaveNumberUnchanged() {
        tap("Pay a person")
        type("9000000001")
        tap("Pick a mobile number")
        val first = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_PICK, shadowOf(activity).nextStartedActivity.action)
        shadowOf(activity).receiveResult(first.intent, Activity.RESULT_CANCELED, null)
        assertNotNull(find("9000000001"))
        tap("Pick a mobile number")
        val next = shadowOf(activity).nextStartedActivityForResult
        assertEquals(Intent.ACTION_PICK, shadowOf(activity).nextStartedActivity.action)
        shadowOf(activity).receiveResult(next.intent, Activity.RESULT_OK, Intent().setData(Uri.parse("tel:*99%23")))
        awaitUi { org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()?.isShowing == true }
        assertNotNull(find("9000000001"))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    private fun awaitUi(done: () -> Boolean) {
        val deadline = System.nanoTime() + 3_000_000_000L
        while (!done() && System.nanoTime() < deadline) {
            Thread.sleep(10)
            idle()
        }
        assertTrue(done())
    }

    @Test fun historyIsSeparateAndBackCannotReplay() {
        signal()
        shadowOf(activity.application).grantPermissions(Manifest.permission.CALL_PHONE)
        val telecom = shadowOf(activity.getSystemService(TelecomManager::class.java)!!)
        merchant()
        val stale = requireNotNull(find("Start *99*1#"))
        tap("Start *99*1#")
        stale.performClick()
        controller.pause().stop().restart().start().resume().visible().windowFocusChanged(true)
        idle()
        signal()
        assertEquals(1, telecom.allOutgoingCalls.size)
        assertTrue(exists("Status unknown"))
        assertNull(find("Start *99*1#"))
        render("history")
        val history = requireNotNull(find("Bank history · *99*6#"))
        tap("Bank history · *99*6#")
        history.performClick()
        assertEquals(listOf("*99*1#", "*99*6#"), telecom.allOutgoingCalls.map { it.address.schemeSpecificPart })
        assertTrue(exists("Status unknown"))
        assertNull(find("Bank history · *99*6#"))
        tap("Go back")
        assertNotNull(find("Scan UPI QR"))
        assertNull(find("Review transfer"))
        stale.performClick()
        assertEquals(2, telecom.allOutgoingCalls.size)
    }

    @Test fun voiceHandoffHistoryAlsoSupportsDialerWithoutPermission() {
        signal()
        tap("UPI 123PAY")
        type("9000000001")
        tap("₹100")
        tap("Review transfer")
        tap("Open dialer · 9188 123 123")
        assertEquals("tel:9188123123", shadowOf(activity).nextStartedActivity.dataString)
        tap("Dial history · *99*6#")
        val history = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, history.action)
        assertEquals("*99*6#", history.data!!.schemeSpecificPart)
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertTrue(exists("Status unknown"))
    }

    @Test fun historyChecksSignalAtTapTime() {
        signal()
        merchant()
        tap("Use dialer instead")
        assertEquals("*99*1#", shadowOf(activity).nextStartedActivity.data!!.schemeSpecificPart)
        airplane()
        tap("Dial history · *99*6#")
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(find("Dial history · *99*6#"))
        assertTrue(exists("Status unknown"))
    }

    private fun internetChange(available: Boolean) {
        val manager = activity.getSystemService(ConnectivityManager::class.java)!!
        val active = requireNotNull(manager.activeNetwork)
        val watcher = shadowOf(manager).networkCallbacks.single()
        val capabilities = ShadowNetworkCapabilities.newInstance()
        if (available) {
            shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        shadowOf(manager).setNetworkCapabilities(active, capabilities)
        watcher.onCapabilitiesChanged(active, capabilities)
        idle()
    }

    @Test fun canTurnDataOffOnReviewWithoutManualRefresh() {
        signal()
        online()
        merchant()
        assertNotNull(find("Choose UPI app"))
        internetChange(false)
        assertNotNull(find("Start *99*1#"))
        assertNull(find("Choose UPI app"))
        tap("Full menu")
        internetChange(true)
        assertNotNull(find("Start *99#"))
        assertNotNull(find("UPI app"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(shadowOf(activity).lastRequestedPermission)
        assertTrue(shadowOf(activity.getSystemService(TelecomManager::class.java)!!).allOutgoingCalls.isEmpty())
    }

    @Test fun lastVoiceSelectionOnlyForMobileNumbersInThisSession() {
        signal()
        tap("Pay a person")
        type("9000000001")
        tap("₹100")
        tap("Review transfer")
        tap("123PAY")
        tap("Open dialer · 9188 123 123")
        assertEquals("tel:9188123123", shadowOf(activity).nextStartedActivity.dataString)
        tap("Back to home")
        tap("Pay a person")
        assertFalse(exists("9000000001"))
        type("9000000002")
        tap("₹500")
        tap("Review transfer")
        assertNotNull(find("Call PNB · 9188 123 123"))
        tap("Go back")
        tap("Go back")
        merchant()
        assertNotNull(find("Start *99*1#"))
        assertNull(find("123PAY"))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test fun fixedUnclassifiedQrStillAsksForRecipientKind() {
        signal()
        tap("Scan UPI QR")
        val scanner = shadowOf(activity).nextStartedActivityForResult
        shadowOf(activity).receiveResult(scanner.intent, Activity.RESULT_OK,
            Intent().putExtra("qr", "upi://pay?pa=shop@bank&am=12.90"))
        idle()
        assertTrue(exists("Who are you paying?"))
        assertNull(find("Start *99*1#"))
        tap("Merchant")
        tap("Review transfer")
        assertTrue(exists("₹12.90"))
        assertNotNull(find("Start *99*1#"))
        assertNull(find("123PAY"))
    }

    @Test fun homeShowsLiveStatusAndBothMobileShortcutsOnSmallPhone() {
        signal()
        assertNotNull(find("MOBILE SIGNAL ONLY"))
        render("home-mobile", 320, 660)
        for (title in listOf("Use *99#", "UPI 123PAY")) {
            val button = requireNotNull(find(title))
            val position = IntArray(2)
            button.getLocationInWindow(position)
            assertTrue(position[1] + button.height <= activity.dp(660))
        }
        internetChange(true)
        assertNotNull(find("INTERNET AVAILABLE"))
        assertNull(shadowOf(activity).nextStartedActivity)
        assertNull(shadowOf(activity).lastRequestedPermission)
    }

    @Test fun paymentAppHasNoAccessToOtherAppsScreensOrMessages() {
        val pm = activity.packageManager
        val info = pm.getPackageInfo(activity.packageName, PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES)
        val allowed = setOf(Manifest.permission.CAMERA, Manifest.permission.CALL_PHONE,
            Manifest.permission.NFC, Manifest.permission.ACCESS_NETWORK_STATE)
        assertEquals(allowed, info.requestedPermissions.orEmpty().toSet())
        assertEquals(listOf(AddressService::class.java.name), info.services.orEmpty().map { it.name })
        assertEquals(Manifest.permission.BIND_NFC_SERVICE, info.services!!.single().permission)
        signal()
        merchant()
        assertNull(find("Set up USSD prefill"))
        assertTrue(exists("3 · UPI ID"))
        assertNotNull(find("Start *99*1#"))
        assertNotNull(find("Use dialer instead"))
        assertNull(shadowOf(activity).nextStartedActivity)
    }
}
