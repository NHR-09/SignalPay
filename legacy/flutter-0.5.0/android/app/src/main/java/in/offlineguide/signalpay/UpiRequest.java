package in.offlineguide.signalpay;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Build only a direct INR payment. No arbitrary scanned URI or extra intent fields. */
final class UpiRequest {
    private UpiRequest() {}

    static Map<String, String> fields(String id, int paise, String label, String category) {
        if (id == null || !id.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}@[a-zA-Z][a-zA-Z0-9.-]{1,63}")
                || id.toLowerCase(Locale.ROOT).endsWith("@example")
                || paise < 1 || paise > 500000
                || (category != null && !category.matches("[0-9]{4}"))
                || (label != null && (label.length() > 80 || label.isEmpty()
                    || label.matches("(?s).*[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}].*")))) {
            throw new IllegalArgumentException();
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("pa", id);
        if (label != null) fields.put("pn", label);
        if (category != null) fields.put("mc", category);
        fields.put("am", String.format(Locale.ROOT, "%d.%02d", paise / 100, paise % 100));
        fields.put("cu", "INR");
        return fields;
    }
}
