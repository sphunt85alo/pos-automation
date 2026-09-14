package com.pos.tests;

import com.pos.drivers.DriverFactory;
import com.pos.listeners.TestListener;
import com.pos.utils.ConfigManager;
import io.appium.java_client.service.local.AppiumDriverLocalService;
import io.appium.java_client.service.local.AppiumServiceBuilder;
import org.testng.annotations.AfterSuite;
import org.testng.annotations.BeforeSuite;
import org.testng.annotations.Listeners;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;

import java.util.Map;

@Listeners(TestListener.class)
public class BaseTest {

    private AppiumDriverLocalService appiumService;

    @BeforeSuite
    @Parameters({"udid"})
    public void setUpSuite(@Optional("") String udid) {
        startAppiumServer();
        DriverFactory.initializeDriver(udid);
    }

    @AfterSuite(alwaysRun = true)
    public void tearDownSuite() {
        try {
            DriverFactory.quitDriver();
        } finally {
            stopAppiumServer();
        }
    }

    public void resetApp() {
        // Terminate and relaunch the POS application between tests.
        String bundleId = ConfigManager.getProperty("bundleId");
        if (bundleId == null || bundleId.isBlank()) {
            throw new IllegalStateException("Missing bundleId in config.properties");
        }

        //DriverFactory.getDriver().terminateApp(bundleId);
        DriverFactory.getDriver().executeScript("mobile: clearApp", Map.of("bundleId", bundleId));
        DriverFactory.getDriver().activateApp(bundleId);
    }

    private void startAppiumServer() {
        appiumService = new AppiumServiceBuilder()
                .usingAnyFreePort()
                .build();
        appiumService.start();

        if (!appiumService.isRunning()) {
            throw new IllegalStateException("Appium server did not start");
        }

        System.setProperty("appium.server.url", appiumService.getUrl().toString());
    }

    private void stopAppiumServer() {
        if (appiumService != null && appiumService.isRunning()) {
            appiumService.stop();
        }
    }
}
