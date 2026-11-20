package com.pos.mobile;

import com.pos.pages.AssociateLoginPage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AssociateRoleLoginTest {
    @Test public void homeSessionMustLockAndEnterRequestedCredential() throws Exception { check(false); }
    @Test public void pinScreenCanEnterRequestedCredentialWithoutLocking() throws Exception { check(true); }
    @Test public void partialPinIsClearedBeforeEnteringRequestedCredential() throws Exception { check(true, 2); }

    private void check(boolean pinScreen) throws Exception {
        check(pinScreen, 0);
    }

    private void check(boolean pinScreen, int pending) throws Exception {
        String old = System.getProperty("managerAssociate");
        System.setProperty("managerAssociate", "12345");
        Executor executor = new Executor();
        executor.pinScreen = pinScreen;
        executor.pending = pending;
        IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        try {
            new AssociateLoginPage(driver).signInAsConfiguredAssociate("managerAssociate");
            Assert.assertEquals(executor.digits.toString(), "12345");
            Assert.assertEquals(executor.clicks.contains("lock"), !pinScreen);
            Assert.assertFalse(executor.pinScreen);
            Assert.assertEquals(executor.clicks.stream().filter("delete"::equals).count(), (long) pending);
        } finally {
            driver.quit(); executor.client.close();
            if (old == null) System.clearProperty("managerAssociate"); else System.setProperty("managerAssociate", old);
        }
    }

    private static final class Executor extends HttpCommandExecutor {
        boolean pinScreen;
        int pending;
        StringBuilder digits = new StringBuilder();
        List<String> clicks = new ArrayList<>();
        Executor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        Map<String, String> element(String id) { return Map.of("element-6066-11e4-a52e-4f735466cecf", id); }
        @Override public Response execute(Command command) {
            String name = command.getName();
            Object value = null;
            if (name.equals("newSession")) value = Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
            if (name.equals("findElements") || name.equals("findElement")) {
                String selector = String.valueOf(command.getParameters().get("value"));
                String id = selector.contains("Screen.PinVerification") ? (pinScreen ? "pin" : null)
                        : selector.contains("Screen.Home") ? (!pinScreen ? "home" : null)
                        : selector.contains("lockScreen") ? (!pinScreen ? "lock" : null)
                        : selector.contains("DeleteButton") ? "delete"
                        : selector.contains("DigitButton.") ? selector.substring(selector.length() - 1)
                        : selector.contains("SubmitButton") ? (pinScreen ? "submit" : null) : null;
                if (name.equals("findElement")) {
                    if (id == null) throw new NoSuchElementException("missing");
                    value = element(id);
                } else value = id == null ? List.of() : List.of(element(id));
            }
            if (name.equals("isElementDisplayed")) value = true;
            if (name.equals("isElementEnabled")) value = !"delete".equals(command.getParameters().get("id")) || pending > 0;
            if (name.equals("clickElement")) {
                String id = String.valueOf(command.getParameters().get("id"));
                clicks.add(id);
                if (id.equals("lock")) pinScreen = true;
                else if (id.equals("submit")) { pinScreen = false; pending = 0; }
                else if (id.equals("delete")) pending--;
                else { digits.append(id); pending++; }
            }
            Response response = new Response(); response.setSessionId("role-test"); response.setStatus(0);
            response.setState("success"); response.setValue(value); return response;
        }
    }
}
