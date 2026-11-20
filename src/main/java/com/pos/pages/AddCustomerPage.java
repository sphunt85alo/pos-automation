package com.pos.pages;

import io.appium.java_client.AppiumBy;
import com.pos.mobile.IosLocators;
import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.Locale;

public class AddCustomerPage extends CustomerPage {

    private static final By SEARCH_CUSTOMER =
            AppiumBy.accessibilityId("Component.SearchBar.TextInput");
    private static final By SEARCH_CUSTOMER_TITLE =
            AppiumBy.accessibilityId("Search Customer");

    public AddCustomerPage(IOSDriver driver) {
        super(driver);
    }

    public void openCreateCustomer() {
        var locators = new com.pos.mobile.ConfiguredLocators("/locators/customer.properties");
        waitForScreen(locators.get("customer.ui.create"), "customer search");
        clickElement(locators.get("customer.ui.create"));
        waitForScreen(locators.get("customer.ui.createForm.firstName"), "create form");
    }

    public void searchCustomer(String customerEmail) {
        if (customerEmail == null || !customerEmail.contains("@") || customerEmail.indexOf('@') == 0) {
            throw new IllegalArgumentException("customerEmail must contain text before '@'");
        }

        String searchText = customerEmail.substring(0, customerEmail.indexOf('@'));
        String normalizedEmail = customerEmail.toLowerCase(Locale.ROOT);

        // The extension and its search view load asynchronously; use navigation
        // waits before the shorter field-interaction budget starts.
        waitForScreen(SEARCH_CUSTOMER, "customer search input");
        clickElement(SEARCH_CUSTOMER);
        waitForScreen(SEARCH_CUSTOMER_TITLE, "customer search results");
        clickElement(SEARCH_CUSTOMER);
        sendKeys(SEARCH_CUSTOMER, searchText);
        By matchingCustomerLocator = IosLocators.buttonContaining(customerEmail);
        WebElement matchingCustomer = wait.until(driver -> driver
                .findElements(matchingCustomerLocator).stream()
                .filter(WebElement::isDisplayed)
                .filter(result -> {
                    String resultName = result.getAttribute("name");
                    return resultName != null
                            && resultName.toLowerCase(Locale.ROOT).contains(normalizedEmail);
                })
                .findFirst()
                .orElse(null));

        gestures.scrollTo(matchingCustomer);
        matchingCustomer.click();
        wait.until(ExpectedConditions.invisibilityOfElementLocated(SEARCH_CUSTOMER));
        Allure.step("Found Customer from search results");
    }
}
