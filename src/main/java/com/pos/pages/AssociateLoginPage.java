package com.pos.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

public class AssociateLoginPage extends BasePage {

    private static final By PIN_VERIFICATION_SCREEN =
            AppiumBy.accessibilityId("Screen.PinVerification");
    private static final By SUBMIT_PIN =
            AppiumBy.accessibilityId("Component.PINPad.KeyPad.SubmitButton");
    private static final By HOME_SCREEN = AppiumBy.accessibilityId("Screen.Home");

    public AssociateLoginPage(IOSDriver driver) {
        super(driver);
    }

    private By getPinDigitLocator(char digit) {
        return AppiumBy.accessibilityId(
                "Component.PINPad.KeyPad.DigitButton." + digit);
    }

    public void enterPin(String pin) {
        if (pin == null || !pin.matches("\\d+")) {
            throw new IllegalArgumentException("PIN must contain only numeric values");
        }

        findElement(PIN_VERIFICATION_SCREEN);
        Allure.step("Landed in login screen");

        for (char digit : pin.toCharArray()) {
            clickElement(getPinDigitLocator(digit));
        }

        clickElement(SUBMIT_PIN);
        wait.until(ExpectedConditions.visibilityOfElementLocated(HOME_SCREEN));
    }
}
