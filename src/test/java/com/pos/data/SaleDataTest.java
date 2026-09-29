package com.pos.data;

import org.testng.Assert;
import org.testng.annotations.Test;

public class SaleDataTest {
    @Test public void supportsScenarioOverridesWithoutDependingOnLocalData() {
        java.util.Map<String, String> values = java.util.Map.of(
                "sale.sku", "OVERRIDE-SKU",
                "sale.customerEmail", "test@example.com",
                "sale.additionalQuantity", "2");
        java.util.Map<String, String> previous = new java.util.HashMap<>();
        values.forEach((key, value) -> {
            previous.put(key, System.getProperty(key));
            System.setProperty(key, value);
        });
        try {
            SaleData data = SaleData.load();
            Assert.assertEquals(data.sku(), "OVERRIDE-SKU");
            Assert.assertEquals(data.customerEmail(), "test@example.com");
            Assert.assertEquals(data.additionalQuantity(), 2);
            Assert.assertFalse(data.toString().contains(data.customerEmail()));
            System.setProperty("sale.additionalQuantity", "0");
            Assert.assertEquals(SaleData.load().additionalQuantity(), 0);
        } finally {
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key); else System.setProperty(key, value);
            });
        }
    }

    @Test public void rejectsInvalidScenarioData() {
        Assert.expectThrows(IllegalArgumentException.class, () -> new SaleData("", "person@example.com", 1));
        Assert.expectThrows(IllegalArgumentException.class, () -> new SaleData("sku", "invalid", 1));
        Assert.expectThrows(IllegalArgumentException.class, () -> new SaleData("sku", "person@example.com", -1));
    }
}
