package com.pos.pages;

import io.appium.java_client.AppiumBy;
import com.pos.mobile.IosLocators;
import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

import java.util.Locale;

public class AddCustomerPage extends BasePage {

    private static final By SEARCH_CUSTOMER =
            AppiumBy.accessibilityId("Component.SearchBar.TextInput");
    private static final By SEARCH_CUSTOMER_TITLE =
            AppiumBy.accessibilityId("Search Customer");

    public AddCustomerPage(IOSDriver driver) {
        super(driver);
    }

    public void searchCustomer(String customerEmail) {
        if (customerEmail == null || !customerEmail.contains("@") || customerEmail.indexOf('@') == 0) {
            throw new IllegalArgumentException("customerEmail must contain text before '@'");
        }

        String searchText = customerEmail.substring(0, customerEmail.indexOf('@'));
        String normalizedEmail = customerEmail.toLowerCase(Locale.ROOT);

        clickElement(SEARCH_CUSTOMER);
        if (isVisible(SEARCH_CUSTOMER_TITLE)) {
            clickElement(SEARCH_CUSTOMER);
        }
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
