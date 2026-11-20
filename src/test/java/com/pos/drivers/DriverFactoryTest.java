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
    @Test public void validatesNativeIdleTimeoutBeforeSessionCreation() {
        withProperties(Map.of("deviceName", "test-ipad", "bundleId", "test.app", "udid", "test-device",
                "platformName", "iOS", "wda.idle.timeout.seconds", "1"), () -> {
            Assert.assertEquals(DriverFactory.buildOptions("").getCapability("appium:waitForIdleTimeout"), 1);
            for (String invalid : java.util.List.of("0", "-1", "invalid")) {
                System.setProperty("wda.idle.timeout.seconds", invalid);
                Assert.expectThrows(IllegalArgumentException.class, () -> DriverFactory.buildOptions(""));
            }
        });
    }

    @Test public void wdaRecoveryOverridesAreValidatedAndDoNotPersist() {
        withProperties(Map.of("deviceName", "test-ipad", "bundleId", "test.app", "udid", "test-device",
                "platformName", "iOS", "wda.useNewWDA", "false", "wda.showXcodeLog", "false",
                "wda.webDriverAgentUrl", " "), () -> {
            XCUITestOptions normal = DriverFactory.buildOptions("");
            Assert.assertEquals(normal.getCapability("appium:useNewWDA"), false);
            Assert.assertEquals(normal.getCapability("appium:showXcodeLog"), false);

            withProperties(Map.of("wda.useNewWDA", "true", "wda.showXcodeLog", "true"), () -> {
                XCUITestOptions recovery = DriverFactory.buildOptions("");
                Assert.assertEquals(recovery.getCapability("appium:useNewWDA"), true);
                Assert.assertEquals(recovery.getCapability("appium:showXcodeLog"), true);
                Assert.assertNull(recovery.getCapability("appium:webDriverAgentUrl"));
            });

            XCUITestOptions restored = DriverFactory.buildOptions("");
            Assert.assertEquals(restored.getCapability("appium:useNewWDA"), false);
            Assert.assertEquals(restored.getCapability("appium:showXcodeLog"), false);
            System.setProperty("wda.showXcodeLog", "invalid");
            IllegalArgumentException error = Assert.expectThrows(IllegalArgumentException.class,
                    () -> DriverFactory.buildOptions(""));
            Assert.assertTrue(error.getMessage().contains("wda.showXcodeLog"));
        });
    }

    @Test public void configuresWdaReuseAndAppStateWithoutChangingSessionOwnership() {
        withProperties(Map.of("deviceName", "test-ipad", "bundleId", "test.app", "udid", "test-device",
                "platformName", "iOS", "wda.useNewWDA", "false",
                "wda.webDriverAgentUrl", "http://127.0.0.1:8100/",
                "app.noReset", "true", "app.forceAppLaunch", "false", "app.shouldTerminateApp", "false"), () -> {
            XCUITestOptions options = DriverFactory.buildOptions("");
            Assert.assertEquals(options.getCapability("appium:useNewWDA"), false);
            Assert.assertEquals(options.getCapability("appium:webDriverAgentUrl"), "http://127.0.0.1:8100/");
            Assert.assertEquals(options.getCapability("appium:noReset"), true);
            Assert.assertEquals(options.getCapability("appium:forceAppLaunch"), false);
            Assert.assertEquals(options.getCapability("appium:shouldTerminateApp"), false);
            Assert.assertNull(DriverFactory.getDriver(), "Building capabilities must not create or attach a session");

            System.setProperty("app.noReset", "false");
            System.setProperty("app.forceAppLaunch", "true");
            System.setProperty("app.shouldTerminateApp", "true");
            XCUITestOptions overridden = DriverFactory.buildOptions("");
            Assert.assertEquals(overridden.getCapability("appium:noReset"), false);
            Assert.assertEquals(overridden.getCapability("appium:forceAppLaunch"), true);
            Assert.assertEquals(overridden.getCapability("appium:shouldTerminateApp"), true);
        });
    }

    @Test public void rejectsInvalidWdaReuseConfigurationBeforeCreatingASession() {
        withProperties(Map.of("deviceName", "test-ipad", "bundleId", "test.app", "udid", "test-device",
                "platformName", "iOS", "wda.useNewWDA", "false", "app.noReset", "true",
                "wda.webDriverAgentUrl", "http://user:secret@127.0.0.1:8100/"), () -> {
            for (String url : java.util.List.of("http://user:secret@127.0.0.1:8100/",
                    "file:///tmp/wda", "http://127.0.0.1:8100/#fragment")) {
                System.setProperty("wda.webDriverAgentUrl", url);
                Exception error = Assert.expectThrows(IllegalArgumentException.class, () -> DriverFactory.buildOptions(""));
                Assert.assertTrue(error.getMessage().contains("wda.webDriverAgentUrl"));
                Assert.assertFalse(error.getMessage().contains("secret"));
            }
            System.setProperty("wda.webDriverAgentUrl", "http://127.0.0.1:8100/");
            System.setProperty("wda.useNewWDA", "true");
            Assert.expectThrows(IllegalArgumentException.class, () -> DriverFactory.buildOptions(""));
            System.setProperty("wda.useNewWDA", "false");
            System.setProperty("app.noReset", "invalid");
            Assert.expectThrows(IllegalArgumentException.class, () -> DriverFactory.buildOptions(""));
        });
    }

    private static void withProperties(Map<String, String> values, Runnable check) {
        Map<String, String> previous = new HashMap<>();
        values.forEach((key, value) -> { previous.put(key, System.getProperty(key)); System.setProperty(key, value); });
        try { check.run(); }
        finally {
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key); else System.setProperty(key, value);
            });
        }
    }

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

    @Test public void rejectsUnauthorizedUiAccessAndClosesCandidate() throws Exception {
        StubExecutor executor = new StubExecutor();
        executor.failUiAccess = true;
        try {
            IllegalStateException error = Assert.expectThrows(IllegalStateException.class,
                    () -> DriverFactory.createSession(() -> new IOSDriver(executor, new XCUITestOptions())));
            Assert.assertTrue(error.getMessage().contains("XCTEST_AUTHORIZATION_DENIED"));
            Assert.assertNull(DriverFactory.getDriver());
            Assert.assertEquals(executor.quitCalls, 1);
        } finally { DriverFactory.quitDriver(); executor.client.close(); }
    }

    @Test public void rejectsMissingUiHierarchyWithinConfiguredBudget() throws Exception {
        StubExecutor executor = new StubExecutor();
        executor.emptyHierarchy = true;
        try {
            withProperties(Map.of("wda.health.timeout.seconds", "1"), () -> {
                Assert.expectThrows(IllegalStateException.class,
                        () -> DriverFactory.createSession(() -> new IOSDriver(executor, new XCUITestOptions())));
                Assert.assertNull(DriverFactory.getDriver());
                Assert.assertEquals(executor.quitCalls, 1);
            });
        } finally { DriverFactory.quitDriver(); executor.client.close(); }
    }

    @Test public void classifiesNestedPairingErrors() {
        Assert.assertEquals(DriverFactory.startupFailure(new IllegalStateException("startup",
                new WebDriverException("Unexpected data: InvalidHostID"))), "DEVICE_PAIRING_INVALID");
    }

    @Test public void authorizationRecoveryRetriesOnlyOnceAndPublishesHealthyDriver() throws Exception {
        StubExecutor executor = new StubExecutor();
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        var restarts = new java.util.concurrent.atomic.AtomicInteger();
        try {
            DriverFactory.createWithRecovery(() -> {
                if (attempts.incrementAndGet() == 1) throw new WebDriverException("Code=41");
                return new IOSDriver(executor, new XCUITestOptions());
            }, restarts::incrementAndGet, true);
            Assert.assertNotNull(DriverFactory.requireDriver());
            Assert.assertEquals(attempts.get(), 2);
            Assert.assertEquals(restarts.get(), 1);
        } finally { DriverFactory.quitDriver(); executor.client.close(); }
    }

    @Test public void failedRecoveryIsBoundedAndPreservesInitialFailure() {
        var attempts = new java.util.concurrent.atomic.AtomicInteger();
        var restarts = new java.util.concurrent.atomic.AtomicInteger();
        IllegalStateException error = Assert.expectThrows(IllegalStateException.class,
                () -> DriverFactory.createWithRecovery(() -> {
                    attempts.incrementAndGet();
                    throw new WebDriverException("Code=41");
                }, restarts::incrementAndGet, true));
        Assert.assertEquals(attempts.get(), 2);
        Assert.assertEquals(restarts.get(), 1);
        Assert.assertEquals(error.getSuppressed().length, 1);
        Assert.assertNull(DriverFactory.getDriver());
    }

    @Test public void pairingFailuresAndDisabledRecoveryDoNotRestartRunner() {
        for (String message : java.util.List.of("InvalidHostID", "Code=41")) {
            var attempts = new java.util.concurrent.atomic.AtomicInteger();
            Assert.expectThrows(IllegalStateException.class,
                    () -> DriverFactory.createWithRecovery(() -> {
                        attempts.incrementAndGet();
                        throw new WebDriverException(message);
                    }, () -> { throw new AssertionError("Must not restart"); }, !message.equals("Code=41")));
            Assert.assertEquals(attempts.get(), 1);
        }
    }

    /** In-memory protocol stub: no socket, Appium process, simulator or physical device. */
    private static final class StubExecutor extends HttpCommandExecutor {
        boolean failTimeout;
        boolean failQuit;
        boolean failUiAccess;
        boolean emptyHierarchy;
        int quitCalls;
        StubExecutor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        @Override public Response execute(Command command) {
            if (command.getName().equals("findElements") && failUiAccess)
                throw new WebDriverException("Code=41 Not authorized for performing UI testing actions.");
            if (command.getName().equals("setTimeout") && failTimeout) throw new WebDriverException("simulated timeout failure");
            if (command.getName().equals("quit")) {
                quitCalls++;
                if (failQuit) throw new WebDriverException("simulated quit failure");
            }
            Response response = new Response();
            response.setSessionId("stub-session");
            response.setStatus(0);
            response.setState("success");
            response.setValue(switch (command.getName()) {
                case "newSession" -> Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
                case "findElements" -> emptyHierarchy ? java.util.List.of()
                        : java.util.List.of(Map.of("element-6066-11e4-a52e-4f735466cecf", "application"));
                case "screenshot" -> java.util.Base64.getEncoder().encodeToString(new byte[]{1, 2, 3});
                default -> null;
            });
            return response;
        }
    }
}
