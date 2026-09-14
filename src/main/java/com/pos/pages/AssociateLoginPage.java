package com.pos.pages;

import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;

public class AssociateLoginPage extends BasePage{

    public AssociateLoginPage(IOSDriver driver) {
        super(driver);
    }

    private String storeName = getText("//XCUIElementTypeOther[@name=\"Screen.PinVerification\"]//XCUIElementTypeStaticText[following-sibling::XCUIElementTypeOther[@name=\"Component.PINPad\"]]");
    private String pinVerficationScreen = "//XCUIElementTypeOther[@name=\"Screen.PinVerification\"]";
    private String submitPin = "//XCUIElementTypeButton[@name=\"Component.PINPad.KeyPad.SubmitButton\"]";
    private String deleteString = "//XCUIElementTypeButton[@name=\"Component.PINPad.KeyPad.DeleteButton\"]/XCUIElementTypeOther[1]";

    private String getPinDigitXPath(char digit) {
        return "//XCUIElementTypeOther[@name='Screen.PinVerification']"
                + "//XCUIElementTypeButton[@name='Component.PINPad.KeyPad.DigitButton."
                + digit + "']";
    }

    public void enterPin(String pin) {
       if(isElementPresent(pinVerficationScreen)){
           Allure.step("Landed in login screen");
       }
        if (pin == null || !pin.matches("\\d+")) {
            throw new IllegalArgumentException("PIN must contain only numeric values");
        }

        for (char digit : pin.toCharArray()) {
            clickElement(getPinDigitXPath(digit));
        }

        clickElement(submitPin);
    }

}
