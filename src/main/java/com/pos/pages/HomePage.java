package com.pos.pages;

import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;

import java.util.Locale;

public class HomePage extends BasePage{

    public HomePage(IOSDriver driver) {
        super(driver);
    }

    private String addCustomer = "//XCUIElementTypeButton[@name=\"Add Customer\"]/XCUIElementTypeOther[@name=\"Component.FadeIn.animatedView\"]";
    private String editCustomer = "(//XCUIElementTypeStaticText[@name=\"Edit Customer\"])[2]";
    private String addGiftCard = "//XCUIElementTypeButton[@name=\"Add gift card\"]";
    private String openSearch = "//XCUIElementTypeOther[@name=\"Screen.Home\"]"
            + "//XCUIElementTypeButton[@name=\"Component.SearchBar\"]";
    private String searchInput = "//XCUIElementTypeOther[@name=\"Component.SearchBar\"]/XCUIElementTypeOther[2]/XCUIElementTypeSearchField";
    private String products = "//XCUIElementTypeButton[@name=\"Component.SegmentedControl.Segment.products\"]";
    private String productsTabSelected = "(//XCUIElementTypeStaticText[@name=\"Search for products, orders, or customers\"])[1]";
    private String orders = "//XCUIElementTypeButton[@name=\"Component.SegmentedControl.Segment.orders\"]";
    private String customers = "//XCUIElementTypeButton[@name=\"Component.SegmentedControl.Segment.customers\"]";
    private String searchResults = "//XCUIElementTypeOther[@name=\"Screen.Search.ResultList\"]//XCUIElementTypeScrollView//XCUIElementTypeButton";
    private String cancelTheSearch = "(//XCUIElementTypeButton[@name=\"Component.SearchBar.Text.CancelSearchIconLeft\"])[1]";

    // Cart Screen Elements
    private String customerAddedToCartLocator = "//XCUIElementTypeOther[@name=\"Screen.Cart.CustomerRow\"]/XCUIElementTypeOther/XCUIElementTypeButton";
    private String productsAddedToCart =
            "//XCUIElementTypeOther[@name='CartProductsList']" +
                    "//XCUIElementTypeButton[starts-with(@name, 'Screen.Cart.cartLineItem-')]";
    private String checkOut = "//XCUIElementTypeOther[@name=\"Screen.Cart.CheckoutButton\"]";


    /*All Extension
    enter functionalities*/
    public void enterAddCustomerTitle(){
        clickElement(addCustomer);
    }

    /* Product Search functionalities */
    public void addProductToCart (String sku){
        clickElement(openSearch);
        if (!isElementPresent(products)) {
            throw new IllegalStateException("Product search tab is not displayed");
        }

        if (!isElementPresent(productsTabSelected)) {
            clickElement(products);
        }

        sendKeysByXPath(searchInput, sku);
        findElements(searchResults).stream()
                .filter(result -> {
                    String resultName = result.getAttribute("name");
                    return resultName != null && resultName.contains(sku);
                })
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No sku search result contains: " + sku))
                .click();

        clickElement(cancelTheSearch);
        if (isElementPresent(editCustomer)){
            if(findElement(productsAddedToCart) != null){
                clickElement(checkOut);
            }
        }
    }

    /*All HomePage Cart functionalities*/
    /** Returns whether the cart's customer row contains the supplied email address. */
    public boolean customerAddedToCart(String customerEmail) {
        if (customerEmail == null || customerEmail.isBlank()) {
            throw new IllegalArgumentException("Customer email must not be blank");
        }

        String normalizedEmail = customerEmail.toLowerCase(Locale.ROOT);
        return driver.findElements(By.xpath(customerAddedToCartLocator)).stream()
                .map(customer -> customer.getAttribute("name"))
                .anyMatch(customerName -> customerName != null
                        && customerName.toLowerCase(Locale.ROOT).contains(normalizedEmail));
    }
}
