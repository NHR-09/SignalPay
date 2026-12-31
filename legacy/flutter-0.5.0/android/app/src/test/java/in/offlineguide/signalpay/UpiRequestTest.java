package in.offlineguide.signalpay;

import static org.junit.Assert.*;
import java.util.Map;
import org.junit.Test;

public class UpiRequestTest {
    @Test public void personalAmountsAlwaysUseTwoDecimalPlaces() {
        Map<String, String> fields = UpiRequest.fields("anita@bank", 1, null, null);
        assertEquals("0.01", fields.get("am"));
        assertEquals("INR", fields.get("cu"));
        assertEquals("anita@bank", fields.get("pa"));
        assertEquals(3, fields.size());
        assertEquals("5000.00", UpiRequest.fields("a@bank", 500000, null, null).get("am"));
    }

    @Test public void retainsOnlyExplicitMerchantFields() {
        Map<String, String> fields = UpiRequest.fields("shop@bank", 1230, "Tea & Co", "5812");
        assertEquals("5812", fields.get("mc"));
        assertEquals("Tea & Co", fields.get("pn"));
        assertEquals("12.30", fields.get("am"));
        assertEquals(5, fields.size());
    }

    @Test public void rejectsDemosPhoneNumbersAndInjectedParameters() {
        for (String id : new String[]{null, "a@ExAmPlE", "9000000001", "shop@bank&tr=id",
                "upi://pay?pa=a@bank", "tel:*99#", "a@bank\n"}) {
            assertThrows(IllegalArgumentException.class, () -> UpiRequest.fields(id, 100, null, null));
        }
    }

    @Test public void rejectsInvalidAmountsCategoriesAndMisleadingLabels() {
        for (int paise : new int[]{-1, 0, 500001}) {
            assertThrows(IllegalArgumentException.class,
                    () -> UpiRequest.fields("shop@bank", paise, null, null));
        }
        assertThrows(IllegalArgumentException.class,
                () -> UpiRequest.fields("shop@bank", 100, "a\u202eb", null));
        assertThrows(IllegalArgumentException.class,
                () -> UpiRequest.fields("shop@bank", 100, null, "111&pa=b@bank"));
    }
}
