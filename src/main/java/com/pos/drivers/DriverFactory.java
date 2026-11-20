package com.pos.drivers;

import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import io.appium.java_client.ios.options.wda.XcodeCertificate;
import io.appium.java_client.AppiumBy;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.support.ui.WebDriverWait;
import java.net.URL;
import java.time.Duration;
import java.util.function.Supplier;

/** One suite-owned session per JVM. Parallel use is deliberately rejected by the suite lifecycle. */
public final class DriverFactory {
    private static final System.Logger LOG = System.getLogger(DriverFactory.class.getName());
    private static IOSDriver driver;

    private DriverFactory() { }

    /** Compatibility entry point for callers managing their own Appium server. */
    public static void initializeDriver(String udid) {
        initializeDriver(udid, AppiumServer.parseUrl(ConfigManager.require("appium.server.url")));
    }

    public static synchronized void initializeDriver(String udid, URL serverUrl) {
        XCUITestOptions options = buildOptions(udid);
        boolean recover = ConfigManager.getBoolean("wda.restartOnAuthorizationFailure", true)
                && !Boolean.TRUE.equals(options.getCapability("appium:useNewWDA"))
                && options.getCapability("appium:webDriverAgentUrl") == null;
        createWithRecovery(() -> new IOSDriver(serverUrl, options),
                () -> WdaRunnerRecovery.restart(String.valueOf(options.getCapability("appium:udid"))), recover);
    }

    static synchronized void createWithRecovery(Supplier<IOSDriver> createDriver, Runnable restart, boolean enabled) {
        try {
            createSession(createDriver);
        } catch (IllegalStateException firstError) {
            if (!enabled || !startupFailure(firstError).equals("XCTEST_AUTHORIZATION_DENIED")) throw firstError;
            LOG.log(System.Logger.Level.WARNING,
                    "XCTest authorization failed; restarting the installed WDA runner once without reinstalling");
            try {
                restart.run();
                createSession(createDriver);
            } catch (RuntimeException retryError) {
                retryError.addSuppressed(firstError);
                throw retryError;
            }
        }
    }

    static synchronized void createSession(Supplier<IOSDriver> createDriver) {
        if (driver != null) throw new IllegalStateException("An iOS session is already active; concurrent suites require separate JVMs");
        IOSDriver candidate = null;
        try {
            candidate = createDriver.get();
            candidate.manage().timeouts().implicitlyWait(Duration.ZERO);
            verifyUiAccess(candidate);
            driver = candidate;
            LOG.log(System.Logger.Level.INFO, "iOS driver initialized");
        } catch (RuntimeException initializationError) {
            if (candidate != null) {
                try { candidate.quit(); }
                catch (RuntimeException cleanupError) { initializationError.addSuppressed(cleanupError); }
            }
            throw new IllegalStateException("Failed to initialize iOS driver ["
                    + startupFailure(initializationError) + "]; "
                    + "verify device authorization, pairing and WDA lifecycle. No automatic reinstall was attempted.", initializationError);
        }
    }

    /** A responsive WDA /status endpoint alone does not establish XCTest authorization. */
    static void verifyUiAccess(IOSDriver candidate) {
        new WebDriverWait(candidate, ConfigManager.timeout("wda.health.timeout.seconds", 10)).until(ignored -> {
            try {
                return !candidate.findElements(AppiumBy.className("XCUIElementTypeApplication")).isEmpty()
                        && candidate.getScreenshotAs(OutputType.BYTES).length > 0;
            } catch (WebDriverException error) {
                // In particular, do not let WebDriverWait swallow authorization errors
                // wrapped in NoSuchElementException by a device/driver version.
                throw new IllegalStateException("WDA UI access check failed [" + startupFailure(error) + "]", error);
            }
        });
        LOG.log(System.Logger.Level.INFO, "WDA UI hierarchy and screenshot access verified");
    }

