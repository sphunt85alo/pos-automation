package com.pos.mobile;

import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.remote.RemoteWebElement;
import java.util.Map;
import java.util.Objects;
import java.util.List;
import io.appium.java_client.AppiumBy;

/** Native gestures for controls whose accessible child does not handle a normal click. */
public final class IosGestures {
    private final IOSDriver driver;

    public IosGestures(IOSDriver driver) { this.driver = Objects.requireNonNull(driver); }

    public void tap(int x, int y) {
        Dimension window = driver.manage().window().getSize();
        if (x < 0 || y < 0 || x >= window.getWidth() || y >= window.getHeight())
            throw new IllegalArgumentException("Tap target lies outside the current application window");
        driver.executeScript("mobile: tap", Map.of("x", x, "y", y));
    }

    public void tapCenter(WebElement element) {
        Rectangle bounds = element.getRect();
        tap(bounds.getX() + bounds.getWidth() / 2, bounds.getY() + bounds.getHeight() / 2);
    }

    public void scrollTo(WebElement element) {
        if (!(element instanceof RemoteWebElement remote))
            throw new IllegalArgumentException("Native scrolling requires a remote element");
        driver.executeScript("mobile: scrollToElement", Map.of("elementId", remote.getId()));
    }

    /** Tap one observed action inside the native keyboard, in caller preference order. */
    public boolean tapKeyboardAction(WebElement keyboard, List<String> actions) {
        Objects.requireNonNull(keyboard, "Native keyboard");
        for (String action : actions) {
            String escaped = IosLocators.escapePredicateValue(action);
            var matches = keyboard.findElements(AppiumBy.iOSNsPredicateString(
                            "type == 'XCUIElementTypeButton' AND (name ==[c] '" + escaped
                                    + "' OR label ==[c] '" + escaped + "')"))
                    .stream().filter(WebElement::isDisplayed).filter(WebElement::isEnabled).toList();
            if (matches.size() > 1) throw new IllegalStateException("Keyboard action is ambiguous: " + action);
            if (!matches.isEmpty()) {
                matches.getFirst().click();
                return true;
            }
        }
        return false;
    }
}
