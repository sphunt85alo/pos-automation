package com.pos.pages;

import com.pos.mobile.ConfiguredLocators;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import io.appium.java_client.ios.IOSDriver;

/** Reusable native EDP extension actions; business expectations belong to the scenario. */
public class EdpDiscountPage extends BasePage {
    private final ConfiguredLocators locators = new ConfiguredLocators("/locators/edp.properties");
    private String verifiedPhone;

    public EdpDiscountPage(IOSDriver driver) { super(driver, "wait.edp.screen.seconds", 30); }
    private By locator(String name) { return locators.get("edp.ui." + name); }

    public void open() {
        clickElement(locator("tile"));
        findElement(locator("phone"));
        verifiedPhone = null;
    }

    public void enterEmployeePhone(String phone) {
        if (phone == null || !phone.matches("\\d{10}"))
            throw new IllegalArgumentException("Employee phone must contain ten digits");
        clickElement(locator("phone"));
        findElement(locator("phone")).clear();
        findElement(locator("phone")).sendKeys(phone);
        wait.until(ignored -> phone.equals(findElement(locator("phone")).getAttribute("value").replaceAll("\\D", "")));
        verifiedPhone = null;
    }

    public EmployeeDetails verifyEmployee() {
        // Capture the submitted identity before Verify changes the field into a phone button.
        String phone = findElement(locator("phone")).getAttribute("value").replaceAll("\\D", "");
        if (!phone.matches("\\d{10}")) throw new IllegalStateException("Enter a complete employee phone before Verify");
        clickElement(locator("verify"));
        findElement(locator("idCheck"));
        verifiedPhone = phone;
        return readEmployeeDetails();
    }

    public EmployeeDetails readEmployeeDetails() {
        if (verifiedPhone == null) throw new IllegalStateException("Employee lookup must succeed before reading details");
        return new EmployeeDetails(verifiedPhone, detail("name", "Name : "),
                detail("jobTitle", "Job Title : "), detail("location", "Location : "));
    }

    private String detail(String key, String prefix) {
        String text = findElement(locator(key)).getAttribute("label");
        if (text == null || !text.startsWith(prefix) || text.substring(prefix.length()).isBlank())
            throw new IllegalStateException("EDP employee detail is missing: " + key);
        return text.substring(prefix.length()).trim();
    }

    public boolean isApplyDiscountEnabled() { return findElement(locator("apply")).isEnabled(); }

    public void confirmIdChecked() {
        if (verifiedPhone == null) throw new IllegalStateException("Verify the employee before checking ID");
        // This custom radio always reports native selected=false on the observed build.
        // The application's Apply gate is the observable postcondition; never toggle it blindly twice.
        if (!isApplyDiscountEnabled()) clickElement(locator("idCheck"));
        wait.until(ignored -> isApplyDiscountEnabled());
    }

    public void applyDiscount() {
        if (verifiedPhone == null || !isApplyDiscountEnabled())
            throw new IllegalStateException("A verified employee and ID confirmation are required to apply EDP");
        clickElement(locator("apply"));
        verifiedPhone = null;
        wait.until(ExpectedConditions.invisibilityOfElementLocated(locator("modal")));
    }

    public void waitUntilEntryDisabled() {
        wait.until(ignored -> !findElement(locator("tile")).isEnabled());
    }

    public void changeEmployeeNumber() {
        clickElement(locator("changeNumber"));
        findElement(locator("phone"));
        verifiedPhone = null;
    }

    public void closeIfOpen() {
        if (!isVisible(locator("modal"))) return;
        clickElement(locator("close"));
        waitUntilHidden(locator("modal"));
        verifiedPhone = null;
    }

    public record EmployeeDetails(String phone, String name, String jobTitle, String location) {
        @Override public String toString() { return "EmployeeDetails[identity omitted]"; }
    }
}
