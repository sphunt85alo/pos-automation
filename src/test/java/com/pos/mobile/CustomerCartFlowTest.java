package com.pos.mobile;

import com.pos.pages.CustomerDetailsPage;
import com.pos.pages.HomePage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Contract checks for direct details and customer-only cart clearing; no device required. */
public class CustomerCartFlowTest {
    private static final String EMAIL = "automation@example.com";
    private static final String SKU = "TEST-42";

    @Test public void soldOutSkuClosesTheStockPromptAndLeavesTheCartAvailableForCleanup() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.attached = false;
            f.executor.modern = true;
            f.executor.soldOut = true;
            var home = new HomePage(f.driver);
            home.claimEmptySaleCart();
            f.executor.attached = true;
            var error = Assert.expectThrows(IllegalStateException.class, () -> home.addProductBySku(SKU));
            Assert.assertTrue(error.getMessage().contains("Item is sold out in store"));
            Assert.assertFalse(f.executor.searchOpen);
            Assert.assertFalse(f.executor.hasProducts);
            home.clearOwnedSaleCart(EMAIL);
            Assert.assertFalse(f.executor.attached);
        }
    }

    @Test public void addsOnlyTheExactSkuInBothSearchLayouts() throws Exception {
        for (boolean modern : List.of(true, false)) {
            try (Fixture f = new Fixture()) {
                f.executor.modern = modern;
                f.executor.attached = false;
                var home = new HomePage(f.driver);
                home.claimEmptySaleCart();
                f.executor.attached = true;
                home.addProductBySku(SKU);
                Assert.assertTrue(f.executor.hasProducts);
                Assert.assertFalse(f.executor.searchOpen);
                Assert.assertEquals(f.executor.clicked.contains("products"), !modern);
                f.executor.cartProductLabel = "Test Product, Red / L, $10.00";
                Assert.expectThrows(IllegalStateException.class, () -> home.clearOwnedSaleCart(EMAIL));
                Assert.assertTrue(f.executor.hasProducts, "Cleanup must preserve the same product in a different variant");
                f.executor.cartProductLabel = "Test Product, Black / L, $10.00";
                home.clearOwnedSaleCart(EMAIL);
                Assert.assertFalse(f.executor.hasProducts);
                Assert.assertFalse(f.executor.attached);
            }
        }
    }

    @Test public void searchFailureClosesSearchAndRemovesOnlyTheCustomerOwnedByTheSale() throws Exception {
        String key = "wait.element.seconds";
        String previous = System.getProperty(key);
        System.setProperty(key, "1");
        try (Fixture f = new Fixture()) {
            var home = new HomePage(f.driver);
            Assert.expectThrows(IllegalStateException.class, home::claimEmptySaleCart);
            home.clearOwnedSaleCart(EMAIL);
            Assert.assertTrue(f.executor.attached, "An earlier cart must survive a rejected claim");
            f.executor.attached = false;
            f.executor.modern = true;
            f.executor.productMissing = true;
            home.claimEmptySaleCart();
            f.executor.attached = true;
            Assert.expectThrows(TimeoutException.class, () -> home.addProductBySku(SKU));
            home.clearOwnedSaleCart(EMAIL);
            Assert.assertEquals(f.executor.clicked.getLast(), "delete");
            Assert.assertFalse(f.executor.searchOpen);
            new HomePage(f.driver).claimEmptySaleCart();
        } finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
    }

    @Test public void verifiesPersistedQuantityAndObservesTheCartWithoutClearingIt() throws Exception {
        withShortWaits(() -> {
            try (Fixture f = new Fixture()) {
                f.executor.attached = false;
                f.executor.modern = true;
                var home = new HomePage(f.driver);
                home.claimEmptySaleCart();
                f.executor.attached = true;
                home.addProductBySku(SKU);

                Assert.expectThrows(TimeoutException.class, () -> home.waitForSaleCartQuantity(2));
                f.executor.subtotalLabel = "Subtotal,  • 2 items, $20.00";
                home.waitForSaleCartQuantity(2);

                f.executor.hasProducts = false;
                Assert.expectThrows(TimeoutException.class, home::waitUntilSaleCartEmpty);
                Assert.assertTrue(f.executor.attached);
                Assert.assertFalse(f.executor.clicked.contains("delete"));
                f.executor.attached = false;
                home.waitUntilSaleCartEmpty();
            }
        });
    }

    @Test public void detailsDoneAndTopRightTrashClearTheCustomerOnlyCart() throws Exception {
        try (Fixture f = new Fixture()) {
            var details = new CustomerDetailsPage(f.driver);
            var home = new HomePage(f.driver);
            home.openAttachedCustomer(EMAIL);
            details.waitUntilOpen();
            Assert.assertTrue(f.executor.contactLookups.isEmpty(), "Viewing details must not query Edit fields");
            details.tapDone();
            Assert.assertTrue(home.customerAddedToCart(EMAIL));
            home.deleteCustomerFromCart(EMAIL);
            Assert.assertEquals(f.executor.clicked, List.of("customer", "done", "delete"));
            Assert.assertFalse(f.executor.attached);
            Assert.assertTrue(f.executor.usedTopRightTrash);
        }
    }

    @Test public void missingDoneFailsWithoutDeletingTheCustomer() throws Exception {
        withShortWaits(() -> {
            try (Fixture f = new Fixture()) {
                f.executor.details = true;
                f.executor.missingDone = true;
                Assert.expectThrows(TimeoutException.class, () -> new CustomerDetailsPage(f.driver).waitUntilOpen());
                Assert.assertTrue(f.executor.clicked.isEmpty());
                Assert.assertTrue(f.executor.contactLookups.isEmpty());
            }
        });
    }

    @Test public void addCustomerTileAloneDoesNotProveCustomerRemoval() throws Exception {
        withShortWaits(() -> {
            try (Fixture f = new Fixture()) {
                f.executor.keepRowAfterDelete = true;
                Assert.expectThrows(TimeoutException.class, () -> new HomePage(f.driver).deleteCustomerFromCart(EMAIL));
                Assert.assertEquals(f.executor.clicked, List.of("delete"), "Deletion must not be retried");
            }
        });
    }

    @Test public void deleteCannotTargetADifferentCustomer() throws Exception {
        withShortWaits(() -> {
            try (Fixture f = new Fixture()) {
                Assert.expectThrows(TimeoutException.class,
                        () -> new HomePage(f.driver).deleteCustomerFromCart("different@example.com"));
                Assert.assertTrue(f.executor.clicked.isEmpty());
            }
        });
    }

    @Test public void topRightTrashIsNotTappedWhenCartContainsProducts() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.hasProducts = true;
            Assert.expectThrows(IllegalStateException.class,
                    () -> new HomePage(f.driver).deleteCustomerFromCart(EMAIL));
            Assert.assertTrue(f.executor.clicked.isEmpty(), "Clear cart must not discard existing product rows");
        }
    }

    private interface Checked { void run() throws Exception; }
    private static void withShortWaits(Checked action) throws Exception {
        String field = "wait.customer.field.seconds", screen = "wait.customer.screen.seconds";
        String element = "wait.element.seconds";
        String oldField = System.getProperty(field), oldScreen = System.getProperty(screen);
        String oldElement = System.getProperty(element);
        try {
            System.setProperty(field, "1");
            System.setProperty(screen, "1");
            System.setProperty(element, "1");
            action.run();
        } finally {
            if (oldField == null) System.clearProperty(field); else System.setProperty(field, oldField);
            if (oldScreen == null) System.clearProperty(screen); else System.setProperty(screen, oldScreen);
            if (oldElement == null) System.clearProperty(element); else System.setProperty(element, oldElement);
        }
    }

    private static class Fixture implements AutoCloseable {
        final CartExecutor executor = new CartExecutor();
        final IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        Fixture() throws Exception { }
        public void close() { try { driver.quit(); } finally { executor.client.close(); } }
    }

    private static class CartExecutor extends HttpCommandExecutor {
        boolean attached = true, details, missingDone, keepRowAfterDelete, usedTopRightTrash, hasProducts;
        boolean modern, searchOpen, productsSelected, productMissing;
        boolean soldOut, stockPrompt;
        String searchValue = "";
        String cartProductLabel = "Test Product, Black / L, $10.00";
        String subtotalLabel = "Subtotal,  • 1 item, $10.00";
        final List<String> clicked = new ArrayList<>();
        final List<String> contactLookups = new ArrayList<>();
        CartExecutor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        private Map<String, String> element(String id) {
            return Map.of("element-6066-11e4-a52e-4f735466cecf", id);
        }
        private List<Map<String, String>> elements(String selector) {
            if (stockPrompt) {
                if (selector.equals("Screen.SplitCartOversellGuard")) return List.of(element("stock-prompt"));
                if (selector.contains("Item is sold out in store")) return List.of(element("sold-out"));
                if (selector.contains("Component.ActionBar.PrimaryActionButton") && selector.contains("'Close'"))
                    return List.of(element("close-stock-prompt"));
            }
            if (selector.endsWith(".lockScreen")) return searchOpen ? List.of() : List.of(element("home"));
            if (selector.equals("Component.SearchBar")) return List.of(element("open-search"));
            if (searchOpen) {
                if (modern && selector.equals("Screen.SearchHome")) return List.of(element("search-home"));
                if (selector.equals(modern ? "Screen.SearchHome.pills.products" : "Component.SegmentedControl.Segment.products"))
                    return List.of(element("products"));
                if (modern ? selector.equals("Screen.SearchHome.searchBar") : selector.contains("XCUIElementTypeSearchField"))
                    return List.of(element("search-input"));
                if (selector.equals(modern ? "Screen.SearchHome.closeButton" : "Component.SearchBar.Text.CancelSearchIconLeft"))
                    return List.of(element("close-search"));
                if (selector.contains(SKU) && searchValue.equals(SKU)) return productMissing
                        ? List.of(element("similar-item")) : List.of(element("similar-item"), element("result"));
            }
            if (selector.contains("Screen.Cart.cartLineItem-"))
                return hasProducts ? List.of(element("product")) : List.of();
            if (selector.contains("Subtotal,")) return hasProducts ? List.of(element("subtotal")) : List.of();
            if (selector.contains("Screen.Cart.AddCartButton") && selector.contains("'Clear cart'")) {
                usedTopRightTrash = true;
                return !details && attached ? List.of(element("delete")) : List.of();
            }
            if (selector.equals("Add Customer")) return List.of(element("global-tile"));
            if (selector.equals("Screen.Cart.CustomerRow"))
                return attached && !details ? List.of(element("row")) : List.of();
            if (selector.equals("Screen.Cart.AddCustomerRow"))
                return !attached && !details ? List.of(element("add-row")) : List.of();
            if (selector.contains("'Done'")) return details && !missingDone ? List.of(element("done")) : List.of();
            if (selector.startsWith("Screen.CustomerInfo.")) {
                contactLookups.add(selector);
                throw new AssertionError("View-only verification must not query contact fields");
            }
            return List.of();
        }
        @Override public Response execute(Command command) {
            var p = command.getParameters();
            Object value = switch (command.getName()) {
                case "newSession" -> Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
                case "findElements" -> elements(p.get("value").toString());
                case "findElement" -> {
                    var matches = elements(p.get("value").toString());
                    if (matches.isEmpty()) throw new org.openqa.selenium.NoSuchElementException("Missing control");
                    yield matches.getFirst();
                }
                case "findChildElement", "findChildElements" -> {
                    Assert.assertEquals(p.get("id"), "row", "Identify the customer within its cart row");
                    String selector = p.get("value").toString();
                    List<Map<String, String>> matches;
                    Assert.assertFalse(selector.contains("Screen.Cart.AddCartButton"),
                            "The trash icon belongs to the cart header, not the customer row");
                    matches = selector.contains(EMAIL) ? List.of(element("customer")) : List.of();
                    if (command.getName().equals("findChildElement")) {
                        if (matches.isEmpty()) throw new org.openqa.selenium.NoSuchElementException("No matching customer");
                        yield matches.getFirst();
                    }
                    yield matches;
                }
                case "isElementDisplayed", "isElementEnabled" -> true;
                case "getActiveElement" -> element("search-input");
                case "clearElement" -> { searchValue = ""; yield null; }
                case "sendKeysToElement" -> {
                    searchValue = String.join("", (CharSequence[]) p.get("value"));
                    yield null;
                }
                case "getElementAttribute" -> switch (p.get("id").toString()) {
                    case "products" -> modern || productsSelected ? "1" : null;
                    case "search-input" -> searchValue;
                    case "result" -> modern ? "Test Product, Black / L, $10.00, 6 variants, SKU: " + SKU
                            : "Test Product, Black / L, •, $10.00, SKU: " + SKU;
                    case "similar-item" -> "Different Product, SKU: " + SKU + "0";
                    case "product" -> cartProductLabel;
                    case "subtotal" -> subtotalLabel;
                    case "Screen.CustomerInfo.FirstNameField" -> "Automation";
                    case "Screen.CustomerInfo.LastNameField" -> "Required";
                    case "Screen.CustomerInfo.EmailField" -> EMAIL;
                    case "Screen.CustomerInfo.PhoneField" -> "";
                    default -> throw new AssertionError("Unexpected field read");
                };
                case "clickElement" -> {
                    String id = p.get("id").toString();
                    clicked.add(id);
                    switch (id) {
                        case "customer" -> details = true;
                        case "done" -> details = false;
                        case "open-search" -> searchOpen = true;
                        case "products" -> productsSelected = true;
                        case "search-input" -> { }
                        case "result" -> {
                            if (soldOut) stockPrompt = true; else hasProducts = true;
                        }
                        case "close-stock-prompt" -> stockPrompt = false;
                        case "close-search" -> searchOpen = false;
                        case "delete" -> {
                            Assert.assertFalse(details, "Delete is a cart action after Done");
                            if (!keepRowAfterDelete) {
                                attached = false;
                                hasProducts = false;
                            }
                        }
                        default -> throw new AssertionError("Unexpected click: " + id);
                    }
                    yield null;
                }
                case "quit" -> null;
                default -> throw new AssertionError("Unexpected command: " + command.getName());
            };
            var response = new Response();
            response.setSessionId("cart-flow-stub");
            response.setStatus(0);
            response.setState("success");
            response.setValue(value);
            return response;
        }
    }
}
