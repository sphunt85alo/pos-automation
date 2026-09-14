package com.pos.drivers;

import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import java.net.URL;
import java.time.Duration;

public class DriverFactory {

    private static IOSDriver driver;

    public static synchronized void initializeDriver(String udidParam) {
        if (driver == null) {
            try {
                // Read UDID: Prioritize testng.xml parameter, fallback to config.properties
                String udid = (udidParam != null && !udidParam.trim().isEmpty())
                        ? udidParam
                        : ConfigManager.getProperty("udid");

                XCUITestOptions options = new XCUITestOptions()
                        .setPlatformName(ConfigManager.getProperty("platformName"))
                        .setDeviceName(ConfigManager.getProperty("deviceName"))
                        .setUdid(udid)
                        .setBundleId(ConfigManager.getProperty("bundleId"))
                        .setAutomationName("XCUITest")
                        .setWdaLaunchTimeout(Duration.ofSeconds(60));

                String platformVersion = ConfigManager.getProperty("platformVersion", "");
                if (!platformVersion.isBlank()) {
                    options.setPlatformVersion(platformVersion);
                }

                driver = new IOSDriver(new URL(ConfigManager.getProperty("appium.server.url")), options);
                driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(10));

            } catch (Exception e) {
                throw new RuntimeException("Failed to initialize iOS Driver for Suite", e);
            }
        }
    }

    public static synchronized IOSDriver getDriver() {
        return driver;
    }

    public static synchronized void quitDriver() {
        if (driver != null) {
            driver.quit();
            driver = null;
        }
    }
}