    static String startupFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            String message = String.valueOf(cause.getMessage());
            if (message.contains("InvalidHostID")) return "DEVICE_PAIRING_INVALID";
            if (message.contains("Code=41") || message.contains("Not authorized for performing UI testing actions"))
                return "XCTEST_AUTHORIZATION_DENIED";
        }
        return "WDA_STARTUP_OR_UI_ACCESS_FAILED";
    }

    static XCUITestOptions buildOptions(String udidParam) {
        String udid = udidParam == null || udidParam.isBlank() ? ConfigManager.require("udid") : udidParam.trim();
        String platform = ConfigManager.getProperty("platformName", "iOS");
        if (!platform.equalsIgnoreCase("iOS")) throw new IllegalArgumentException("This framework requires platformName=iOS");
        XCUITestOptions options = new XCUITestOptions()
                .setPlatformName(platform)
                .setDeviceName(ConfigManager.require("deviceName"))
                .setUdid(udid)
                .setBundleId(ConfigManager.require("bundleId"))
                .setAutomationName("XCUITest")
                // Preserve app state between runs; the suite still owns and closes its driver session.
                .setShouldTerminateApp(ConfigManager.getBoolean("app.shouldTerminateApp", false))
                .setWdaLaunchTimeout(ConfigManager.timeout("wda.launch.timeout.seconds", 60));
        options.setCapability("appium:noReset", ConfigManager.getBoolean("app.noReset", true));
        options.setCapability("appium:forceAppLaunch", ConfigManager.getBoolean("app.forceAppLaunch", false));
        boolean useNewWda = ConfigManager.getBoolean("wda.useNewWDA", false);
        options.setCapability("appium:useNewWDA", useNewWda);
        options.setCapability("appium:showXcodeLog", ConfigManager.getBoolean("wda.showXcodeLog", false));
        // Keep native idle waits configurable for POS screens with continuous activity.
        // Page objects still wait explicitly for each required UI state.
        if (ConfigManager.getProperty("wda.idle.timeout.seconds") != null)
            options.setCapability("appium:waitForIdleTimeout",
                    ConfigManager.positiveInt("wda.idle.timeout.seconds", 10));
        String wdaUrl = ConfigManager.getProperty("wda.webDriverAgentUrl", "").trim();
        if (!wdaUrl.isEmpty()) {
            if (useNewWda)
                throw new IllegalArgumentException("wda.webDriverAgentUrl requires wda.useNewWDA=false");
            options.setCapability("appium:webDriverAgentUrl",
                    AppiumServer.parseUrl(wdaUrl, "wda.webDriverAgentUrl").toExternalForm());
        }
        String platformVersion = ConfigManager.getProperty("platformVersion", "");
        if (!platformVersion.isBlank()) options.setPlatformVersion(platformVersion);
        String xcodeOrgId = ConfigManager.getProperty("xcodeOrgId", "");
        if (!xcodeOrgId.isBlank()) {
            options.setXcodeCertificate(new XcodeCertificate(xcodeOrgId,
                            ConfigManager.getProperty("xcodeSigningId", "Apple Development")))
                    .setUpdatedWdaBundleId(ConfigManager.getProperty("updatedWDABundleId",
                            "com.shashankkondoor.posautomation.WebDriverAgentRunner"))
                    .setAllowProvisioningDeviceRegistration(ConfigManager.getBoolean("wda.allow.device.registration", true));
        }
        optionalPort(options, "wda.local.port", "appium:wdaLocalPort");
        optionalPort(options, "wda.mjpeg.port", "appium:mjpegServerPort");
        String derivedData = ConfigManager.getProperty("wda.derivedDataPath", "");
        if (!derivedData.isBlank()) options.setCapability("appium:derivedDataPath", derivedData);
        return options;
    }

    private static void optionalPort(XCUITestOptions options, String key, String capability) {
        if (ConfigManager.getProperty(key) == null) return;
        int port = ConfigManager.positiveInt(key, 1);
        if (port > 65535) throw new IllegalArgumentException(key + " must be <= 65535");
        options.setCapability(capability, port);
    }

    public static synchronized IOSDriver getDriver() { return driver; }

    public static synchronized IOSDriver requireDriver() {
        if (driver == null || driver.getSessionId() == null) throw new IllegalStateException("No active iOS driver session");
        return driver;
    }

    public static synchronized void quitDriver() {
        IOSDriver current = driver;
        driver = null;
        if (current != null) {
            current.quit();
            LOG.log(System.Logger.Level.INFO, "iOS driver closed");
        }
    }
}
