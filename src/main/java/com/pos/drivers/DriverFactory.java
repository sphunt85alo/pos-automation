package com.pos.drivers;

import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import io.appium.java_client.ios.options.wda.XcodeCertificate;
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
        createSession(() -> new IOSDriver(serverUrl, options));
    }

    static synchronized void createSession(Supplier<IOSDriver> createDriver) {
        if (driver != null) throw new IllegalStateException("An iOS session is already active; concurrent suites require separate JVMs");
        IOSDriver candidate = null;
        try {
            candidate = createDriver.get();
            candidate.manage().timeouts().implicitlyWait(Duration.ZERO);
            driver = candidate;
            LOG.log(System.Logger.Level.INFO, "iOS driver initialized");
        } catch (RuntimeException initializationError) {
            if (candidate != null) {
                try { candidate.quit(); }
                catch (RuntimeException cleanupError) { initializationError.addSuppressed(cleanupError); }
            }
            throw new IllegalStateException("Failed to initialize iOS driver; verify device, Appium and WDA configuration", initializationError);
        }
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
                // Preserve the current behavior: leave the successful sale on Home after quitting.
                .setShouldTerminateApp(false)
                .setWdaLaunchTimeout(ConfigManager.timeout("wda.launch.timeout.seconds", 60));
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
