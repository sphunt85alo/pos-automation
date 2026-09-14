package com.pos.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

public class BasePage {

    protected IOSDriver driver;
    protected WebDriverWait wait;

    public BasePage(IOSDriver driver) {
        this.driver = driver;
        this.wait = new WebDriverWait(driver, Duration.ofSeconds(10));
    }

    protected void implicitWait() {
        driver.manage().timeouts().implicitlyWait(Duration.ofSeconds(10));
    }

    // ==========================================
    // XPath Specific Helper Methods
    // ==========================================

    /** Find a single visible element using XPath */
    protected WebElement findElement(String xpath) {
        return wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath(xpath)));
    }

    /** Find a list of visible elements using XPath */
    protected List<WebElement> findElements(String xpath) {
        wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xpath)));
        return driver.findElements(By.xpath(xpath));
    }

    /** Click an element located specifically by XPath */
    protected void clickElement(String xpath) {
        wait.until(ExpectedConditions.elementToBeClickable(By.xpath(xpath))).click();
    }

    /** Type text into an element located by XPath */
    protected void sendKeysByXPath(String xpath, String text) {
        WebElement element = findElement(xpath);
        element.clear();
        element.sendKeys(text);
    }

    /** Get text from a visible element located by XPath */
    protected String getText(String xpath) {
        return findElement(xpath).getText();
    }

    /**
     * Returns whether at least one visible element matches the XPath.
     * Unlike {@link #findElement(String)}, this method does not throw when the
     * element is not present on the current screen.
     */
    protected boolean isElementPresent(String xpath) {
        return driver.findElements(By.xpath(xpath)).stream().anyMatch(WebElement::isDisplayed);
    }

    // ==========================================
    // Dynamic Locator Builders (Useful for POS Items/Tables)
    // ==========================================

    /** Helper for dynamic XPath strings (e.g., finding a item row by SKU or text) */
    protected By getXPathByText(String text) {
        return By.xpath("//*[@label='" + text + "' or @name='" + text + "' or @value='" + text + "']");
    }

    /** Click an element dynamically by its visible text or label */
    protected void clickByText(String text) {
        wait.until(
                ExpectedConditions.elementToBeClickable(getXPathByText(text))
        ).click();
    }
}
