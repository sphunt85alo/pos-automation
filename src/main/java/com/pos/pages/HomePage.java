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
import java.util.regex.Pattern;

public class HomePage extends BasePage {

    private static final By ADD_CUSTOMER = AppiumBy.accessibilityId("Add Customer");
    private static final By OPEN_SEARCH = AppiumBy.accessibilityId("Component.SearchBar");
    private static final By SEARCH_INPUT = AppiumBy.iOSClassChain(
            "**/XCUIElementTypeOther[`name == 'Component.SearchBar'`]/**/XCUIElementTypeSearchField");
    private static final By CLOSE_SEARCH =
            AppiumBy.accessibilityId("Component.SearchBar.Text.CancelSearchIconLeft");
    private static final By PRODUCTS =
            AppiumBy.accessibilityId("Component.SegmentedControl.Segment.products");
    private static final By SEARCH_HOME = AppiumBy.accessibilityId("Screen.SearchHome");
    private static final By SEARCH_HOME_PRODUCTS = AppiumBy.accessibilityId("Screen.SearchHome.pills.products");
    private static final By SEARCH_HOME_INPUT = AppiumBy.accessibilityId("Screen.SearchHome.searchBar");
    private static final By SEARCH_HOME_CLOSE = AppiumBy.accessibilityId("Screen.SearchHome.closeButton");
    private static final By HOME = AppiumBy.accessibilityId("Component.AppNavigation.TabBar.NavUtility.lockScreen");
    private static final By OVERSELL_GUARD = AppiumBy.accessibilityId("Screen.SplitCartOversellGuard");
    private static final By OVERSELL_CLOSE = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND name == 'Component.ActionBar.PrimaryActionButton' AND label == 'Close'");
    private static final By SOLD_OUT = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeStaticText' AND label == 'Item is sold out in store'");
    private static final By PRODUCTS_ADDED_TO_CART = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND name BEGINSWITH 'Screen.Cart.cartLineItem-'");
    private static final By SUBTOTAL = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND label BEGINSWITH 'Subtotal,'");
    private static final Pattern SUBTOTAL_QUANTITY = Pattern.compile("\\b([0-9]+(?:,[0-9]{3})*) items?,");
    private static final By CHECKOUT = AppiumBy.accessibilityId("Screen.Cart.CheckoutButton");

    private final com.pos.mobile.ConfiguredLocators customerLocators =
            new com.pos.mobile.ConfiguredLocators("/locators/customer.properties");

    private String lastAddedProductName;
    private String lastAddedSku;
    private String expectedCartProduct;
    private boolean ownsSaleCart;

    private record ProductSearch(By products, By input, By close) { }
    private static final ProductSearch CURRENT_SEARCH = new ProductSearch(SEARCH_HOME_PRODUCTS, SEARCH_HOME_INPUT, SEARCH_HOME_CLOSE);
    private static final ProductSearch LEGACY_SEARCH = new ProductSearch(PRODUCTS, SEARCH_INPUT, CLOSE_SEARCH);

    public HomePage(IOSDriver driver) {
        super(driver);
    }

    public void openAddCustomer() {
        clickElement(ADD_CUSTOMER);
    }

    public void openAttachedCustomer(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Customer email must not be blank");
        attachedCustomerRow(email).findElement(IosLocators.buttonContaining(email)).click();
    }

    private WebElement attachedCustomerRow(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Customer email must not be blank");
        return customerScreenWait().until(ignored -> {
            List<WebElement> matches = visibleElements(customerLocators.get("customer.ui.cart.customerRow"))
                    .stream().filter(row -> row.findElements(IosLocators.buttonContaining(email)).stream()
                            .anyMatch(WebElement::isDisplayed)).toList();
            if (matches.size() > 1) throw new IllegalStateException("Multiple cart rows match the customer");
            return matches.isEmpty() ? null : matches.getFirst();
        });
    }

    /** Top-right trash clears the cart; only use it for a customer-only test cart. */
    public void deleteCustomerFromCart(String email) {
        attachedCustomerRow(email);
        if (!visibleElements(PRODUCTS_ADDED_TO_CART).isEmpty())
            throw new IllegalStateException("Cannot clear the customer test cart while it contains product rows");
        clearCart();
        waitUntilCustomerRemoved();
    }

