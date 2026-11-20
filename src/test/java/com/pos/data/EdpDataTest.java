package com.pos.data;

import org.testng.Assert;
import org.testng.annotations.Test;
import java.math.BigDecimal;

public class EdpDataTest {
    @Test public void validatesBusinessInputsAndRedactsIdentity() {
        EdpData valid = new EdpData("3475851178", "Fixture Employee", "eligible-sku", "test@example.com", new BigDecimal("30"));
        Assert.assertFalse(valid.toString().contains(valid.phone()));
        Assert.assertFalse(valid.toString().contains(valid.customerEmail()));
        Assert.expectThrows(IllegalArgumentException.class,
                () -> new EdpData("123", "Fixture Employee", "sku", "test@example.com", BigDecimal.TEN));
        Assert.expectThrows(IllegalArgumentException.class,
                () -> new EdpData(valid.phone(), "Fixture Employee", "", valid.customerEmail(), BigDecimal.TEN));
        Assert.expectThrows(IllegalArgumentException.class,
                () -> new EdpData(valid.phone(), "Fixture Employee", "sku", valid.customerEmail(), new BigDecimal("101")));
    }
}
