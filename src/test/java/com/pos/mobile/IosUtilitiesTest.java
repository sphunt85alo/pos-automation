package com.pos.mobile;

import org.openqa.selenium.Dimension;
import org.openqa.selenium.Point;
import org.openqa.selenium.Rectangle;
import org.testng.Assert;
import org.testng.annotations.Test;

public class IosUtilitiesTest {
    @Test public void escapesApostrophesAndBackslashesInNativePredicates() {
        Assert.assertEquals(IosLocators.escapePredicateValue("O'Neil\\sku"), "O\\'Neil\\\\sku");
        Assert.assertTrue(IosLocators.buttonContaining("O'Neil").toString().contains("O\\'Neil"));
    }

    @Test public void preservesExistingIpadFallbackTargets() {
        Dimension window = new Dimension(1024, 768);
        Assert.assertEquals(IpadCheckoutLayout.cashTile(new Rectangle(0, 0, 768, 1024), window), new Point(202, 353));
        Assert.assertEquals(IpadCheckoutLayout.exactTotal(window), new Point(202, 268));
        Assert.assertEquals(IpadCheckoutLayout.done(window), new Point(312, 721));
        Assert.assertEquals(IpadCheckoutLayout.cartHeader(window), new Point(819, 76));
    }
}
