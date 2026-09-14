package com.pos.tests;

import com.pos.drivers.DriverFactory;
import com.pos.utils.ConfigManager;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class SanitySuite extends BaseTest {

    private Pages pages;

    @BeforeMethod
    public void setUpMethod() {
        pages = new Pages(DriverFactory.getDriver());
    }

    @AfterMethod(alwaysRun = true)
    public void resetAppAfterMethod() {
        resetApp();
    }

    @Test(description = "Associate can add a product and proceed to checkout")
    @Epic("Shopify POS")
    @Feature("Sales")
    @Story("Simple sale")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Signs in as an associate, adds the requested SKU, and proceeds to checkout.")
    public void simpleSale() {
        String sku = "W5604R010";

        Allure.step("Sign in as an associate", () ->
                pages.login().enterPin(ConfigManager.getProperty("associate")));
        Allure.step("Search customer from Add Customer title", () ->
                pages.homePage().enterAddCustomerTitle());
        pages.addCustomerPage().searchCustomer("siva.peddi@yopmail.com");
        Allure.step("Customer added to the cart: "+pages.homePage().customerAddedToCart("siva.peddi@yopmail.com"));

        Allure.step("Add product " + sku + " to cart and proceed to checkout", () ->
                pages.homePage().addProductToCart(sku));
    }
}
