package in.offlineguide.signalpay;

import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public final class AddressExchangeTest {
    private static final String URI = "upi://pay?pa=anita%40example&pn=Anita&cu=INR&am=50";

    @Test public void exchangesOneAddressOnce() throws Exception {
        AddressExchange offer = new AddressExchange(URI, 100);
        assertNull(offer.answer(new byte[]{0, 0, 0}, 110));
        assertEquals(URI, AddressExchange.parse(offer.answer(AddressExchange.SELECT, 120)));
        assertNull(offer.answer(AddressExchange.SELECT, 121));
    }

    @Test public void expiredOfferIsSilent() {
        assertNull(new AddressExchange(URI, 100).answer(AddressExchange.SELECT, 30100));
    }

    @Test(expected = IllegalArgumentException.class)
    public void cannotShareDialCommands() { new AddressExchange("tel:*99#", 0); }

    @Test(expected = IllegalArgumentException.class)
    public void oversizedOffersFailClosed() {
        new AddressExchange(URI + new String(new char[240]).replace((char)0, 'a'), 0);
    }

    @Test public void badResponsesAreRejected() {
        for (byte[] response : new byte[][]{new byte[0], new byte[]{0x6a,(byte)0x82},
                new byte[]{'t','e','l',':','1',(byte)0x90,0}, new byte[]{0,(byte)0x90,0}}) {
            assertThrows(IOException.class, () -> AddressExchange.parse(response));
        }
    }
}
