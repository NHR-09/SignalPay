package in.offlineguide.signalpay;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.nfc.NdefMessage;
import android.nfc.NdefRecord;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.IsoDep;
import android.nfc.tech.Ndef;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;

final class NfcSession {
    private final Activity activity;
    private final MethodChannel channel;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish(null, "Tap timed out. Bring the devices closer and try again.");
    private NfcAdapter adapter;
    private MethodChannel.Result pending;
    private boolean reading;

    NfcSession(Activity activity, BinaryMessenger messenger) {
        this.activity = activity;
        channel = new MethodChannel(messenger, "signalpay/nfc");
        channel.setMethodCallHandler(this::handle);
    }

    private void handle(MethodCall call, MethodChannel.Result reply) {
        if ("stop".equals(call.method)) {
            stop();
            reply.success(null);
            return;
        }
        if (pending != null) {
            reply.error("busy", "Finish the current NFC action first.", null);
            return;
        }
        pending = reply;
        try {
            adapter = NfcAdapter.getDefaultAdapter(activity);
            PackageManager pm = activity.getPackageManager();
            boolean hce = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION);
            if ("status".equals(call.method)) {
                Map<String, Boolean> status = new HashMap<>();
                status.put("available", adapter != null);
                status.put("enabled", adapter != null && adapter.isEnabled());
                status.put("share", hce);
                pending = null;
                reply.success(status);
                return;
            }
            if (adapter == null || !adapter.isEnabled() || !activity.hasWindowFocus()) {
                finish(null, "NFC unavailable. Check your settings or use a QR code.");
                return;
            }
            if ("share".equals(call.method)) {
                if (!hce || !(call.arguments instanceof String)) {
                    finish(null, "NFC sharing unavailable. Show the QR instead.");
                    return;
                }
                AddressExchange offer = new AddressExchange((String) call.arguments, SystemClock.elapsedRealtime());
                AddressService.arm(offer, () -> finish("shared", null));
            } else if ("phone".equals(call.method) || "tag".equals(call.method)) {
                boolean phone = "phone".equals(call.method);
                int flags = phone ? NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
                        : NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_NFC_B |
                          NfcAdapter.FLAG_READER_NFC_F | NfcAdapter.FLAG_READER_NFC_V;
                reading = true;
                adapter.enableReaderMode(activity, tag -> read(tag, phone, reply), flags, null);
            } else {
                pending = null;
                reply.notImplemented();
                return;
            }
            main.postDelayed(timeout, 30000);
        } catch (IllegalArgumentException invalid) {
            finish(null, "Unable to share these details by NFC. Use the QR instead.");
        } catch (RuntimeException unavailable) {
            finish(null, "NFC unavailable. Try scanning the QR instead.");
        }
    }

    private void read(Tag tag, boolean phone, MethodChannel.Result request) {
        // Android invokes ReaderCallback on a binder thread. Never launch a tag URI.
        try {
            String data = phone ? fromPhone(tag) : fromTag(tag);
            main.post(() -> { if (pending == request) finish(data, null); });
        } catch (IOException | RuntimeException failed) {
            main.post(() -> {
                if (pending == request) finish(null, phone
                    ? "No SignalPay address found. Ask the other person to start sharing."
                    : "Use a tag with one standard UPI link, or scan the QR.");
            });
        }
    }

    private static String fromPhone(Tag tag) throws IOException {
        try (IsoDep card = IsoDep.get(tag)) {
            if (card == null) throw new IOException();
            card.connect();
            card.setTimeout(1800);
            return AddressExchange.parse(card.transceive(AddressExchange.SELECT));
        }
    }

    private static String fromTag(Tag tag) throws IOException {
        Ndef ndef = Ndef.get(tag);
        NdefMessage message = ndef == null ? null : ndef.getCachedNdefMessage();
        if (message == null || message.getRecords().length != 1) throw new IOException();
        NdefRecord record = message.getRecords()[0];
        if (record.getTnf() != NdefRecord.TNF_WELL_KNOWN ||
                !java.util.Arrays.equals(record.getType(), NdefRecord.RTD_URI)) throw new IOException();
        Uri uri = record.toUri();
        if (uri == null || !"upi".equalsIgnoreCase(uri.getScheme())) throw new IOException();
        return uri.toString();
    }

    private void finish(String value, String error) {
        MethodChannel.Result result = pending;
        if (result == null) return;
        pending = null;
        main.removeCallbacks(timeout);
        AddressService.clear();
        if (reading) {
            reading = false;
            try { adapter.disableReaderMode(activity); }
            catch (RuntimeException ignored) { /* NFC was switched off during the tap. */ }
        }
        if (error == null) result.success(value);
        else result.error("nfc", error, null);
    }

    void stop() { finish(null, null); }
    void dispose() {
        stop();
        channel.setMethodCallHandler(null);
    }
}
