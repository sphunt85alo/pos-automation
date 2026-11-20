package com.pos.tests;

import com.pos.drivers.AppiumServer;
import com.pos.drivers.DriverFactory;
import io.appium.java_client.AppiumBy;
import org.openqa.selenium.OutputType;
import org.testng.Assert;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/** Explicitly selected by the recovery command; does not create or edit customers. */
public class WdaSessionCheck {
    private final AppiumServer server = new AppiumServer();

    @BeforeClass
    public void openSession() {
        DriverFactory.initializeDriver(null, server.start());
    }

    @Test
    public void canInspectApplicationAndCaptureScreenshot() {
        var driver = DriverFactory.requireDriver();
        Assert.assertFalse(driver.findElements(AppiumBy.className("XCUIElementTypeApplication")).isEmpty(),
                "WDA must expose the application hierarchy");
        Assert.assertTrue(driver.getScreenshotAs(OutputType.BYTES).length > 0,
                "WDA must be authorized to capture the application");
    }

    @AfterClass(alwaysRun = true)
    public void closeSession() {
        try { DriverFactory.quitDriver(); }
        finally { server.close(); }
    }
}
