package in.offlineguide.signalpay;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.qrcode.QRCodeMultiReader;
import java.io.IOException;
import java.util.Collections;

final class QrDecoder {
    static String decode(int width, int height, int[] pixels) throws IOException {
        LuminanceSource source = new RGBLuminanceSource(width, height, pixels);
        for (LuminanceSource candidate : new LuminanceSource[]{source, source.invert()}) {
            try {
                Result[] results = new QRCodeMultiReader().decodeMultiple(
                        new BinaryBitmap(new HybridBinarizer(candidate)),
                        Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE));
                if (results.length == 1) return results[0].getText();
                if (results.length > 1) throw new IOException();
            } catch (NotFoundException missing) {
                // Also try light codes on a dark background.
            }
        }
        throw new IOException();
    }
}
