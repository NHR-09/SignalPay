package in.offlineguide.signalpay;

import static org.junit.Assert.*;
import org.junit.Test;

public class BankServiceTest {
    @Test public void directAndDialerUseOnlyPublishedNumbers() {
        assertEquals("*99#", BankService.forRequest("menu", null).number);
        assertEquals("*99#", BankService.forRequest("startMenu", null).number);
        assertEquals("9188123123", BankService.forRequest("voice", null).number);
        assertEquals("9188123123", BankService.forRequest("startVoice", null).number);
    }

    @Test public void rejectsAnyCustomDetails() {
        for (String method : new String[]{"voice", "startVoice", "menu", "startMenu"}) {
            for (Object extra : new Object[]{"", "shop@bank", 500, "tel:9000000001", "123,45"}) {
                assertThrows(IllegalArgumentException.class, () -> BankService.forRequest(method, extra));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> BankService.forRequest("dial", null));
    }
}
