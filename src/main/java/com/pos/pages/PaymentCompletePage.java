package com.pos.pages;

import io.qameta.allure.Allure;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;

public class PaymentCompletePage extends BasePage {

    private static final By PAYMENT_OPTIONS = AppiumBy.accessibilityId("Screen.CheckoutSelectPayment");
    private static final By ACCEPT_CASH = AppiumBy.accessibilityId("Screen.AcceptCash");
    private static final By SEND_RECEIPT = AppiumBy.accessibilityId("Screen.CheckoutComplete");
    private static final By RECEIPT_DONE = AppiumBy.accessibilityId("Screen.CheckoutComplete.DoneButton");
    private static final By LEGACY_COMPLETE = AppiumBy.accessibilityId("Screen.PaymentComplete");
    private static final By LEGACY_DONE = AppiumBy.accessibilityId("Payment.Complete.Done");
    private static final By DIALOG = AppiumBy.accessibilityId("Component.Dialog");
    private static final By RECEIPT_PROMPT_TITLE = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeStaticText' AND name == 'Component.Dialog.Title'"
                    + " AND label == 'Customer may still be selecting receipt option'");
    private static final By COMPLETE_CHECKOUT = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND name == 'Component.Dialog.PrimaryButton'"
                    + " AND label == 'Complete checkout'");

    public PaymentCompletePage(IOSDriver driver) {
        super(driver);
    }

    /** Dismisses the completion screen and confirms the receipt prompt when it appears. */
    public void tapDoneAndWaitForCheckoutToClose() {
        class Completion {
            private int doneAttempts;
            private boolean doneWasStale;
            private boolean confirmationAttempted;
            private String pending = "waiting for the receipt screen";

            boolean poll() {
                try {
                    // The dialog can cover the completion screen, making that screen appear dismissed.
                    if (doneAttempts > 0) {
                        var dialogs = visibleElements(DIALOG);
                        if (!dialogs.isEmpty()) {
                            if (dialogs.size() == 1) confirmReceiptPrompt(dialogs.getFirst());
                            else pending = "waiting for one checkout dialog";
                            return false;
                        }
                    }

                    boolean receiptVisible = !visibleElements(SEND_RECEIPT).isEmpty();
                    boolean legacyVisible = !receiptVisible && !visibleElements(LEGACY_COMPLETE).isEmpty();
                    if (doneAttempts > 0 && !receiptVisible && !legacyVisible)
                        return visibleElements(ACCEPT_CASH).isEmpty() && visibleElements(PAYMENT_OPTIONS).isEmpty();
                    if (!receiptVisible && !legacyVisible) return false;
                    if (doneAttempts > 0 && (!doneWasStale || doneAttempts >= 2 || confirmationAttempted)) return false;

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

                    // A stale response can arrive after navigation. Observe the dialog and screens first.
                    doneAttempts++;
                    doneWasStale = false;
                    pending = "waiting for checkout completion to close after Done";
                    try {
                        done.click();
                    } catch (StaleElementReferenceException refreshing) {
                        doneWasStale = true;
                    }
                    return false;
                } catch (StaleElementReferenceException refreshing) {
                    return false;
                }
            }

            private void confirmReceiptPrompt(WebElement dialog) {
                if (confirmationAttempted) {
                    pending = "waiting for the receipt prompt to close after Complete checkout";
                    return;
                }
                pending = "waiting for the receipt prompt's enabled Complete checkout button";
                if (dialog.findElements(RECEIPT_PROMPT_TITLE).stream().noneMatch(WebElement::isDisplayed)) {
                    pending = "waiting for the checkout dialog to show the receipt prompt";
                    return;
                }
                var actions = dialog.findElements(COMPLETE_CHECKOUT).stream()
                        .filter(WebElement::isDisplayed).toList();
                if (actions.size() != 1 || !actions.getFirst().isEnabled()) return;
                confirmationAttempted = true;
                Allure.step("Confirm receipt prompt with Complete checkout", actions.getFirst()::click);
            }
        }

        Completion completion = new Completion();
        wait.withMessage(() -> "Could not finish checkout: " + completion.pending)
                .until(driver -> completion.poll());
        logger.log(System.Logger.Level.INFO, "Checkout closed after Done");
    }
}
