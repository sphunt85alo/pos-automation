package com.pos.tests;

import com.pos.drivers.DriverFactory;
import com.pos.data.SaleData;
import com.pos.utils.ConfigManager;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.testng.Assert;
import org.testng.annotations.Test;

public class SanitySuite extends BaseTest {

    @Test(description = "Associate can complete a customer sale with cash")
    @Epic("Shopify POS")
    @Feature("Sales")
    @Story("Simple sale")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Signs in, adds a customer and product, increases quantity, pays the exact total in cash, and returns Home.")
    public void simpleSale() {
        SaleData data = SaleData.load();
        Pages pages = new Pages(DriverFactory.requireDriver());
        String sku = data.sku();
        String customerEmail = data.customerEmail();

        Allure.step("Sign in as an associate", () ->
                pages.login().enterPin(ConfigManager.require("associate")));
        Allure.step("Open Add Customer", () ->
                pages.homePage().openAddCustomer());
        Allure.step("Search for and add the configured customer", () ->
                pages.addCustomerPage().searchCustomer(customerEmail));
        Allure.step("Verify customer was added to the cart", () ->
                Assert.assertTrue(
                        pages.homePage().customerAddedToCart(customerEmail),
                        "The configured customer was not displayed in the cart"));

        Allure.step("Add product " + sku + " to the cart", () ->
                pages.homePage().addProductBySku(sku));
        Allure.step("Open the cart item editor for " + sku, () ->
                pages.homePage().openCartItem(sku));
        Allure.step("Increase quantity by " + data.additionalQuantity(), () ->
                pages.cartItemEditorPage().increaseQuantity(data.additionalQuantity()));
        Allure.step("Dismiss the cart item editor after updating quantity", () ->
                pages.cartItemEditorPage().dismissEditor());
        Allure.step("Proceed to checkout", () ->
                pages.homePage().proceedToCheckout());
        Allure.step("Select cash as the payment method", () ->
                pages.paymentOptionsPage().selectCashPayment());
        Allure.step("Select total cash", () ->
                pages.paymentOptionsPage().selectTotalCashOption());
        Allure.step("Finish the sale and return to Home", () ->
                pages.paymentCompletePage().finishSaleAndReturnHome());
    }
}
