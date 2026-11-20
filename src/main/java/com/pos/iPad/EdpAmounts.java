package com.pos.mobile;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Currency arithmetic for an explicitly configured EDP percentage; never infer the rate from the result. */
public final class EdpAmounts {
    private EdpAmounts() { }

    public static BigDecimal money(String text) {
        if (text == null || !text.trim().matches("-?\\$?\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})|-?\\$?\\d+(?:\\.\\d{2})"))
            throw new IllegalArgumentException("Expected one USD amount with two decimal places");
        return new BigDecimal(text.trim().replace("$", "").replace(",", ""));
    }

    public static BigDecimal discount(BigDecimal original, BigDecimal percent, RoundingMode rounding) {
        if (original == null || original.signum() <= 0 || percent == null || percent.signum() <= 0
                || percent.compareTo(new BigDecimal("100")) > 0)
            throw new IllegalArgumentException("EDP requires a positive original price and a percentage in (0,100]");
        return original.multiply(percent).divide(new BigDecimal("100")).setScale(2, rounding);
    }
}
