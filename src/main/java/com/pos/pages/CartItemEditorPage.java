package com.pos.pages;

import io.appium.java_client.AppiumBy;
import com.pos.mobile.IpadCheckoutLayout;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.List;
import java.util.stream.Collectors;

/** Actions available after opening a product line from the cart. */
public class CartItemEditorPage extends BasePage {

    // This is the only remaining XPath fallback: some app versions expose
    // "Quantity" only as static text nested under its tappable parent.
    private static final By QUANTITY_ROW = By.xpath(
            "(//XCUIElementTypeButton["
                    + "contains(@name, 'Quantity') or contains(@label, 'Quantity')"
                    + "] | //XCUIElementTypeStaticText["
                    + "@name='Quantity' or @label='Quantity'"
                    + "]/ancestor::XCUIElementTypeButton[1])[1]");

    private static final By INCREASE_QUANTITY = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND ("
                    + "name == 'Component.QuantitySelector.IncrementButton' "
                    + "OR name == 'Component.Stepper.IncrementButton' "
                    + "OR name == 'Increase quantity' OR label == 'Increase quantity' "
                    + "OR name == 'Increment' OR label == 'Increment' "
                    + "OR name == '+' OR label == '+')");

    private static final By SAVE_CHANGES = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND ("
                    + "name IN {'Done', 'Save', 'Update', 'Apply'} "
                    + "OR label IN {'Done', 'Save', 'Update', 'Apply'})");

    public CartItemEditorPage(IOSDriver driver) {
        super(driver);
    }

    public void increaseQuantity(int additionalQuantity) {
        if (additionalQuantity < 0) {
            throw new IllegalArgumentException("Additional quantity must not be negative");
        }
        if (additionalQuantity == 0) {
            return;
        }

        // Some POS versions expose the stepper on the editor; others first
        // require opening the Quantity row. Wait for either form so a screen
        // transition is not mistaken for a missing control.
        By availableControl;
        try {
            availableControl = wait.until(ignored -> {
                if (isVisible(INCREASE_QUANTITY)) {
                    return INCREASE_QUANTITY;
                }
                return isVisible(QUANTITY_ROW) ? QUANTITY_ROW : null;
            });
        } catch (TimeoutException timeout) {
            throw new IllegalStateException(
                    "The cart item editor did not expose a quantity control. "
                            + "Visible buttons: " + visibleButtonNames(), timeout);
        }

        if (availableControl == QUANTITY_ROW) {
            clickElement(QUANTITY_ROW);
        }

        for (int click = 0; click < additionalQuantity; click++) {
            clickElement(INCREASE_QUANTITY);
        }
    }

    public void dismissEditor() {
        if (isVisible(SAVE_CHANGES)) {
            List<WebElement> saveButtons = visibleElements(SAVE_CHANGES).stream()
                    .filter(WebElement::isEnabled).toList();
            if (saveButtons.size() != 1) {
                throw new IllegalStateException("Expected one enabled editor Save/Done control; found " + saveButtons.size());
            }
            WebElement saveButton = saveButtons.getFirst();
            saveButton.click();
            wait.until(ExpectedConditions.or(ExpectedConditions.stalenessOf(saveButton),
                    ExpectedConditions.invisibilityOf(saveButton)));
            return;
        }

        // The current Shopify POS cart-item tray applies stepper changes
        // immediately and has no Save/Done button. Tap the cart header above
        // the tray to dismiss it so the Checkout button becomes accessible.
        logger.log(System.Logger.Level.DEBUG, "Using iPad cart-header dismissal fallback");
        tap(IpadCheckoutLayout.cartHeader(driver.manage().window().getSize()));

        try {
            wait.until(ExpectedConditions.invisibilityOfElementLocated(
                    INCREASE_QUANTITY));
        } catch (TimeoutException timeout) {
            throw new IllegalStateException(
                    "The cart item editor remained open after tapping outside it. "
                            + "Visible buttons: " + visibleButtonNames(), timeout);
        }
    }

    private String visibleButtonNames() {
        List<String> names = driver.findElements(By.className("XCUIElementTypeButton")).stream()
                .filter(WebElement::isDisplayed)
                .map(button -> {
                    String name = button.getAttribute("name");
                    return name == null || name.isBlank()
                            ? button.getAttribute("label")
                            : name;
                })
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .collect(Collectors.toList());
        return names.toString();
    }
}
