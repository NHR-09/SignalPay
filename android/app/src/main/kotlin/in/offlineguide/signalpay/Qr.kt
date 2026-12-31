package `in`.offlineguide.signalpay

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.ViewfinderView
import java.io.IOException

object Qr {
    fun encode(payload: String): BitMatrix = QRCodeWriter().encode(
        payload, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
    )

    fun read(resolver: ContentResolver, uri: Uri): String {
        if (uri.scheme != "content") throw IOException()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (options.outWidth !in 1..32768 || options.outHeight !in 1..32768) throw IOException()
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) > options.inSampleSize * 1800) {
            options.inSampleSize *= 2
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException()
        val width = bitmap.width
        val height = bitmap.height
        // Keep one ARGB row and one byte per pixel instead of a second full ARGB bitmap.
        val gray = try {
            luminance(width, height) { row, y -> bitmap.getPixels(row, 0, width, 0, y, width, 1) }
        } finally { bitmap.recycle() }
        return decode(width, height, gray)
    }

    fun luminance(w: Int, h: Int, read: (IntArray, Int) -> Unit): ByteArray {
        if (w !in 1..1800 || h !in 1..1800) throw IOException()
        val result = ByteArray(w * h)
        val row = IntArray(w)
        for (y in 0 until h) {
            read(row, y)
            for (x in row.indices) {
                val c = row[x]
                val r = c ushr 16 and 255
                val g = c ushr 8 and 255
                val b = c and 255
                result[y * w + x] = ((r + g * 2 + b) ushr 2).toByte()
            }
        }
        return result
    }

    fun decode(w: Int, h: Int, pixels: ByteArray): String {
        val source = PlanarYUVLuminanceSource(pixels, w, h, 0, 0, w, h, false)
        for (candidate in listOf(source, source.invert())) {
            try {
                val results = QRCodeMultiReader().decodeMultiple(BinaryBitmap(HybridBinarizer(candidate)),
                    mapOf(DecodeHintType.TRY_HARDER to true))
                if (results.size > 1) throw IOException()
                if (results.size == 1) return results.single().text
            } catch (_: NotFoundException) { /* Retry inverted codes. */ }
        }
        throw IOException()
    }
}

class ScanActivity : Activity() {
    private lateinit var scanner: BarcodeView
    private var started = false
    private var torch = false
    private fun allowed() = checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    private fun unavailable() {
        setResult(RESULT_FIRST_USER)
        finish()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(FOREST)
            fitsSystemWindows = true
        }
        val gap = dp(20)
        layout.addView(TextView(this).apply {
            setText(R.string.scan_prompt)
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(gap, gap, gap, gap)
        }, -1, -2)
        scanner = BarcodeView(this).apply {
            decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE), null, null, 2)
            addStateListener(object : CameraPreview.StateListener {
                override fun previewSized() = Unit
                override fun previewStarted() = Unit
                override fun previewStopped() = Unit
                override fun cameraClosed() = Unit
                override fun cameraError(error: Exception) = unavailable()
            })
            decodeSingle {
                setResult(RESULT_OK, Intent().putExtra("qr", it.text))
                finish()
            }
        }
        val preview = FrameLayout(this)
        preview.addView(scanner)
        preview.addView(ViewfinderView(this, null).apply {
            setCameraPreview(scanner)
            setLaserVisibility(false)
            setMaskColor(0xaa042823.toInt())
        })
        layout.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))
        val controls = LinearLayout(this)
        fun control(label: String, action: (Button) -> Unit) {
            val button = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = label
                isAllCaps = false
                setTextColor(LIME)
                setOnClickListener { action(this) }
            }
            controls.addView(button, LinearLayout.LayoutParams(0, -2, 1f))
        }
        control("Cancel") { finish() }
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            control("Torch on") {
                torch = !torch
                scanner.setTorch(torch)
                it.text = if (torch) "Torch off" else "Torch on"
            }
        }
        controls.setPadding(gap, gap, gap, gap)
        layout.addView(controls)
        setContentView(layout)
        if (!allowed()) requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 1)
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(request, permissions, results)
        if (allowed()) resumePreview() else unavailable()
    }

    private fun resumePreview() {
        if (!started && allowed() && !isFinishing) {
            started = true
            scanner.resume()
        }
    }
    override fun onResume() { super.onResume(); resumePreview() }
    override fun onPause() {
        if (started) scanner.pause()
        started = false
        super.onPause()
    }
}
