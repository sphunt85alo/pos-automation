package com.pos.mobile;

import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;

/** Normalize presentation differences without relaxing checks of the saved data. */
public final class CustomerValues {
    private CustomerValues() { }

    public static String phoneDigits(String value) { return value.replaceAll("[^0-9]", ""); }

    public static Integer number(String value, String placeholder) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || text.equalsIgnoreCase(placeholder)) return null;
        try { return Integer.valueOf(text); }
        catch (NumberFormatException error) {
            throw new IllegalArgumentException("Expected numeric birthday " + placeholder);
        }
    }

    public static Integer month(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || text.equalsIgnoreCase("Month")) return null;
        for (Month month : Month.values()) {
            if (month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).equalsIgnoreCase(text)
                    || month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).equalsIgnoreCase(text))
                return month.getValue();
        }
        Integer number = number(text, "Month");
        if (number < 1 || number > 12) throw new IllegalArgumentException("Birthday month must be 1 through 12");
        return number;
    }
}
