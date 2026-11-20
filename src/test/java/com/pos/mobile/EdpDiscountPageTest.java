package com.pos.mobile;

import com.pos.pages.EdpDiscountPage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.util.List;
import java.util.Map;

public class EdpDiscountPageTest {
    @Test public void idGateCannotBeBypassedAndCheckingIdIsIdempotent() throws Exception {
        try (Fixture f = new Fixture()) {
            var page = new EdpDiscountPage(f.driver);
            page.open();
            page.enterEmployeePhone("3475851178");
            Assert.assertEquals(page.verifyEmployee().name(), "Fixture Employee");
            Assert.assertFalse(page.isApplyDiscountEnabled());
            Assert.expectThrows(IllegalStateException.class, page::applyDiscount);
            Assert.assertEquals(f.executor.applies, 0);
            page.confirmIdChecked();
            page.confirmIdChecked();
            Assert.assertEquals(f.executor.idTaps, 1, "Repeated confirmation must not toggle the custom radio off");
            page.applyDiscount();
            Assert.assertEquals(f.executor.applies, 1);
            Assert.expectThrows(IllegalStateException.class, page::applyDiscount);
            Assert.assertEquals(f.executor.applies, 1);
        }
    }

    @Test public void changingPhoneInvalidatesPreviousVerificationAndIdConfirmation() throws Exception {
        try (Fixture f = new Fixture()) {
            var page = new EdpDiscountPage(f.driver);
            page.open(); page.enterEmployeePhone("3475851178"); page.verifyEmployee(); page.confirmIdChecked();
            page.changeEmployeeNumber();
            Assert.expectThrows(IllegalStateException.class, page::readEmployeeDetails);
            page.enterEmployeePhone("2025550123");
            Assert.assertEquals(page.verifyEmployee().phone(), "2025550123");
            Assert.assertFalse(page.isApplyDiscountEnabled());
            Assert.expectThrows(IllegalStateException.class, page::applyDiscount);
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Executor executor = new Executor();
        final IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        Fixture() throws Exception { }
        public void close() { try { driver.quit(); } finally { executor.client.close(); } }
    }

    private static final class Executor extends HttpCommandExecutor {
        boolean open, verified, checked;
        String phone = "";
        int idTaps, applies;
        Executor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        Map<String, String> element(String id) { return Map.of("element-6066-11e4-a52e-4f735466cecf", id); }
        String lookup(String selector) {
            if (selector.contains("BEGINSWITH 'Employee Discount Program'")) return !open ? "tile" : null;
            if (selector.contains("Screen.UIExtensionModal")) return open ? "modal" : null;
            if (selector.contains("Employee Phone")) return open && !verified ? "phone" : null;
            if (selector.contains("'VERIFY'")) return open ? "verify" : null;
            if (selector.contains("CHANGE NUMBER")) return open ? "change" : null;
            if (selector.contains("Please check ID")) return verified ? "check" : null;
            if (selector.contains("APPLY DISCOUNT")) return verified ? "apply" : null;
            if (selector.contains("Name : ")) return verified ? "name" : null;
            if (selector.contains("Job Title : ")) return verified ? "job" : null;
            if (selector.contains("Location : ")) return verified ? "location" : null;
            return null;
        }
        @Override public Response execute(Command c) {
            String command = c.getName();
            String id = String.valueOf(c.getParameters().get("id"));
            Object value = null;
            if (command.equals("newSession")) value = Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
            if (command.equals("findElements") || command.equals("findElement")) {
                String found = lookup(String.valueOf(c.getParameters().get("value")));
                if (command.equals("findElements")) value = found == null ? List.of() : List.of(element(found));
                else {
                    if (found == null) throw new NoSuchElementException("missing");
                    value = element(found);
                }
            }
            if (command.equals("isElementDisplayed")) value = true;
            if (command.equals("isElementEnabled")) value = !id.equals("apply") || checked;
            if (command.equals("getElementAttribute")) value = switch (id) {
                case "phone" -> phone;
                case "name" -> "Name : Fixture Employee";
                case "job" -> "Job Title : Fixture Job";
                case "location" -> "Location : Fixture Store";
                default -> "";
            };
            if (command.equals("clearElement")) phone = "";
            if (command.equals("sendKeysToElement")) {
                Object keys = c.getParameters().get("value");
                phone = keys instanceof CharSequence[] parts ? String.join("", parts)
                        : ((List<?>) keys).stream().map(Object::toString).collect(java.util.stream.Collectors.joining());
            }
            if (command.equals("clickElement")) {
                switch (id) {
                    case "tile" -> open = true;
                    case "verify" -> verified = true;
                    case "check" -> { checked = !checked; idTaps++; }
                    case "apply" -> { if (!checked) throw new AssertionError("ID gate bypassed"); applies++; open = false; }
                    case "change" -> { verified = false; checked = false; phone = ""; }
                }
            }
            Response r = new Response(); r.setSessionId("edp-test"); r.setStatus(0); r.setState("success"); r.setValue(value); return r;
        }
    }
}
