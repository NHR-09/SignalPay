package in.offlineguide.signalpay;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import java.io.IOException;

public class QrDecoderTest {
    static final String SAMPLE = "upi://pay?pa=chai.counter%40example&pn=Chai%20Corner&mc=5812&cu=INR";
    static final int SIZE = 420;

    static int[] qr(String data) throws Exception {
        BitMatrix matrix = new QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, SIZE, SIZE);
        int[] pixels = new int[SIZE * SIZE];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = matrix.get(i % SIZE, i / SIZE) ? 0xff000000 : 0xffffffff;
        }
        return pixels;
    }

    @Test public void readsShopQrAndItsInverse() throws Exception {
        int[] pixels = qr(SAMPLE);
        assertEquals(SAMPLE, QrDecoder.decode(SIZE, SIZE, pixels));
        for (int i = 0; i < pixels.length; i++) pixels[i] ^= 0x00ffffff;
        assertEquals(SAMPLE, QrDecoder.decode(SIZE, SIZE, pixels));
    }

    @Test public void personalQrScansBackToSameIdNameAndAmount() throws Exception {
        String payload = "upi://pay?pa=anita%40example&pn=Anita%20R&cu=INR&am=55.50";
        byte[] modules = PersonalQr.encode(payload);
        int side = (int) Math.sqrt(modules.length);
        int size = side * 7;
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                pixels[y * size + x] = modules[(y / 7) * side + x / 7] == 1 ? 0xff112f2a : 0xffffffff;
            }
        }
        assertEquals(payload, QrDecoder.decode(size, size, pixels));
    }

    @Test(expected = IOException.class) public void rejectsBlank() throws Exception {
        QrDecoder.decode(SIZE, SIZE, new int[SIZE * SIZE]);
    }

    @Test(expected = IOException.class) public void rejectsMultiple() throws Exception {
        int[] a = qr(SAMPLE);
        int[] b = qr(SAMPLE.replace("chai", "other"));
        int[] pixels = new int[2 * SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            System.arraycopy(a, y * SIZE, pixels, 2 * y * SIZE, SIZE);
            System.arraycopy(b, y * SIZE, pixels, (2 * y + 1) * SIZE, SIZE);
        }
        QrDecoder.decode(2 * SIZE, SIZE, pixels);
    }
}
