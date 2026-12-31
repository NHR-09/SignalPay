package in.offlineguide.signalpay;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.Collections;

final class PersonalQr {
    // Compact module grid, including the standard four-module quiet zone.
    // Flutter draws this directly. No image or recipient data is written to disk.
    static byte[] encode(String payload) throws WriterException {
        BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0,
                Collections.singletonMap(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        int size = matrix.getWidth();
        byte[] modules = new byte[size * size];
        for (int i = 0; i < modules.length; i++) {
            modules[i] = (byte) (matrix.get(i % size, i / size) ? 1 : 0);
        }
        return modules;
    }
}
