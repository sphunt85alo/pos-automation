package com.pos.pages;

import com.pos.mobile.IosGestures;
import com.pos.mobile.IosLocators;
import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Point;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import java.util.List;
import java.util.Objects;

public abstract class BasePage {
    protected final IOSDriver driver;
    protected final WebDriverWait wait;
    protected final IosGestures gestures;
    protected final System.Logger logger = System.getLogger(getClass().getName());

    protected BasePage(IOSDriver driver) {
        this(driver, "wait.element.seconds", 10);
    }

    protected BasePage(IOSDriver driver, String timeoutKey, int defaultSeconds) {
        this.driver = Objects.requireNonNull(driver, "A page requires an initialized iOS driver");
        this.wait = new WebDriverWait(driver, ConfigManager.timeout(timeoutKey, defaultSeconds));
        // Retry observations of a rebuilding native tree, never repeat a mutating click/type operation.
        this.wait.ignoring(StaleElementReferenceException.class);
        this.gestures = new IosGestures(driver);
    }

    protected WebElement findElement(By locator) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(locator));
    }

    protected List<WebElement> findElements(By locator) {
        return wait.until(ignored -> {
            List<WebElement> visible = visibleElements(locator);
            return visible.isEmpty() ? null : visible;
        });
    }

    protected List<WebElement> visibleElements(By locator) {
        return driver.findElements(locator).stream().filter(WebElement::isDisplayed).toList();
    }

    protected void clickElement(By locator) {
        wait.until(ExpectedConditions.elementToBeClickable(locator)).click();
    }

    protected void sendKeys(By locator, String text) {
        Objects.requireNonNull(text, "Input text");
        WebElement element = wait.until(ExpectedConditions.elementToBeClickable(locator));
        element.clear();
        element.sendKeys(text);
    }

    protected String getText(By locator) { return findElement(locator).getText(); }

    /** Immediate observation only; optional elements must not add hidden waits. */
    protected boolean isVisible(By locator) {
        try { return !visibleElements(locator).isEmpty(); }
        catch (StaleElementReferenceException changedTree) { return false; }
    }

    /** @deprecated This helper checks visibility, not just DOM presence. Use isVisible(). */
    @Deprecated
    protected boolean isElementPresent(By locator) { return isVisible(locator); }

    protected void waitUntilHidden(By locator) {
        wait.until(ExpectedConditions.invisibilityOfElementLocated(locator));
    }

    protected void tap(Point point) { gestures.tap(point.getX(), point.getY()); }

    protected String escapePredicateValue(String value) { return IosLocators.escapePredicateValue(value); }

    protected By getLocatorByText(String text) {
        String escaped = escapePredicateValue(text);
        return io.appium.java_client.AppiumBy.iOSNsPredicateString(
                "label == '" + escaped + "' OR name == '" + escaped + "' OR value == '" + escaped + "'");
    }
}
