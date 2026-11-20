package com.pos.tests;

import com.pos.data.CustomerData;
import com.pos.data.CustomerData.Scenario;
import com.pos.drivers.DriverFactory;
import com.pos.listeners.FailureEvidence;
import com.pos.mobile.CustomerValues;
import com.pos.pages.CustomerFormPage.Values;
import com.pos.pages.CustomerFormPage.ContactValues;
import com.pos.utils.ConfigManager;
import io.qameta.allure.Allure;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.annotations.AfterMethod;

@Epic("Shopify POS")
@Feature("Customers")
@Story("Add new customer")
@Severity(SeverityLevel.CRITICAL)
public class CustomerSuite extends BaseTest {
    // BaseTest enforces serial execution. These references belong only to the current invocation.
    private Pages activePages;
    private String activeEmail;

    @Test(priority = 1, groups = {"customers", "add-customer", "customer-required"},
            description = "add Customer WithRequiredFields")
    public void addCustomerWithRequiredFields() { createAndVerify(CustomerData.load(Scenario.REQUIRED)); }

    @Test(priority = 2, groups = {"customers", "add-customer", "customer-birthday-month-day"},
            description = "addCustomer WithMonthAndDay")
    public void addCustomerWithMonthAndDay() { createAndVerify(CustomerData.load(Scenario.MONTH_DAY)); }

    @Test(priority = 3, groups = {"customers", "add-customer", "customer-birthday-full"},
            description = "add Customer With FullBirthday")
    public void addCustomerWithFullBirthday() { createAndVerify(CustomerData.load(Scenario.FULL_BIRTHDAY)); }

    private void createAndVerify(CustomerData data) {
        Pages pages = new Pages(DriverFactory.requireDriver());
        Allure.step("Ensure associate is signed in and Home is ready", () -> {
            pages.login().ensureSignedIn(ConfigManager.require("associate"));
            pages.homePage().waitUntilReadyForCustomer();
        });
        Allure.step("Open the new customer form", () -> {
            pages.homePage().openAddCustomer();
            pages.addCustomerPage().openCreateCustomer();
            activePages = pages;
            activeEmail = data.email();
        });
        Allure.step("Enter the scenario's customer fields", () -> {
            pages.customerFormPage().enterContactDetails(data.firstName(), data.lastName(), data.email(), data.phone());
        });
        if (data.phone() != null)
            Allure.step("Select Local Resident after phone entry", () -> pages.customerFormPage().selectLocalResident());
        if (data.birthday() != null)
            Allure.step("Select birthday and Proceed back to the customer form", () ->
                    pages.customerFormPage().selectBirthday(data.birthday(), data.yearToSelect()));
        Allure.step("Verify entered fields and birthday defaults before saving", () ->
                assertCustomer(pages.customerFormPage().readValues(), data));
        Allure.step("Save the new customer and verify attachment to the cart", () -> {
            pages.customerFormPage().save();
            Assert.assertTrue(pages.homePage().customerAddedToCart(data.email()),
                    "The newly created customer must appear in the cart");
        });
        Allure.step("Open the cart customer and verify the details screen shows Done", () -> {
            pages.homePage().openAttachedCustomer(data.email());
            pages.customerDetailsPage().waitUntilOpen();
        });
        Allure.step("Tap Done and verify the same customer is back in the cart", () -> {
            pages.customerDetailsPage().tapDone();
            Assert.assertTrue(pages.homePage().customerAddedToCart(data.email()),
                    "The same customer must remain attached after Done");
        });
        Allure.step("Tap the top-right cart trash icon and verify Add Customer returns", () ->
                pages.homePage().deleteCustomerFromCart(data.email()));
        activePages = null;
        activeEmail = null;
    }

    /** Runs before the inherited failure recovery, after the failure listener captures evidence. */
    @AfterMethod(alwaysRun = true)
    public void detachCustomerAfterFailure() {
        if (activePages == null) return;
        try {
            if (activePages.customerFormPage().isOpen()) activePages.customerFormPage().cancelEditing();
            if (activePages.customerDetailsPage().isDetailsOpen()) activePages.customerDetailsPage().tapDone();
            if (activePages.homePage().isCustomerAttached(activeEmail)) {
                activePages.homePage().deleteCustomerFromCart(activeEmail);
            }
        } catch (RuntimeException cleanupError) {
            FailureEvidence.note("Customer cleanup", "Unable to detach the test customer; inherited app recovery will run.");
            System.getLogger(CustomerSuite.class.getName()).log(System.Logger.Level.WARNING,
                    "Unable to detach test customer (" + cleanupError.getClass().getSimpleName() + ")");
        } finally {
            activePages = null;
            activeEmail = null;
        }
    }

    private static void assertCustomer(Values actual, CustomerData expected) {
        assertContact(new ContactValues(actual.firstName(), actual.lastName(), actual.email(), actual.phone()), expected);
        if (expected.birthday() == null) {
            Assert.assertNull(actual.month(), "Birthday month must remain unset");
            Assert.assertNull(actual.day(), "Birthday day must remain unset");
            // A year control can show its default even when no birthday was entered.
        } else {
            Assert.assertEquals(actual.month(), Integer.valueOf(expected.birthday().getMonthValue()), "Birthday month");
            Assert.assertEquals(actual.day(), Integer.valueOf(expected.birthday().getDayOfMonth()), "Birthday day");
            Assert.assertEquals(actual.year(), expected.expectedYear(), "Birthday year before saving; unset when no year was selected");
        }
    }
    private static void assertContact(ContactValues actual, CustomerData expected) {
        // Avoid echoing customer details into assertion messages and report summaries.
        Assert.assertTrue(expected.firstName().equals(actual.firstName()), "Customer first name must match");
        Assert.assertTrue(expected.lastName().equals(actual.lastName()), "Customer last name must match");
        Assert.assertTrue(expected.email().equalsIgnoreCase(actual.email()), "Customer email must match");
        if (expected.phone() == null) Assert.assertTrue(actual.phone().isBlank(), "Customer phone must remain empty");
        else Assert.assertTrue(CustomerValues.phoneDigits(expected.phone()).equals(CustomerValues.phoneDigits(actual.phone())),
                "Customer phone must match");
    }

}
