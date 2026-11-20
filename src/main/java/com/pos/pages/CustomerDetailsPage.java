package com.pos.pages;

import com.pos.mobile.ConfiguredLocators;
import io.appium.java_client.ios.IOSDriver;

/** Navigation from the attached customer's details to the persisted edit form. */
public class CustomerDetailsPage extends CustomerPage {
    private final ConfiguredLocators locators = new ConfiguredLocators("/locators/customer.properties");

    public CustomerDetailsPage(IOSDriver driver) { super(driver); }

    public void openEdit() {
        waitForScreen(locators.get("customer.ui.edit"), "customer details");
        clickElement(locators.get("customer.ui.edit"));
        waitForScreen(locators.get("customer.ui.editForm.firstName"), "edit form");
    }

    /** All customer combinations verify details through Done; Edit is a separate screen. */
    public void waitUntilOpen() {
        waitForScreen(locators.get("customer.ui.details.done"), "customer details with Done");
    }

    public void tapDone() {
        clickElement(locators.get("customer.ui.details.done"));
        waitForScreenToClose(locators.get("customer.ui.details.done"));
        waitForScreen(locators.get("customer.ui.cart.customerRow"), "cart with customer");
    }

    public boolean isDetailsOpen() { return isVisible(locators.get("customer.ui.details.done")); }

    public boolean isOpen() { return isVisible(locators.get("customer.ui.removeFromCart")); }

    public void removeFromCart() {
        clickElement(locators.get("customer.ui.removeFromCart"));
        waitForScreen(io.appium.java_client.AppiumBy.accessibilityId("Add Customer"), "Home without customer");
    }
}
