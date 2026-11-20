package com.pos.tests;

import com.pos.drivers.DriverFactory;
import com.pos.data.SaleData;
import com.pos.data.EdpData;
import com.pos.pages.EdpCartPage.CartSnapshot;
import com.pos.listeners.FailureEvidence;
import io.qameta.allure.Allure;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.AfterMethod;
import org.testng.ITestResult;

public class SanitySuite extends BaseTest {
    private Pages activeEdpPages;
    private EdpData activeEdpData;

    @Test(priority = 1, description = "Simple Sale")
    @Epic("Shopify POS")
    @Feature("Sales")
    @Story("Simple sale")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Signs in, adds a customer and product, increases quantity, pays the exact total in cash, and returns Home.")
    public void simpleSale() {
        SaleData data = SaleData.load();
        Pages pages = new Pages(DriverFactory.requireDriver());
        String customerEmail = data.customerEmail();

        Allure.step("Sign in as an associate", () ->
                pages.login().signInAsConfiguredAssociate("associate"));
        Allure.step("Require an empty cart for Simple Sale", () -> pages.homePage().claimEmptySaleCart());
        try {
            prepareSimpleSaleCart(pages, data);
            openCashPayment(pages);
        } catch (RuntimeException | AssertionError failure) {
            try {
                Allure.step("Clean up the unpaid Simple Sale cart", () ->
                        pages.homePage().clearOwnedSaleCart(customerEmail));
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
                FailureEvidence.note("Simple Sale cleanup", cleanupFailure.getClass().getSimpleName());
            }
            throw failure;
        }
        finishCashSale(pages, customerEmail);
    }

    private void prepareSimpleSaleCart(Pages pages, SaleData data) {
        String sku = data.sku();
        String customerEmail = data.customerEmail();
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
    }

    private void completeCashSale(Pages pages, String customerEmail) {
        openCashPayment(pages);
        finishCashSale(pages, customerEmail);
    }

    private void openCashPayment(Pages pages) {
        Allure.step("Proceed to checkout", () ->
                pages.homePage().proceedToCheckout());
        Allure.step("Select cash as the payment method", () ->
                pages.paymentOptionsPage().selectCashPayment());
    }

    private void finishCashSale(Pages pages, String customerEmail) {
        Allure.step("Select total cash", () ->
                pages.paymentOptionsPage().selectTotalCashOption());
        Allure.step("Finish the sale and return to Home", () ->
                pages.paymentCompletePage().finishSaleAndReturnHome());
        Allure.step("Detach any remaining test customer from the empty post-sale cart", () -> {
            if (pages.homePage().isCustomerAttached(customerEmail))
                pages.homePage().deleteCustomerFromCart(customerEmail);
        });
    }

    @Test(priority = 2, groups = {"edp", "edp-ft"},
            description = "Apply FT Employee EDP Discount")
    @Epic("Shopify POS") @Feature("Employee Discount Program") @Story("FT employee discount")
    @Description("Adds one item without opening the cart item editor, verifies the FT employee and ID, applies EDP, and completes cash checkout.")
    public void applyFtEmployeeDiscount() {
        CartSnapshot before = prepareEdpScenario();
        var edp = activeEdpPages.edpDiscountPage();
        Allure.step("Confirm ID and enable Apply Discount", edp::confirmIdChecked);
        Allure.step("Apply EDP once and verify the original item and cart totals", () -> {
            edp.applyDiscount();
            activeEdpPages.edpCartPage().waitForDiscount(before, activeEdpData.percent());
            edp.waitUntilEntryDisabled();
        });
        completeCashSale(activeEdpPages, activeEdpData.customerEmail());
        Allure.step("Verify checkout cleared the EDP cart", () ->
                activeEdpPages.edpCartPage().waitUntilCartEmpty());
    }

    @Test(priority = 3, groups = {"edp", "edp-id-required"},
            description = "Role Validation for EDP Title Enable")
    @Epic("Shopify POS") @Feature("Employee Discount Program") @Story("ID confirmation required")
    public void edpRequiresIdConfirmation() {
        CartSnapshot before = prepareEdpScenario();
        var edp = activeEdpPages.edpDiscountPage();
        Allure.step("Reject application without checking ID", () -> {
            Assert.assertFalse(edp.isApplyDiscountEnabled(), "Apply Discount must remain disabled without ID confirmation");
            Assert.expectThrows(IllegalStateException.class, edp::applyDiscount);
            edp.closeIfOpen();
            Assert.assertEquals(activeEdpPages.edpCartPage().readSingleItemCart(), before,
                    "Employee lookup alone must not alter the cart");
        });
    }

    private CartSnapshot prepareEdpScenario() {
        EdpData data = EdpData.loadFt();
        Pages pages = new Pages(DriverFactory.requireDriver());
        activeEdpPages = pages;
        activeEdpData = data;
        Allure.step("Sign in using the configured Manager Associate PIN", () ->
                pages.login().signInAsConfiguredAssociate("managerAssociate"));
        Allure.step("Require an empty cart and add the scenario customer and one item", () -> {
            pages.edpCartPage().claimEmptyCart();
            pages.homePage().openAddCustomer();
            pages.addCustomerPage().searchCustomer(data.customerEmail());
            Assert.assertTrue(pages.homePage().customerAddedToCart(data.customerEmail()));
            pages.homePage().addProductBySku(data.sku());
        });
        CartSnapshot before = pages.edpCartPage().readSingleItemCart();
        Assert.assertEquals(before.prices().size(), 1, "EDP must start with an undiscounted item");
        Allure.step("Verify employee phone and returned details", () -> {
            pages.edpDiscountPage().open();
            pages.edpDiscountPage().enterEmployeePhone(data.phone());
            var details = pages.edpDiscountPage().verifyEmployee();
            Assert.assertEquals(details.phone(), data.phone());
            Assert.assertEquals(details.name(), data.employeeName(), "Verified employee identity must match the fixture");
            Assert.assertFalse(details.jobTitle().isBlank());
            Assert.assertFalse(details.location().isBlank());
            Assert.assertFalse(pages.edpDiscountPage().isApplyDiscountEnabled(),
                    "Employee lookup must not bypass ID confirmation");
        });
        return before;
    }

    @AfterMethod(alwaysRun = true, description = "EDP Clean Up")
    public void cleanUpEdpScenario(ITestResult result) {
        if (activeEdpPages == null) return;
        RuntimeException cleanupError = null;
        try {
            activeEdpPages.edpDiscountPage().closeIfOpen();
            activeEdpPages.edpCartPage().clearOwnedCart(activeEdpData.customerEmail());
        } catch (RuntimeException error) { cleanupError = error; }
        try { activeEdpPages.login().signInAsConfiguredAssociate("associate"); }
        catch (RuntimeException error) {
            if (cleanupError == null) cleanupError = error; else cleanupError.addSuppressed(error);
        } finally { activeEdpPages = null; activeEdpData = null; }
        if (cleanupError != null) {
            if (result.isSuccess()) throw cleanupError;
            FailureEvidence.note("EDP cleanup", "Unable to restore test cart or associate: "
                    + cleanupError.getClass().getSimpleName());
        }
    }
}
