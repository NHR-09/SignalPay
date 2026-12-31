@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION") // Single foreground listener across Android 7+.
package `in`.offlineguide.signalpay

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.TelephonyManager

// A single, explicit field only. Mark the system preview sensitive and never read the clipboard.
internal fun Activity.copyForBank(value: String) {
    val clip = ClipData.newPlainText("Payment detail", value)
    clip.description.extras = PersistableBundle().apply {
        // ClipDescription.EXTRA_IS_SENSITIVE was named in API 33. The extras work from API 24.
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
    checkNotNull(getSystemService(ClipboardManager::class.java)).setPrimaryClip(clip)
}

data class HandlerApp(val pkg: String, val name: String)

@Suppress("DEPRECATION")
class PaymentRoutes(private val activity: Activity, private val changed: () -> Unit) {
    private val network = activity.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var networkObserver: ConnectivityManager.NetworkCallback? = null
    private var lastOnline = false

    // Only the channel is kept in memory, with no recipient, amount or history.
    var lastMobileChannel: Route? = null
        private set

    fun rememberMobileChannel(route: Route) {
        if (route == Route.MENU || route == Route.VOICE) lastMobileChannel = route
    }

    private val phone = activity.getSystemService(TelephonyManager::class.java)
    private var listener: PhoneStateListener? = null
    private var service = Service.UNKNOWN

    private fun watchInternet() {
        val manager = network ?: return
        if (networkObserver != null) return
        val observer = object : ConnectivityManager.NetworkCallback() {
            private fun refresh() {
                main.post {
                    if (networkObserver !== this) return@post
                    val before = lastOnline
                    if (status().online != before) changed()
                }
            }
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refresh()
        }
        lastOnline = status().online
        networkObserver = observer
        try { manager.registerDefaultNetworkCallback(observer) }
        catch (_: RuntimeException) { networkObserver = null } // Manual refresh and final recheck remain.
    }

    fun start() {
        watchInternet()
        val manager = phone ?: return
        if (listener != null) return
        try {
            val observer = object : PhoneStateListener() {
                override fun onServiceStateChanged(state: ServiceState?) {
                    if (listener !== this) return
                    val next = when (state?.state) {
                        null -> Service.UNKNOWN
                        ServiceState.STATE_IN_SERVICE -> Service.AVAILABLE
                        else -> Service.NONE
                    }
                    if (service != next) {
                        service = next
                        changed()
                    }
                }
            }
            listener = observer
            manager.listen(observer, PhoneStateListener.LISTEN_SERVICE_STATE)
        } catch (_: RuntimeException) {
            listener = null
            service = Service.UNKNOWN
        }
    }

    fun stop() {
        val current = networkObserver
        networkObserver = null
        if (current != null) runCatching { network?.unregisterNetworkCallback(current) }
        val observer = listener
        listener = null
        service = Service.UNKNOWN
        if (observer != null) runCatching { phone?.listen(observer, PhoneStateListener.LISTEN_NONE) }
    }

    fun status(): Connection {
        val online = runCatching {
            val caps = network?.getNetworkCapabilities(network.activeNetwork)
            caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
        val cellular = runCatching {
            if (phone == null || !activity.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) ||
                Settings.Global.getInt(activity.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            ) Service.NONE else service
        }.getOrDefault(Service.UNKNOWN)
        lastOnline = online
        return Connection(online, cellular)
    }

    private fun view(uri: String) = Intent(Intent.ACTION_VIEW, Uri.parse(uri))

    fun apps(manual: Boolean): List<HandlerApp> {
        val pm = activity.packageManager
        return pm.queryIntentActivities(view("upi://pay"), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { info ->
                val a = info.activityInfo ?: return@mapNotNull null
                val pkg = a.packageName
                if (!a.exported || !a.enabled || (manual && pm.getLaunchIntentForPackage(pkg) == null)) return@mapNotNull null
                val label = a.applicationInfo.loadLabel(pm).toString()
                    .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.take(60)
                HandlerApp(pkg, label.ifBlank { pkg })
            }.distinctBy { it.pkg }.sortedBy { it.name }
    }

    fun open(transfer: Transfer, app: HandlerApp) {
        check(activity.hasWindowFocus() && status().online)
        val manual = transfer.payee.mobile
        check(app in apps(manual))
        val target = if (manual) {
            checkNotNull(activity.packageManager.getLaunchIntentForPackage(app.pkg))
        } else view(PaymentCore.payment(transfer)).setPackage(app.pkg)
        activity.startActivity(target)
    }

    fun bank(service: BankService, direct: Boolean) {
        check(activity.hasWindowFocus() && status().service != Service.NONE)
        val uri = Uri.fromParts("tel", service.number, null)
        if (direct) {
            check(activity.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)
            val telecom = activity.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            telecom.placeCall(uri, Bundle())
        } else activity.startActivity(Intent(Intent.ACTION_DIAL, uri))
    }
}
