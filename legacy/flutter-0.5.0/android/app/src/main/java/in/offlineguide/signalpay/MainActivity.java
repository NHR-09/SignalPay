package in.offlineguide.signalpay;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.view.WindowManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.flutter.embedding.android.FlutterActivity;
import io.flutter.embedding.engine.FlutterEngine;
import io.flutter.plugin.common.MethodChannel;

public final class MainActivity extends FlutterActivity {
    private static final int SCAN = 101, IMAGE = 102, PHONE_PERMISSION = 103;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private MethodChannel.Result pending;
    private NfcSession nfc;
    private PaymentRoutes routes;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    @Override public void configureFlutterEngine(FlutterEngine engine) {
        super.configureFlutterEngine(engine);
        nfc = new NfcSession(this, engine.getDartExecutor().getBinaryMessenger());
        routes = new PaymentRoutes(this, engine.getDartExecutor().getBinaryMessenger());
        new MethodChannel(engine.getDartExecutor().getBinaryMessenger(), "signalpay/phone")
                .setMethodCallHandler((call, result) -> {
                    if (pending != null) {
                        result.error("busy", "Finish the previous action first.", null);
                        return;
                    }
                    try {
                        switch (call.method) {
                            case "menu":
                            case "voice":
                            case "startMenu":
                            case "startVoice":
                                BankService service = BankService.forRequest(call.method, call.arguments);
                                if (!hasWindowFocus() || routes.noMobileService()) {
                                    result.error("signal", "Check your mobile signal and return to the app.", null);
                                    return;
                                }
                                Uri destination = Uri.fromParts("tel", service.number, null);
                                if (call.method.equals("menu") || call.method.equals("voice")) {
                                    startActivity(new Intent(Intent.ACTION_DIAL, destination));
                                    result.success(null);
                                    return;
                                }
                                // Permission approval alone must never trigger an outgoing call.
                                if (checkSelfPermission(Manifest.permission.CALL_PHONE)
                                        != PackageManager.PERMISSION_GRANTED) {
                                    pending = result;
                                    requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, PHONE_PERMISSION);
                                    return;
                                }
                                TelecomManager telecom = getSystemService(TelecomManager.class);
                                if (telecom == null) {
                                    result.error("unavailable", "Phone service unavailable.", null);
                                    return;
                                }
                                telecom.placeCall(destination, new Bundle());
                                // Android acknowledges dispatch only. The bank outcome is unknown.
                                result.success("requested");
                                break;
                            case "encodeQr":
                                String payload = call.arguments instanceof String ? (String) call.arguments : null;
                                if (payload == null || payload.length() > 1024 || !payload.startsWith("upi://pay?pa=")) {
                                    result.error("invalid", "Check your UPI ID.", null);
                                    return;
                                }
                                try {
                                    result.success(PersonalQr.encode(payload));
                                } catch (com.google.zxing.WriterException invalid) {
                                    result.error("invalid", "Could not generate the QR.", null);
                                }
                                break;
                            case "scan":
                                pending = result;
                                startActivityForResult(new Intent(this, ScanActivity.class), SCAN);
                                break;
                            case "image":
                                pending = result;
                                Intent image = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                                        .putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                                startActivityForResult(image, IMAGE);
                                break;
                            default:
                                result.notImplemented();
                        }
                    } catch (ActivityNotFoundException | SecurityException | UnsupportedOperationException
                             | IllegalStateException | IllegalArgumentException unavailable) {
                        pending = null;
                        result.error("unavailable", "This phone cannot open that action.", null);
                    }
                });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode != PHONE_PERMISSION || pending == null) return;
        boolean allowed = grants.length == 1 && grants[0] == PackageManager.PERMISSION_GRANTED;
        finishRead(allowed ? "granted" : "denied", null);
    }

    @Override protected void onActivityResult(int request, int code, Intent data) {
        super.onActivityResult(request, code, data);
        if (pending == null || (request != IMAGE && request != SCAN)) return;
        if (request == SCAN && code == ScanActivity.ERROR) {
            finishRead(null, "Camera unavailable. Allow camera access in Settings or choose a QR image.");
        } else if (code != RESULT_OK || data == null) {
            finishRead(null, null);
        } else if (request == SCAN) {
            finishRead(data.getStringExtra("qr"), null);
        } else {
            Uri uri = data.getData();
            if (uri == null || !"content".equals(uri.getScheme())) {
                finishRead(null, "Choose a local QR image.");
                return;
            }
            decoder.execute(() -> {
                try {
                    String qr = readImage(uri);
                    runOnUiThread(() -> finishRead(qr, null));
                } catch (IOException | RuntimeException unreadable) {
                    runOnUiThread(() -> finishRead(null, "Choose a clear image with one UPI QR code."));
                }
            });
        }
    }

    private String readImage(Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth < 1 || options.outHeight < 1 ||
                Math.max(options.outWidth, options.outHeight) > 32768) throw new IOException();
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1800) {
            options.inSampleSize *= 2;
        }
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap == null) throw new IOException();
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
            bitmap.recycle();
            return QrDecoder.decode(w, h, pixels);
        }
    }

    private void finishRead(String qr, String message) {
        MethodChannel.Result result = pending;
        pending = null;
        if (result == null) return;
        if (message != null) result.error("scan", message, null);
        else result.success(qr);
    }

    @Override protected void onResume() {
        super.onResume();
        if (routes != null) routes.start();
    }

    @Override protected void onPause() {
        if (routes != null) routes.stop();
        if (nfc != null) nfc.stop();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (routes != null) routes.dispose();
        if (nfc != null) nfc.dispose();
        pending = null;
        decoder.shutdownNow();
        super.onDestroy();
    }
}
