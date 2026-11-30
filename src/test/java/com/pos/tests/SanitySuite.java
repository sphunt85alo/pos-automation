package com.pos.tests;

import com.pos.drivers.DriverFactory;
import com.pos.data.SaleData;
import com.pos.data.EdpData;
import com.pos.pages.EdpCartPage.CartSnapshot;
import com.pos.listeners.FailureEvidence;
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
import org.testng.annotations.AfterMethod;
import org.testng.ITestResult;

public class SanitySuite extends BaseTest {
    private SaleScenario activeSale;

    private static final class SaleScenario {
        final Pages pages = new Pages(DriverFactory.requireDriver());
        final String customerEmail;
        final String associate;
        boolean cartClaimed;
        boolean needsRelaunch;
        boolean paymentAttempted;
        boolean postPaymentCartVerified;

        SaleScenario(String customerEmail, String associate) {
            this.customerEmail = customerEmail;
            this.associate = associate;
        }

        boolean isEdp() {
            return associate.equals("managerAssociate");
        }

        void claimEmptyCart() {
            pages.homePage().claimEmptySaleCart();
            cartClaimed = true;
        }
    }

    @Test(priority = 1, description = "Simple Sale")
    @Epic("Shopify POS")
    @Feature("Sales")
    @Story("Simple sale")
    @Severity(SeverityLevel.CRITICAL)
    @Description("Signs in, adds a customer and product, increases quantity, pays the exact total in cash, and returns Home.")
    public void simpleSale() {
        SaleData data = SaleData.load();
        SaleScenario sale = new SaleScenario(data.customerEmail(), "associate");
        activeSale = sale;

        Allure.step("Sign in as an associate", () ->
                sale.pages.login().signInAsConfiguredAssociate(sale.associate));
        Allure.step("Require an empty cart for Simple Sale", sale::claimEmptyCart);
        prepareSimpleSaleCart(sale, data);
        completeCashSale(sale);
    }

    private void prepareSimpleSaleCart(SaleScenario sale, SaleData data) {
        Pages pages = sale.pages;
        String sku = data.sku();
        String customerEmail = sale.customerEmail;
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
        sale.needsRelaunch = true;
        Allure.step("Open the cart item editor for " + sku, () ->
                pages.homePage().openCartItem(sku));
        Allure.step("Increase quantity by " + data.additionalQuantity(), () ->
                pages.cartItemEditorPage().increaseQuantity(data.additionalQuantity()));
        Allure.step("Dismiss the cart item editor after updating quantity", () ->
                pages.cartItemEditorPage().dismissEditor());
        sale.needsRelaunch = false;
        Allure.step("Verify the updated quantity persisted in the cart", () ->
                pages.homePage().waitForSaleCartQuantity(1L + data.additionalQuantity()));
    }

    private void completeCashSale(SaleScenario sale) {
        Pages pages = sale.pages;
        sale.needsRelaunch = true;
        Allure.step("Proceed to checkout", () ->
                pages.homePage().proceedToCheckout());
        Allure.step("Select cash as the payment method", () ->
                pages.paymentOptionsPage().selectCashPayment());
        Allure.step("Select total cash", () ->
                pages.paymentOptionsPage().selectTotalCashOption(() -> sale.paymentAttempted = true));
        Allure.step("Tap Done and verify checkout closes", () ->
                pages.paymentCompletePage().tapDoneAndWaitForCheckoutToClose());
        Allure.step("Verify checkout cleared the cart and detached the customer", () ->
                pages.homePage().waitUntilSaleCartEmpty());
        sale.postPaymentCartVerified = true;
    }

    @Test(priority = 2, groups = {"edp", "edp-ft"},
            description = "Apply FT Employee EDP Discount")
    @Epic("Shopify POS") @Feature("Employee Discount Program") @Story("FT employee discount")
    @Description("Adds one item without opening the cart item editor, verifies the FT employee and ID, applies EDP, and completes cash checkout.")
    public void applyFtEmployeeDiscount() {
        EdpData data = EdpData.loadFt();
        CartSnapshot before = prepareEdpScenario(data);
        SaleScenario sale = activeSale;
        var edp = sale.pages.edpDiscountPage();
        Allure.step("Confirm ID and enable Apply Discount", edp::confirmIdChecked);
        Allure.step("Apply EDP once and verify the original item and cart totals", () -> {
            edp.applyDiscount();
            sale.pages.edpCartPage().waitForDiscount(before, data.percent());
            edp.waitUntilEntryDisabled();
        });
        completeCashSale(sale);
    }

    @Test(priority = 3, groups = {"edp", "edp-id-required"},
            description = "Role Validation for EDP Title Enable")
    @Epic("Shopify POS") @Feature("Employee Discount Program") @Story("ID confirmation required")
    public void edpRequiresIdConfirmation() {
        CartSnapshot before = prepareEdpScenario(EdpData.loadFt());
        Pages pages = activeSale.pages;
        var edp = pages.edpDiscountPage();
        Allure.step("Reject application without checking ID", () -> {
            Assert.assertFalse(edp.isApplyDiscountEnabled(), "Apply Discount must remain disabled without ID confirmation");
            Assert.expectThrows(IllegalStateException.class, edp::applyDiscount);
            edp.closeIfOpen();
            Assert.assertEquals(pages.edpCartPage().readSingleItemCart(), before,
                    "Employee lookup alone must not alter the cart");
        });
    }

    private CartSnapshot prepareEdpScenario(EdpData data) {
        SaleScenario sale = new SaleScenario(data.customerEmail(), "managerAssociate");
        activeSale = sale;
        Pages pages = sale.pages;
        Allure.step("Sign in using the configured Manager Associate PIN", () ->
                pages.login().signInAsConfiguredAssociate(sale.associate));
        Allure.step("Require an empty cart and add the scenario customer and one item", () -> {
            sale.claimEmptyCart();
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
        if (activeSale != null && activeSale.isEdp()) cleanUpSale(result);
    }

    @AfterMethod(alwaysRun = true, description = "Simple Sale Clean Up")
    public void cleanUpSimpleSale(ITestResult result) {
        if (activeSale != null && !activeSale.isEdp()) cleanUpSale(result);
    }

    private void cleanUpSale(ITestResult result) {
        SaleScenario sale = activeSale;
        Pages pages = sale.pages;
        try {
            if (sale.paymentAttempted) {
                if (!sale.postPaymentCartVerified) {
                    FailureEvidence.note("Cash checkout recovery",
                            "Payment was attempted and the post-payment cart was not verified. Checking the cart after relaunch.");
                    reopenHomeForRecovery(result, sale);
                    pages.homePage().waitUntilSaleCartEmpty();
                }
            } else if (sale.cartClaimed) {
                if (sale.needsRelaunch) reopenHomeForRecovery(result, sale);
                else if (sale.isEdp()) pages.edpDiscountPage().closeIfOpen();
                pages.homePage().clearOwnedSaleCart(sale.customerEmail);
            }
            if (sale.isEdp()) pages.login().signInAsConfiguredAssociate("associate");
        } catch (RuntimeException cleanupError) {
            markCartUnverified(result);
            Throwable failure = result.getThrowable();
            if (failure == null) throw cleanupError;
            failure.addSuppressed(cleanupError);
            FailureEvidence.note("Sale cleanup", "Unable to verify a clean device state: "
                    + cleanupError.getClass().getSimpleName());
        } finally {
            activeSale = null;
        }
    }

    private void reopenHomeForRecovery(ITestResult result, SaleScenario sale) {
        restartAppForRecovery(result);
        sale.pages.login().ensureSignedIn(ConfigManager.require(sale.associate));
    }
}
