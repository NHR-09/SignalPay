package in.offlineguide.signalpay;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import android.os.SystemClock;

// All service and activity state transitions run on the Android main thread.
public final class AddressService extends HostApduService {
    private static AddressExchange offer;
    private static Runnable sent;

    static void arm(AddressExchange exchange, Runnable callback) {
        offer = exchange;
        sent = callback;
    }

    static void clear() {
        offer = null;
        sent = null;
    }

    @Override public byte[] processCommandApdu(byte[] command, Bundle extras) {
        byte[] result = offer == null ? null : offer.answer(command, SystemClock.elapsedRealtime());
        if (result == null) return new byte[]{0x6a, (byte)0x82};
        Runnable callback = sent;
        clear();
        callback.run();
        return result;
    }

    @Override public void onDeactivated(int reason) {}
}
