package in.offlineguide.signalpay;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeView;
import com.journeyapps.barcodescanner.CameraPreview;
import com.journeyapps.barcodescanner.DefaultDecoderFactory;
import com.journeyapps.barcodescanner.ViewfinderView;
import java.util.Collections;

public final class ScanActivity extends Activity {
    static final int ERROR = RESULT_FIRST_USER;
    private BarcodeView scanner;
    private boolean torch;
    private boolean started;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE |
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xff073f39);
        layout.setFitsSystemWindows(true);

        TextView prompt = new TextView(this);
        prompt.setText("Centre one UPI QR code in the frame");
        prompt.setGravity(Gravity.CENTER);
        prompt.setTextSize(18);
        prompt.setTextColor(Color.WHITE);
        int space = (int) (20 * getResources().getDisplayMetrics().density);
        prompt.setPadding(space, space, space, space);
        layout.addView(prompt);

        FrameLayout preview = new FrameLayout(this);
        scanner = new BarcodeView(this);
        scanner.setDecoderFactory(new DefaultDecoderFactory(
                Collections.singleton(BarcodeFormat.QR_CODE), null, null, 2));
        scanner.addStateListener(new CameraPreview.StateListener() {
            public void previewSized() {}
            public void previewStarted() {}
            public void previewStopped() {}
            public void cameraClosed() {}
            public void cameraError(Exception error) { unavailable(); }
        });
        scanner.decodeSingle(result -> {
            setResult(RESULT_OK, new Intent().putExtra("qr", result.getText()));
            finish();
        });
        ViewfinderView frame = new ViewfinderView(this, null);
        frame.setCameraPreview(scanner);
        frame.setLaserVisibility(false);
        frame.setMaskColor(0xaa042823);
        preview.addView(scanner);
        preview.addView(frame);
        layout.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(space, space, space, space);
        Button cancel = button("Cancel");
        cancel.setOnClickListener(v -> finish());
        controls.addView(cancel);
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            Button flash = button("Torch on");
            flash.setOnClickListener(v -> {
                torch = !torch;
                scanner.setTorch(torch);
                flash.setText(torch ? "Torch off" : "Torch on");
            });
            controls.addView(flash);
        }
        layout.addView(controls);
        setContentView(layout);
        if (!allowed()) requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
    }

    private Button button(String label) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setTextColor(0xffd3f879);
        b.setTextSize(16);
        b.setAllCaps(false);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private boolean allowed() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void unavailable() {
        setResult(ERROR);
        finish();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (!allowed()) unavailable();
        else startPreview();
    }

    private void startPreview() {
        if (!started && allowed() && !isFinishing()) {
            started = true;
            scanner.resume();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        startPreview();
    }

    @Override protected void onPause() {
        if (started) scanner.pause();
        started = false;
        super.onPause();
    }
}
