package com.pos.mobile;

import com.pos.pages.EdpCartPage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public class EdpCartPageTest {
    @Test public void verifiesAccessibleRowPricesAndRecalculatedTotalsWithoutTitleChildLookup() throws Exception {
        try (Fixture f = new Fixture()) {
            var page = new EdpCartPage(f.driver);
            var before = page.readSingleItemCart();
            f.executor.discounted = true;
            var after = page.waitForDiscount(before, new BigDecimal("50"));
            Assert.assertEquals(after.prices(), List.of(new BigDecimal("59.00"), new BigDecimal("118.00")));
            Assert.assertEquals(after.total(), new BigDecimal("65.64"));
        }
    }

    @Test public void matchingDiscountAmountsOnAnotherProductDoNotPassVerification() throws Exception {
        String old = System.getProperty("wait.edp.screen.seconds");
        System.setProperty("wait.edp.screen.seconds", "1");
        try (Fixture f = new Fixture()) {
            var page = new EdpCartPage(f.driver);
            var before = page.readSingleItemCart();
            f.executor.discounted = true; f.executor.wrongProduct = true;
            Assert.expectThrows(TimeoutException.class, () -> page.waitForDiscount(before, new BigDecimal("50")));
        } finally {
            if (old == null) System.clearProperty("wait.edp.screen.seconds"); else System.setProperty("wait.edp.screen.seconds", old);
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Executor executor = new Executor();
        final IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        Fixture() throws Exception { }
        public void close() { try { driver.quit(); } finally { executor.client.close(); } }
    }

    private static final class Executor extends HttpCommandExecutor {
        boolean discounted, wrongProduct;
        Executor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        Map<String, String> element(String id) { return Map.of("element-6066-11e4-a52e-4f735466cecf", id); }
        @Override public Response execute(Command c) {
            String command = c.getName();
            Object value = null;
            if (command.equals("newSession")) value = Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
            if (command.equals("findElement") || command.equals("findElements")) {
                String selector = String.valueOf(c.getParameters().get("value"));
                if (selector.endsWith(".title")) throw new AssertionError("Inaccessible title child must not be queried");
                String id = selector.contains("cartLineItem-") ? "line" : selector.contains("Subtotal,") ? "subtotal"
                        : selector.contains("CartTaxesCell") ? "tax" : selector.contains("CheckoutButton") ? "total" : null;
                if (id == null) throw new AssertionError("Unexpected cart lookup");
                value = command.equals("findElements") ? List.of(element(id)) : element(id);
            }
            if (command.equals("isElementDisplayed")) value = true;
            if (command.equals("getElementAttribute")) {
                String id = String.valueOf(c.getParameters().get("id"));
                value = switch (id) {
                    case "line" -> (wrongProduct ? "Another Product" : "Fixture Product") + ", Black / L"
                            + (discounted ? ", Discount −50% • RETAIL_ONLY_EMPLOYEE_DISCOUNT, $59.00, $118.00" : ", $118.00");
                    case "subtotal" -> "Subtotal,  • 1 item, " + (discounted ? "$59.00" : "$118.00");
                    case "tax" -> "Taxes, " + (discounted ? "$6.64" : "$13.28");
                    case "total" -> "Checkout, " + (discounted ? "$65.64" : "$131.28");
                    default -> throw new AssertionError("Unexpected cart attribute read");
                };
            }
            Response r = new Response(); r.setSessionId("cart-test"); r.setStatus(0); r.setState("success"); r.setValue(value); return r;
        }
    }
}
