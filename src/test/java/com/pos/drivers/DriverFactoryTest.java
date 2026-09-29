package com.pos.drivers;

import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;

public class DriverFactoryTest {
    @Test public void buildsCapabilitiesAndRespectsExplicitDevice() {
        Map<String, String> values = Map.of("deviceName", "test-ipad", "bundleId", "test.app",
                "udid", "configured-device", "wda.local.port", "8200", "wda.mjpeg.port", "9200",
                "wda.derivedDataPath", "/tmp/test-wda", "platformName", "iOS");
        Map<String, String> old = new HashMap<>();
        values.forEach((key, value) -> { old.put(key, System.getProperty(key)); System.setProperty(key, value); });
        try {
            XCUITestOptions options = DriverFactory.buildOptions("xml-device");
            Assert.assertEquals(options.getCapability("appium:udid"), "xml-device");
            Assert.assertEquals(options.getCapability("appium:automationName"), "XCUITest");
            Assert.assertEquals(options.getCapability("appium:shouldTerminateApp"), false);
            Assert.assertEquals(options.getCapability("appium:wdaLocalPort"), 8200);
            System.setProperty("wda.local.port", "70000");
            Assert.expectThrows(IllegalArgumentException.class, () -> DriverFactory.buildOptions("xml-device"));
        } finally {
            old.forEach((key, value) -> { if (value == null) System.clearProperty(key); else System.setProperty(key, value); });
        }
    }

    @Test public void rejectsDuplicateSessionsAndAlwaysClearsQuitFailures() throws Exception {
        StubExecutor executor = new StubExecutor();
        try {
            DriverFactory.createSession(() -> new IOSDriver(executor, new XCUITestOptions()));
            Assert.assertNotNull(DriverFactory.requireDriver());
            Assert.expectThrows(IllegalStateException.class, () -> DriverFactory.createSession(() -> {
                throw new AssertionError("A second driver must not be created");
            }));
            executor.failQuit = true;
            Assert.expectThrows(WebDriverException.class, DriverFactory::quitDriver);
            Assert.assertNull(DriverFactory.getDriver());
            Assert.assertEquals(executor.quitCalls, 1);
            DriverFactory.quitDriver();
            Assert.assertEquals(executor.quitCalls, 1);
        } finally { DriverFactory.quitDriver(); executor.client.close(); }
    }

    @Test public void closesPartiallyInitializedSession() throws Exception {
        StubExecutor executor = new StubExecutor();
        executor.failTimeout = true;
        try {
            Assert.expectThrows(IllegalStateException.class,
                    () -> DriverFactory.createSession(() -> new IOSDriver(executor, new XCUITestOptions())));
            Assert.assertNull(DriverFactory.getDriver());
            Assert.assertEquals(executor.quitCalls, 1);
        } finally { DriverFactory.quitDriver(); executor.client.close(); }
    }

    @Test public void validatesExternalServerUrlWithoutLeakingCredentials() {
        Assert.assertEquals(AppiumServer.parseUrl("http://127.0.0.1:4723/").getPort(), 4723);
        Exception error = Assert.expectThrows(IllegalArgumentException.class,
                () -> AppiumServer.parseUrl("http://user:secret@example.com"));
        Assert.assertFalse(error.getMessage().contains("secret"));
        Assert.expectThrows(IllegalArgumentException.class, () -> AppiumServer.parseUrl("file:///tmp/appium"));
    }

    /** In-memory protocol stub: no socket, Appium process, simulator or physical device. */
    private static final class StubExecutor extends HttpCommandExecutor {
        boolean failTimeout;
        boolean failQuit;
        int quitCalls;
        StubExecutor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        @Override public Response execute(Command command) {
            if (command.getName().equals("setTimeout") && failTimeout) throw new WebDriverException("simulated timeout failure");
            if (command.getName().equals("quit")) {
                quitCalls++;
                if (failQuit) throw new WebDriverException("simulated quit failure");
            }
            Response response = new Response();
            response.setSessionId("stub-session");
            response.setStatus(0);
            response.setState("success");
            response.setValue(command.getName().equals("newSession")
                    ? Map.of("platformName", "iOS", "appium:automationName", "XCUITest") : null);
            return response;
        }
    }
}
