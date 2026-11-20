package com.pos.pages;

import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

/** Customer field interactions and navigation use independent wait budgets. */
public abstract class CustomerPage extends BasePage {
    protected final WebDriverWait screenWait;

    protected CustomerPage(IOSDriver driver) {
        super(driver, "wait.customer.field.seconds", 5);
        screenWait = new WebDriverWait(driver, ConfigManager.timeout("wait.customer.screen.seconds", 15));
        screenWait.ignoring(StaleElementReferenceException.class);
    }

    protected void waitForScreen(By marker, String screen) {
        screenWait.withMessage("Customer screen did not become ready: " + screen)
                .until(ExpectedConditions.visibilityOfElementLocated(marker));
    }

    protected void waitForScreenToClose(By marker) {
        screenWait.withMessage("Customer screen did not close: " + marker)
                .until(ExpectedConditions.invisibilityOfElementLocated(marker));
    }
}
