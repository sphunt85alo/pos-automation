package com.pos.pages;

import com.pos.mobile.IpadCheckoutLayout;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.Point;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.ExpectedConditions;

public class PaymentOptionsPage extends BasePage {
    private static final By PAYMENTS_SCREEN = AppiumBy.accessibilityId("Screen.CheckoutSelectPayment");
    private static final By CASH = AppiumBy.accessibilityId("Screen.CheckoutSelectPayment.Cash");
    private static final By EXACT_TOTAL = AppiumBy.accessibilityId("Screen.AcceptCash.AmountReceivedOption1");

    public PaymentOptionsPage(IOSDriver driver) { super(driver); }

    public void selectCashPayment() {
        WebElement cash;
        try { cash = wait.until(ExpectedConditions.elementToBeClickable(CASH)); }
        catch (TimeoutException legacyBuild) { cash = null; }
        if (cash != null) {
            cash.click();
            waitUntilHidden(CASH);
            return;
        }
        // After the EDP extension closes, iOS can incorrectly mark the displayed
        // checkout subtree invisible. XPath still exposes its exact control bounds.
        Point cashTarget = findControlTarget("Screen.CheckoutSelectPayment.Cash");
        if (cashTarget != null) {
            tap(cashTarget);
            wait.until(ExpectedConditions.presenceOfElementLocated(snapshotControl("Screen.AcceptCash.AmountReceivedOption1")));
            return;
        }
        // Compatibility for older builds that do not expose the Cash control.
        WebElement paymentScreen = findElement(PAYMENTS_SCREEN);
        logger.log(System.Logger.Level.DEBUG, "Using iPad Cash tile accessibility fallback");
        tap(IpadCheckoutLayout.cashTile(paymentScreen.getRect(), driver.manage().window().getSize()));
        waitUntilHidden(PAYMENTS_SCREEN);
    }

    public void selectTotalCashOption() {
        selectTotalCashOption(() -> {});
    }

    /** Calls beforeSubmit immediately before sending the action that submits the payment. */
    public void selectTotalCashOption(Runnable beforeSubmit) {
        WebElement exact;
        try { exact = wait.until(ExpectedConditions.elementToBeClickable(EXACT_TOTAL)); }
        catch (TimeoutException legacyBuild) { exact = null; }
        if (exact != null) {
            beforeSubmit.run();
            exact.click();
            // The observed exact-total preset submits immediately; never tap Apply again.
            waitUntilHidden(EXACT_TOTAL);
            return;
        }
        Point exactTarget = findControlTarget("Screen.AcceptCash.AmountReceivedOption1");
        // The exact total is the first preset in the supported iPad layout.
        // No automatic retry: repeating a payment action could change the sale.
        if (exactTarget == null) {
            logger.log(System.Logger.Level.DEBUG, "Using iPad exact-total accessibility fallback");
            exactTarget = IpadCheckoutLayout.exactTotal(driver.manage().window().getSize());
        }
        beforeSubmit.run();
        tap(exactTarget);
    }

    private static By snapshotControl(String id) {
        return AppiumBy.xpath("//*[@name='" + id + "']");
    }

    private Point findControlTarget(String id) {
        var controls = driver.findElements(snapshotControl(id));
        if (controls.isEmpty()) return null;
        if (controls.size() != 1) throw new IllegalStateException("Ambiguous payment control: " + id);
        WebElement control = controls.getFirst();
        Rectangle bounds = control.getRect();
        var window = driver.manage().window().getSize();
        if (!control.isEnabled() || bounds.getWidth() <= 0 || bounds.getHeight() <= 0
                || bounds.getX() < 0 || bounds.getY() < 0
                || bounds.getX() + bounds.getWidth() > window.getWidth()
                || bounds.getY() + bounds.getHeight() > window.getHeight())
            throw new IllegalStateException("Payment control has no enabled on-screen target: " + id);
        return new Point(bounds.getX() + bounds.getWidth() / 2, bounds.getY() + bounds.getHeight() / 2);
    }
}
