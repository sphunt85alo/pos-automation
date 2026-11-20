package com.pos.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;

public class PaymentCompletePage extends BasePage {

    // The Home container can remain visible behind checkout. Use an interactive control.
    private static final By HOME = AppiumBy.accessibilityId("Component.AppNavigation.TabBar.NavUtility.lockScreen");
    private static final By PAYMENT_OPTIONS = AppiumBy.accessibilityId("Screen.CheckoutSelectPayment");
    private static final By ACCEPT_CASH = AppiumBy.accessibilityId("Screen.AcceptCash");
    private static final By SEND_RECEIPT = AppiumBy.accessibilityId("Screen.CheckoutComplete");
    private static final By RECEIPT_DONE = AppiumBy.accessibilityId("Screen.CheckoutComplete.DoneButton");
    private static final By LEGACY_COMPLETE = AppiumBy.accessibilityId("Screen.PaymentComplete");
    private static final By LEGACY_DONE = AppiumBy.accessibilityId("Payment.Complete.Done");

    public PaymentCompletePage(IOSDriver driver) {
        super(driver);
    }

    /** Dismisses checkout completion and verifies that interactive Home has returned. */
    public void finishSaleAndReturnHome() {
        class Completion {
            private boolean doneTapped;
            private String pending = "waiting for the receipt screen";

            boolean poll() {
                try {
                    boolean receiptVisible = !visibleElements(SEND_RECEIPT).isEmpty();
                    boolean legacyVisible = !receiptVisible && !visibleElements(LEGACY_COMPLETE).isEmpty();
                    if (!receiptVisible && !legacyVisible) {
                        pending = "waiting for interactive Home with checkout closed";
                        return !visibleElements(HOME).isEmpty() && visibleElements(ACCEPT_CASH).isEmpty()
                                && visibleElements(PAYMENT_OPTIONS).isEmpty();
                    }
                    if (doneTapped) {
                        pending = "Done was tapped, but checkout completion is still visible";
                        return false;
                    }

                    By locator = receiptVisible ? RECEIPT_DONE : LEGACY_DONE;
                    var buttons = visibleElements(locator);
                    if (buttons.size() != 1) {
                        pending = "expected one visible " + locator + "; found " + buttons.size();
                        return false;
                    }
                    var done = buttons.getFirst();
                    if (!done.isEnabled()) {
                        pending = locator + " is disabled";
                        return false;
                    }

                    done.click();
                    doneTapped = true;
                    pending = "waiting for checkout completion to close after Done";
                    return false;
                } catch (StaleElementReferenceException refreshing) {
                    // The next poll checks the current screen before resolving another Done button.
                    pending = "the checkout screen or Done button refreshed before it could be verified";
                    return false;
                }
            }
        }

        Completion completion = new Completion();
        wait.withMessage(() -> "Could not finish checkout: " + completion.pending)
                .until(driver -> completion.poll());
        logger.log(System.Logger.Level.INFO, "Home screen verified after payment");
    }
}
