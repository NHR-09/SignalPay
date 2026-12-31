package `in`.offlineguide.signalpay

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ViewTest {
    @Test fun nativeQrViewRoundTrips() {
        val ctx = Robolectric.buildActivity(Activity::class.java).setup().get()
        val link = "upi://pay?pa=anita%40bank&pn=Anita&cu=INR&am=1.00"
        val view = QrView(ctx, Qr.encode(link))
        view.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), 0)
        view.layout(0, 0, 600, 600)
        val pixels = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(pixels))
        assertEquals(Color.WHITE, pixels.getPixel(0, 0))
        val gray = Qr.luminance(600,600) { row, y -> pixels.getPixels(row,0,600,0,y,600,1) }
        assertEquals(link, Qr.decode(600,600,gray))
    }
}
