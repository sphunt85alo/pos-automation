package com.pos.pages;

import com.pos.mobile.EdpAmounts;
import com.pos.utils.ConfigManager;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Reads and verifies the one-item cart created by an EDP scenario. */
public class EdpCartPage extends BasePage {
    private static final By LINES = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND name BEGINSWITH 'Screen.Cart.cartLineItem-'");
    private static final By SUBTOTAL = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND label BEGINSWITH 'Subtotal,'");
    private static final By TAX = AppiumBy.accessibilityId("Screen.Cart.CartTaxesCell");
    private static final By TOTAL = AppiumBy.accessibilityId("Screen.Cart.CheckoutButton");
    private static final Pattern USD = Pattern.compile("\\$\\d+(?:,\\d{3})*\\.\\d{2}");

    public EdpCartPage(IOSDriver driver) { super(driver, "wait.edp.screen.seconds", 30); }

    public CartSnapshot readSingleItemCart() {
        List<WebElement> rows = findElements(LINES);
        if (rows.size() != 1) throw new IllegalStateException("EDP scenario expects exactly one cart line");
        String line = rows.getFirst().getAttribute("label");
        // The .title test-ID node is accessible=false on device. The accessible
        // row label preserves both product and variant before the price/discount.
        int priceStart = line.indexOf(", $");
        if (priceStart < 0) throw new IllegalStateException("Cart row has no recognized price separator");
        String title = line.substring(0, priceStart);
        int discountStart = title.indexOf(", Discount ");
        if (discountStart >= 0) title = title.substring(0, discountStart);
        String subtotal = findElement(SUBTOTAL).getAttribute("label");
        if (!subtotal.contains("1 item,")) throw new IllegalStateException("EDP scenario requires quantity one");
        List<BigDecimal> prices = amounts(line);
        if (prices.isEmpty() || prices.size() > 2) throw new IllegalStateException("Unrecognized cart line prices");
        return new CartSnapshot(title, line, prices, onlyAmount(subtotal),
                onlyAmount(findElement(TAX).getAttribute("label")), onlyAmount(findElement(TOTAL).getAttribute("label")));
    }

    public CartSnapshot waitForDiscount(CartSnapshot before, BigDecimal percent) {
        RoundingMode rounding = RoundingMode.valueOf(ConfigManager.getProperty("edp.roundingMode", "HALF_UP"));
        BigDecimal original = before.prices().getFirst();
        BigDecimal net = original.subtract(EdpAmounts.discount(original, percent, rounding));
        String discountName = ConfigManager.getProperty("edp.discountName", "RETAIL_ONLY_EMPLOYEE_DISCOUNT");
        return wait.withMessage("Expected the configured EDP discount on the original cart item and recalculated totals")
                .until(ignored -> {
                    CartSnapshot current = readSingleItemCart();
                    return current.title().equals(before.title()) && current.label().contains(discountName)
                            && current.prices().equals(List.of(net, original))
                            && current.subtotal().compareTo(net) == 0
                            && current.total().compareTo(current.subtotal().add(current.tax())) == 0
                            ? current : null;
                });
    }

    private static BigDecimal onlyAmount(String label) {
        List<BigDecimal> values = amounts(label);
        if (values.size() != 1) throw new IllegalStateException("Expected one cart total amount");
        return values.getFirst();
    }

    private static List<BigDecimal> amounts(String label) {
        if (label == null) throw new IllegalStateException("Cart label is missing");
        var matcher = USD.matcher(label);
        List<BigDecimal> values = new ArrayList<>();
        while (matcher.find()) values.add(EdpAmounts.money(matcher.group()));
        return List.copyOf(values);
    }

    public record CartSnapshot(String title, String label, List<BigDecimal> prices,
                               BigDecimal subtotal, BigDecimal tax, BigDecimal total) { }
}
