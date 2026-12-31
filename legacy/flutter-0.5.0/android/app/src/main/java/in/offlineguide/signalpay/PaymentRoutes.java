package in.offlineguide.signalpay;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.provider.Settings;
import android.telephony.PhoneStateListener;
import android.telephony.ServiceState;
import android.telephony.TelephonyManager;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;

/** Local device hints and explicit handoff only. There is no account access. */
@SuppressWarnings("deprecation") // One service-state listener works across API 24+.
final class PaymentRoutes {
    private final Activity activity;
    private final MethodChannel channel;
    private final TelephonyManager phone;
    private PhoneStateListener listener;
    private String service = "unknown";

    PaymentRoutes(Activity activity, BinaryMessenger messenger) {
        this.activity = activity;
        phone = activity.getSystemService(TelephonyManager.class);
        channel = new MethodChannel(messenger, "signalpay/routes");
        channel.setMethodCallHandler(this::handle);
    }

    void start() {
        if (phone == null || listener != null) return;
        try {
            listener = new PhoneStateListener() {
                @Override public void onServiceStateChanged(ServiceState state) {
                    if (listener != this) return;
                    service = state == null ? "unknown" :
                            state.getState() == ServiceState.STATE_IN_SERVICE ? "available" : "none";
                }
            };
            phone.listen(listener, PhoneStateListener.LISTEN_SERVICE_STATE);
        } catch (RuntimeException restricted) {
            listener = null;
            service = "unknown";
        }
    }

    void stop() {
        PhoneStateListener old = listener;
        listener = null;
        service = "unknown";
        if (old != null) {
            try {
                phone.listen(old, PhoneStateListener.LISTEN_NONE);
            } catch (RuntimeException ignored) {
                // The old listener ignores callbacks once the activity pauses.
            }
        }
    }

    void dispose() {
        stop();
        channel.setMethodCallHandler(null);
    }

    private String mobile() {
        if (phone == null || !activity.getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return "none";
        if (Settings.Global.getInt(activity.getContentResolver(),
                Settings.Global.AIRPLANE_MODE_ON, 0) == 1) return "none";
        return service;
    }

    boolean noMobileService() {
        return "none".equals(mobile());
    }

    private boolean online() {
        ConnectivityManager manager = activity.getSystemService(ConnectivityManager.class);
        if (manager == null) return false;
        NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private static Intent view(Uri uri) {
        return new Intent(Intent.ACTION_VIEW, uri);
    }

    // Discovery only uses the scheme and host. No recipient data is sent to other apps.
    private Map<String, String> apps(boolean manual) {
        PackageManager pm = activity.getPackageManager();
        Map<String, String> apps = new TreeMap<>();
        for (ResolveInfo info : pm.queryIntentActivities(view(Uri.parse("upi://pay")),
                PackageManager.MATCH_DEFAULT_ONLY)) {
            if (info.activityInfo == null || !info.activityInfo.exported) continue;
            String pkg = info.activityInfo.packageName;
            if (manual && pm.getLaunchIntentForPackage(pkg) == null) continue;
            apps.put(pkg, info.activityInfo.applicationInfo.loadLabel(pm).toString());
        }
        return apps;
    }

    private void handle(MethodCall call, MethodChannel.Result result) {
        try {
            if (call.method.equals("status")) {
                Map<String, Object> status = new HashMap<>();
                status.put("online", online());
                status.put("service", mobile());
                result.success(status);
                return;
            }
            if (!call.method.equals("apps") && !call.method.equals("open")) {
                result.notImplemented();
                return;
            }
            if (!online()) {
                result.error("offline", "Internet is unavailable.", null);
                return;
            }
            boolean manual = Boolean.TRUE.equals(call.argument("manual"));
            Map<String, String> handlers = apps(manual);
            if (call.method.equals("apps")) {
                result.success(handlers);
                return;
            }
            String pkg = call.argument("package");
            if (!activity.hasWindowFocus() || pkg == null || !handlers.containsKey(pkg)) {
                result.error("unavailable", "App unavailable.", null);
                return;
            }
            Intent target;
            if (manual) {
                // A mobile number alone cannot be turned into a verified UPI ID.
                target = activity.getPackageManager().getLaunchIntentForPackage(pkg);
            } else {
                Map<String, String> fields = UpiRequest.fields(call.argument("id"),
                        call.argument("paise"), call.argument("label"), call.argument("category"));
                Uri.Builder uri = new Uri.Builder().scheme("upi").authority("pay");
                for (Map.Entry<String, String> field : fields.entrySet()) {
                    uri.appendQueryParameter(field.getKey(), field.getValue());
                }
                target = view(uri.build()).setPackage(pkg);
            }
            if (target == null) {
                result.error("unavailable", "App unavailable.", null);
                return;
            }
            activity.startActivity(target);
            result.success(null); // Dispatched only. No app response can prove payment.
        } catch (RuntimeException unavailable) {
            result.error("unavailable", "This action is unavailable on this device.", null);
        }
    }
}
