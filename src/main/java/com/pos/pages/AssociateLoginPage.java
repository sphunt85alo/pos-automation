package com.pos.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

public class AssociateLoginPage extends BasePage {

    private static final By SUBMIT_PIN =
            AppiumBy.accessibilityId("Component.PINPad.KeyPad.SubmitButton");
    private static final By DELETE_PIN =
            AppiumBy.accessibilityId("Component.PINPad.KeyPad.DeleteButton");
    private static final By LOCK_SCREEN = AppiumBy.accessibilityId(
            "Component.AppNavigation.TabBar.NavUtility.lockScreen");

    public AssociateLoginPage(IOSDriver driver) {
        super(driver);
    }

    /** Shared-session tests can start on Home or on the PIN screen after failure recovery. */
    public void ensureSignedIn(String pin) {
        By readyScreen = wait.until(ignored -> {
            if (isVisible(SUBMIT_PIN)) return SUBMIT_PIN;
            if (isVisible(LOCK_SCREEN)) return LOCK_SCREEN;
            return null;
        });
        if (readyScreen.equals(SUBMIT_PIN)) enterPin(pin);
    }

    /** Re-enter the configured credential even when Home belongs to another associate. */
    public void signInAsConfiguredAssociate(String property) {
        String pin = com.pos.utils.ConfigManager.require(property);
        if (!pin.matches("\\d+")) throw new IllegalArgumentException(property + " must contain only digits");
        By screen = wait.until(ignored -> {
            if (isVisible(SUBMIT_PIN)) return SUBMIT_PIN;
            return isVisible(LOCK_SCREEN) ? LOCK_SCREEN : null;
        });
        if (screen.equals(LOCK_SCREEN)) {
            clickElement(LOCK_SCREEN);
            findElement(SUBMIT_PIN);
        }
        enterPin(pin);
    }

    private By getPinDigitLocator(char digit) {
        return AppiumBy.accessibilityId(
                "Component.PINPad.KeyPad.DigitButton." + digit);
    }

    public void enterPin(String pin) {
        if (pin == null || !pin.matches("\\d+")) {
            throw new IllegalArgumentException("PIN must contain only numeric values");
        }

        findElement(SUBMIT_PIN);
        Allure.step("Landed in login screen");

        // A failed device session can leave a partially entered PIN in the app.
        // Clear that state before entering the requested credential once.
        int deleted = 0;
        while (findElement(DELETE_PIN).isEnabled() && deleted < 12) {
            clickElement(DELETE_PIN);
            deleted++;
        }
        if (findElement(DELETE_PIN).isEnabled())
            throw new IllegalStateException("Unable to clear the previous PIN entry");

        for (char digit : pin.toCharArray()) {
            clickElement(getPinDigitLocator(digit));
        }

        clickElement(SUBMIT_PIN);
        wait.until(ExpectedConditions.visibilityOfElementLocated(LOCK_SCREEN));
    }
}
