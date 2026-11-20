package com.pos.mobile;

import org.testng.Assert;
import org.testng.annotations.Test;
import java.math.BigDecimal;
import java.math.RoundingMode;

public class EdpAmountsTest {
    @Test public void calculatesDiscountUsingConfiguredRateAndCurrencyRounding() {
        Assert.assertEquals(EdpAmounts.discount(new BigDecimal("99.99"), new BigDecimal("30"), RoundingMode.HALF_UP),
                new BigDecimal("30.00"));
        Assert.assertEquals(EdpAmounts.discount(new BigDecimal("25.05"), new BigDecimal("10"), RoundingMode.HALF_UP),
                new BigDecimal("2.51"));
    }
    @Test public void parsesOneAmountAndRejectsAmbiguousCartText() {
        Assert.assertEquals(EdpAmounts.money("$1,234.50"), new BigDecimal("1234.50"));
        Assert.assertEquals(EdpAmounts.money("-$30.00"), new BigDecimal("-30.00"));
        for (String bad : java.util.List.of("Subtotal $10.00", "$10.00 $7.00", "$1,23.00", "30%", ""))
            Assert.expectThrows(IllegalArgumentException.class, () -> EdpAmounts.money(bad));
    }
}
