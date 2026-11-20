package com.pos.mobile;

import com.pos.utils.PropertiesResource;
import org.testng.Assert;
import org.testng.annotations.Test;

public class CustomerUtilitiesTest {
    @Test public void normalizesBirthdayAndPhoneWithoutHidingUnexpectedValues() {
        Assert.assertEquals(CustomerValues.month("May"), Integer.valueOf(5));
        Assert.assertEquals(CustomerValues.month("Aug"), Integer.valueOf(8));
        Assert.assertEquals(CustomerValues.month("08"), Integer.valueOf(8));
        Assert.assertNull(CustomerValues.month("Month"));
        Assert.assertNull(CustomerValues.number("Day", "Day"));
        Assert.assertEquals(CustomerValues.number("1920", "Year"), Integer.valueOf(1920));
        Assert.assertEquals(CustomerValues.phoneDigits("(202) 555-0101"), "2025550101");
        Assert.expectThrows(IllegalArgumentException.class, () -> CustomerValues.month("13"));
        Assert.expectThrows(IllegalArgumentException.class, () -> CustomerValues.number("unexpected", "Year"));
    }

    @Test public void locatorParserPreservesPredicateEqualsAndSupportsOverrides() {
        Assert.assertTrue(ConfiguredLocators.parse("predicate=name == 'Month'").toString().contains("name == 'Month'"));
        String key = "customer.ui.month";
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "accessibility=verified-month-id");
            Assert.assertTrue(new ConfiguredLocators("/locators/customer.properties").get(key)
                    .toString().contains("verified-month-id"));
        } finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
        Assert.expectThrows(IllegalArgumentException.class, () -> ConfiguredLocators.parse("bad=value"));
        Assert.expectThrows(IllegalArgumentException.class, () -> ConfiguredLocators.parse("accessibility="));
        Assert.expectThrows(IllegalStateException.class, () -> PropertiesResource.load("/missing-customer-data.properties"));
    }
}
