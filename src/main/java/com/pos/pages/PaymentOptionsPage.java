package com.pos.pages;

import com.pos.mobile.IpadCheckoutLayout;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

public class PaymentOptionsPage extends BasePage {
    private static final By PAYMENTS_SCREEN = AppiumBy.accessibilityId("Screen.CheckoutSelectPayment");

    public PaymentOptionsPage(IOSDriver driver) { super(driver); }

    public void selectCashPayment() {
        // Current build does not expose the Cash tile; preserve its existing native target.
        WebElement paymentScreen = findElement(PAYMENTS_SCREEN);
        logger.log(System.Logger.Level.DEBUG, "Using iPad Cash tile accessibility fallback");
        tap(IpadCheckoutLayout.cashTile(paymentScreen.getRect(), driver.manage().window().getSize()));
        waitUntilHidden(PAYMENTS_SCREEN);
    }

    public void selectTotalCashOption() {
        // The exact total is the first preset in the supported iPad layout.
        // No automatic retry: repeating a payment action could change the sale.
        logger.log(System.Logger.Level.DEBUG, "Using iPad exact-total accessibility fallback");
        tap(IpadCheckoutLayout.exactTotal(driver.manage().window().getSize()));
    }
}