    private void clearCart() {
        WebElement delete = customerScreenWait().until(ignored -> {
            List<WebElement> icons = driver.findElements(customerLocators.get("customer.ui.cart.delete"))
                    .stream().filter(WebElement::isDisplayed).filter(WebElement::isEnabled).toList();
            if (icons.size() > 1) throw new IllegalStateException("Top-right cart Clear cart icon is ambiguous");
            return icons.isEmpty() ? null : icons.getFirst();
        });
        delete.click();
    }

    public void claimEmptySaleCart() {
        findElement(HOME);
        if (!visibleElements(PRODUCTS_ADDED_TO_CART).isEmpty()
                || isVisible(customerLocators.get("customer.ui.cart.customerRow"))) {
            throw new IllegalStateException("The sale scenario requires an empty cart");
        }
        waitUntilSaleCartEmpty();
        ownsSaleCart = true;
        expectedCartProduct = null;
    }

    public void clearOwnedSaleCart(String email) {
        if (!ownsSaleCart) return;
        closeSearchIfOpen(CURRENT_SEARCH);
        closeSearchIfOpen(LEGACY_SEARCH);
        findElement(HOME);
        var customers = visibleElements(customerLocators.get("customer.ui.cart.customerRow"));
        var products = visibleElements(PRODUCTS_ADDED_TO_CART);
        if (customers.isEmpty() && products.isEmpty()) {
            waitUntilSaleCartEmpty();
            ownsSaleCart = false;
            return;
        }
        if (customers.size() != 1 || customers.getFirst().findElements(IosLocators.buttonContaining(email))
                .stream().noneMatch(WebElement::isDisplayed)) {
            throw new IllegalStateException("Unable to verify the test customer for cart cleanup");
        }
        if (!products.isEmpty() && (products.size() != 1 || !matchesCartProduct(products.getFirst()))) {
            throw new IllegalStateException("Unable to verify the test item for cart cleanup");
        }
        clearCart();
        waitUntilSaleCartEmpty();
        ownsSaleCart = false;
    }

    public void waitUntilSaleCartEmpty() {
        By addCustomer = customerLocators.get("customer.ui.cart.addCustomerRow");
        By customer = customerLocators.get("customer.ui.cart.customerRow");
        wait.withMessage("Expected an enabled Add Customer row, no products, and no attached customer")
                .until(ignored -> {
                    var addCustomerRows = visibleElements(addCustomer);
                    return addCustomerRows.size() == 1 && addCustomerRows.getFirst().isEnabled()
                            && visibleElements(PRODUCTS_ADDED_TO_CART).isEmpty()
                            && visibleElements(customer).isEmpty();
                });
    }

    public void waitForSaleCartQuantity(long expectedQuantity) {
        wait.withMessage("Expected the scenario's single cart line with quantity " + expectedQuantity)
                .until(ignored -> {
                    var rows = visibleElements(PRODUCTS_ADDED_TO_CART);
                    var subtotals = visibleElements(SUBTOTAL);
                    if (rows.size() != 1 || !matchesCartProduct(rows.getFirst()) || subtotals.size() != 1) return false;
                    String label = subtotals.getFirst().getAttribute("label");
                    if (label == null) return false;
                    var quantity = SUBTOTAL_QUANTITY.matcher(label);
                    return quantity.find() && quantity.group(1).replace(",", "").equals(Long.toString(expectedQuantity));
                });
    }

    public void waitUntilCustomerRemoved() {
        customerScreenWait().withMessage("Customer row must disappear and cart Add Customer row must return")
                .until(ignored -> visibleElements(customerLocators.get("customer.ui.cart.customerRow")).isEmpty()
                        && isVisible(customerLocators.get("customer.ui.cart.addCustomerRow")));
    }

    public void waitUntilReadyForCustomer() {
        customerScreenWait().until(ExpectedConditions.visibilityOfElementLocated(ADD_CUSTOMER));
    }

    private org.openqa.selenium.support.ui.WebDriverWait customerScreenWait() {
        var customerWait = new org.openqa.selenium.support.ui.WebDriverWait(driver,
                com.pos.utils.ConfigManager.timeout("wait.customer.screen.seconds", 15));
        customerWait.ignoring(org.openqa.selenium.StaleElementReferenceException.class);
        return customerWait;
    }

