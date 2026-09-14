package com.pos.pages;

import io.appium.java_client.ios.IOSDriver;

public class PaymentOptionsPage extends BasePage{
    public PaymentOptionsPage(IOSDriver driver) {
        super(driver);
    }

    private String paymentsScreen = "(//XCUIElementTypeOther[@name=\"Screen.CheckoutSelectPayment\"])[1]";

}
