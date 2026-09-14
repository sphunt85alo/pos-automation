package com.pos.pages;

import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.remote.RemoteWebElement;

import java.util.Locale;
import java.util.Map;

public class AddCustomerPage extends BasePage {

    private String addCustomerTitle = "//XCUIElementTypeApplication[@name=\"Shopify POS\"]/XCUIElementTypeWindow[1]/XCUIElementTypeOther[2]/XCUIElementTypeOther[2]/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther/XCUIElementTypeOther[2]/XCUIElementTypeOther";
    private String searchCustomer = "//XCUIElementTypeSearchField[@name=\"Component.SearchBar.TextInput\"]";
    private String searchCustomerTitle = "//XCUIElementTypeStaticText[@name=\"Search Customer\"]";
    private String customerSearchResult = "//XCUIElementTypeOther[@name='Screen.UIExtensionModal']//XCUIElementTypeScrollView//XCUIElementTypeButton";

    public AddCustomerPage(IOSDriver driver) {
        super(driver);
    }

    public void searchCustomer(String customerEmail) {
        if (customerEmail == null || !customerEmail.contains("@") || customerEmail.indexOf('@') == 0) {
            throw new IllegalArgumentException("customerEmail must contain text before '@'");
        }

        String searchText = customerEmail.substring(0, customerEmail.indexOf('@'));
        String normalizedEmail = customerEmail.toLowerCase(Locale.ROOT);

        clickElement(searchCustomer);
        if (isElementPresent(searchCustomerTitle)) {
            clickElement(searchCustomer);
        }
        sendKeysByXPath(searchCustomer, searchText);
        WebElement matchingCustomer = findElements(customerSearchResult).stream()
                .filter(result -> {
                    String resultName = result.getAttribute("name");
                    return resultName != null
                            && resultName.toLowerCase(Locale.ROOT).contains(normalizedEmail);
                })
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No customer search result contains email: " + customerEmail));

        driver.executeScript("mobile: scrollToElement", Map.of(
                "elementId", ((RemoteWebElement) matchingCustomer).getId()
        ));
        matchingCustomer.click();
        Allure.step("Found Customer from search results");
    }
}
