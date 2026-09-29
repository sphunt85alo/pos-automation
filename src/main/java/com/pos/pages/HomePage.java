package com.pos.pages;

import io.appium.java_client.AppiumBy;
import com.pos.mobile.IosLocators;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.List;
import java.util.Locale;

public class HomePage extends BasePage {

    private static final By ADD_CUSTOMER = AppiumBy.accessibilityId("Add Customer");
    private static final By OPEN_SEARCH = AppiumBy.accessibilityId("Component.SearchBar");
    private static final By SEARCH_INPUT = AppiumBy.iOSClassChain(
            "**/XCUIElementTypeOther[`name == 'Component.SearchBar'`]/**/XCUIElementTypeSearchField");
    private static final By CLOSE_SEARCH =
            AppiumBy.accessibilityId("Component.SearchBar.Text.CancelSearchIconLeft");
    private static final By PRODUCTS =
            AppiumBy.accessibilityId("Component.SegmentedControl.Segment.products");
    private static final By PRODUCTS_TAB_SELECTED =
            AppiumBy.accessibilityId("Search for products, orders, or customers");
    private static final By PRODUCTS_ADDED_TO_CART = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND name BEGINSWITH 'Screen.Cart.cartLineItem-'");
    private static final By CHECKOUT = AppiumBy.accessibilityId("Screen.Cart.CheckoutButton");

    private String lastAddedProductName;
    private String lastAddedSku;

    public HomePage(IOSDriver driver) {
        super(driver);
    }

    public void openAddCustomer() {
        clickElement(ADD_CUSTOMER);
    }

    /** @deprecated Use openAddCustomer(). */
    @Deprecated
    public void enterAddCustomerTitle() { openAddCustomer(); }

    public void addProductBySku(String sku) {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU must not be blank");
        }

        clickElement(OPEN_SEARCH);
        findElement(PRODUCTS);

        if (!isVisible(PRODUCTS_TAB_SELECTED)) {
            clickElement(PRODUCTS);
        }

        sendKeys(SEARCH_INPUT, sku);
        By matchingSku = IosLocators.buttonContaining(sku);
        WebElement matchingResult = wait.until(
                ExpectedConditions.elementToBeClickable(matchingSku));

        String resultName = matchingResult.getAttribute("name");
        String productName = extractProductName(resultName);
        matchingResult.click();
        findElements(PRODUCTS_ADDED_TO_CART);
        lastAddedProductName = productName;
        lastAddedSku = sku;

        if (isVisible(CLOSE_SEARCH)) {
            clickElement(CLOSE_SEARCH);
            wait.until(ExpectedConditions.invisibilityOfElementLocated(SEARCH_INPUT));
        }
    }

    /** Opens the most recently added cart line. */
    public void openCartItem(String sku) {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU must not be blank");
        }

        if (!sku.equals(lastAddedSku)) {
            throw new IllegalStateException("openCartItem requires the SKU most recently added by this page");
        }

        By cartProductTitle = lastAddedProductName == null
                ? null
                : AppiumBy.iOSNsPredicateString(
                        "visible == 1 AND (type == 'XCUIElementTypeStaticText' "
                                + "OR type == 'XCUIElementTypeButton') AND (name CONTAINS[c] '"
                                + escapePredicateValue(lastAddedProductName)
                                + "' OR label CONTAINS[c] '"
                                + escapePredicateValue(lastAddedProductName) + "')");
        List<WebElement> matchingTitles = cartProductTitle == null
                ? List.of()
                : visibleElements(cartProductTitle);

        List<WebElement> cartLines = findElements(PRODUCTS_ADDED_TO_CART);
        // The accessibility hierarchy does not reliably nest title nodes under cart rows.
        // Scope by native row bounds so a product-search result cannot be tapped instead.
        List<WebElement> matchingLines = cartLines.stream()
                .filter(line -> matchingTitles.stream().anyMatch(title -> containsCenter(line, title)))
                .toList();
        if (matchingLines.size() > 1) {
            throw new IllegalStateException("Multiple cart rows match the product; a SKU-specific accessibility ID is required");
        }
        if (matchingLines.size() == 1) {
            WebElement row = matchingLines.getFirst();
            List<WebElement> titlesInRow = matchingTitles.stream().filter(title -> containsCenter(row, title)).toList();
            // Preserve the existing last-title target, now restricted to the identified row.
            gestures.tapCenter(titlesInRow.getLast());
        } else {
            if (cartLines.size() != 1) {
                throw new IllegalStateException("Cannot identify the requested product among multiple cart lines");
            }
            Rectangle bounds = cartLines.getFirst().getRect();
            int productContentX = bounds.getX() + Math.max(1, bounds.getWidth() * 2 / 3);
            int productContentY = bounds.getY() + Math.max(1, bounds.getHeight() / 2);
            gestures.tap(productContentX, productContentY);
        }
    }

    private static boolean containsCenter(WebElement row, WebElement title) {
        Rectangle outer = row.getRect();
        Rectangle inner = title.getRect();
        int x = inner.getX() + inner.getWidth() / 2;
        int y = inner.getY() + inner.getHeight() / 2;
        return x >= outer.getX() && x < outer.getX() + outer.getWidth()
                && y >= outer.getY() && y < outer.getY() + outer.getHeight();
    }

    private String extractProductName(String resultName) {
        if (resultName == null || resultName.isBlank()) {
            return null;
        }

        int variantSeparator = resultName.indexOf(", ");
        return variantSeparator < 0
                ? resultName
                : resultName.substring(0, variantSeparator);
    }

    /** Kept for callers that have not yet migrated to the clearer method name. */
    @Deprecated
    public void openProduct(String sku) {
        addProductBySku(sku);
    }

    public void proceedToCheckout() {
        findElements(PRODUCTS_ADDED_TO_CART);
        clickElement(CHECKOUT);
    }

    /** Returns whether the cart contains a visible customer row for the email. */
    public boolean customerAddedToCart(String customerEmail) {
        if (customerEmail == null || customerEmail.isBlank()) {
            throw new IllegalArgumentException("Customer email must not be blank");
        }

        String normalizedEmail = customerEmail.toLowerCase(Locale.ROOT);
        By matchingCustomer = IosLocators.buttonContaining(customerEmail);
        try {
            return wait.until(ignored -> driver.findElements(matchingCustomer).stream()
                    .filter(WebElement::isDisplayed)
                    .map(customer -> customer.getAttribute("name"))
                    .anyMatch(customerName -> customerName != null
                            && customerName.toLowerCase(Locale.ROOT).contains(normalizedEmail)));
        } catch (TimeoutException timeout) {
            return false;
        }
    }
}
