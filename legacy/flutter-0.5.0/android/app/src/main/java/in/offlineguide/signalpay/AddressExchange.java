package in.offlineguide.signalpay;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

// Private, non-payment application identifier. Only a public UPI URI is exchanged.
final class AddressExchange {
    static final byte[] SELECT = {
        0, (byte)0xa4, 4, 0, 11, (byte)0xf0, 'S','I','G','N','A','L','P','A','Y',1, 0
    };
    private final byte[] data;
    private final long deadline;
    private boolean used;

    AddressExchange(String payload, long now) {
        data = payload.getBytes(StandardCharsets.US_ASCII);
        if (data.length > 240 || !payload.startsWith("upi://pay?pa=")
                || !payload.equals(new String(data, StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException();
        }
        deadline = now + 30000;
    }

    synchronized byte[] answer(byte[] command, long now) {
        if (used || now >= deadline || !Arrays.equals(command, SELECT)) return null;
        used = true;
        byte[] result = Arrays.copyOf(data, data.length + 2);
        result[data.length] = (byte)0x90;
        return result;
    }

    static String parse(byte[] bytes) throws IOException {
        int n = bytes.length;
        if (n < 3 || n > 242 || bytes[n-2] != (byte)0x90 || bytes[n-1] != 0) throw new IOException();
        for (int i = 0; i < n-2; i++) {
            if (bytes[i] < 0x21 || bytes[i] > 0x7e) throw new IOException();
        }
        String uri = new String(bytes, 0, n-2, StandardCharsets.US_ASCII);
        if (!uri.startsWith("upi://pay?pa=")) throw new IOException();
        return uri; // The shared Dart validator still checks every field and amount.
    }
}