    public boolean isCustomerAttached(String email) {
        if (email == null || email.isBlank()) return false;
        return visibleElements(customerLocators.get("customer.ui.cart.customerRow")).stream()
                .anyMatch(row -> row.findElements(IosLocators.buttonContaining(email)).stream()
                        .anyMatch(WebElement::isDisplayed));
    }

    /** @deprecated Use openAddCustomer(). */
    @Deprecated
    public void enterAddCustomerTitle() { openAddCustomer(); }

    public void addProductBySku(String sku) {
        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException("SKU must not be blank");
        }

        clickElement(OPEN_SEARCH);
        ProductSearch search = wait.withMessage("Expected the current or legacy POS product search")
                .until(ignored -> {
                    if (isVisible(SEARCH_HOME) || isVisible(SEARCH_HOME_PRODUCTS)) return CURRENT_SEARCH;
                    return isVisible(PRODUCTS) ? LEGACY_SEARCH : null;
                });
        if (!"1".equals(findElement(search.products()).getAttribute("value"))) {
            clickElement(search.products());
            wait.until(ignored -> "1".equals(findElement(search.products()).getAttribute("value")));
        }

        // Reselecting an already selected Products tab can rebuild the search field
        // during native typing and drop characters. Focus the settled field first.
        clickElement(search.input());
        findElement(search.input()).clear();
        clickElement(search.input());
        WebElement input = wait.until(ignored -> {
            WebElement current = findElement(search.input());
            try {
                return current.isEnabled() && current.equals(driver.switchTo().activeElement()) ? current : null;
            } catch (org.openqa.selenium.NoSuchElementException noFocus) { return null; }
        });
        input.sendKeys(sku);
        wait.withMessage("Product search must retain the complete requested SKU")
                .until(ignored -> sku.equals(findElement(search.input()).getAttribute("value")));
        By matchingSku = IosLocators.buttonContaining(sku);
        Pattern exactSku = Pattern.compile("(?i)(?<![a-z0-9_-])" + Pattern.quote(sku) + "(?![a-z0-9_-])");
        WebElement matchingResult = wait.withMessage("Expected a unique product result for the requested SKU")
                .until(ignored -> {
                    var matches = visibleElements(matchingSku).stream().filter(WebElement::isEnabled)
                            .filter(result -> {
                                String name = result.getAttribute("name");
                                return name != null && exactSku.matcher(name).find();
                            }).toList();
                    return matches.size() == 1 ? matches.getFirst() : null;
                });

        String resultName = matchingResult.getAttribute("name");
        String productName = extractProductName(resultName);
        int detailsStart = resultName.indexOf(", •");
        if (detailsStart < 0) detailsStart = resultName.indexOf(", $");
        expectedCartProduct = detailsStart > 0 ? resultName.substring(0, detailsStart) : productName;
        matchingResult.click();
        rejectOversellPrompt(sku);
        closeSearchIfOpen(search);
        wait.withMessage("Expected the requested product and variant in the cart")
                .until(ignored -> {
                    rejectOversellPrompt(sku);
                    return visibleElements(PRODUCTS_ADDED_TO_CART).stream().anyMatch(this::matchesCartProduct);
                });
        lastAddedProductName = productName;
        lastAddedSku = sku;
    }

    private void rejectOversellPrompt(String sku) {
        if (!isVisible(OVERSELL_GUARD)) return;
        String reason = isVisible(SOLD_OUT) ? "Item is sold out in store" : "POS opened the stock guard";
        IllegalStateException failure = new IllegalStateException(reason + " for SKU " + sku);
        try {
            clickElement(OVERSELL_CLOSE);
            waitUntilHidden(OVERSELL_GUARD);
            closeSearchIfOpen(CURRENT_SEARCH);
            closeSearchIfOpen(LEGACY_SEARCH);
        } catch (RuntimeException cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
        throw failure;
    }

    private boolean matchesCartProduct(WebElement row) {
        String label = row.getAttribute("label");
        return expectedCartProduct != null && label != null
                && (label.equals(expectedCartProduct) || label.startsWith(expectedCartProduct + ", "));
    }

    private void closeSearchIfOpen(ProductSearch search) {
        if (isVisible(search.close())) {
            clickElement(search.close());
            waitUntilHidden(search.input());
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

        try {
            attachedCustomerRow(customerEmail);
            return true;
        } catch (TimeoutException timeout) {
            return false;
        }
    }
}
