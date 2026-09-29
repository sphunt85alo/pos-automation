package com.pos.pages;

import io.appium.java_client.AppiumBy;
import com.pos.mobile.IpadCheckoutLayout;
import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Point;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.List;

public class PaymentCompletePage extends BasePage {

    private static final By HOME_SCREEN = AppiumBy.accessibilityId("Screen.Home");
    private static final By PAYMENT_COMPLETE_SCREEN =
            AppiumBy.accessibilityId("Screen.PaymentComplete");
    private static final By DONE_BUTTON =
            AppiumBy.accessibilityId("Payment.Complete.Done");
    private static final By DONE_BUTTON_BY_LABEL = AppiumBy.iOSNsPredicateString(
            "type == 'XCUIElementTypeButton' AND visible == 1 "
                    + "AND (name == 'Done' OR label == 'Done')");

    public PaymentCompletePage(IOSDriver driver) {
        super(driver);
    }

    /** Completes the paid sale and returns only after the Home screen is visible. */
    public void finishSaleAndReturnHome() {
        waitForPaymentCompleteSignal();
        Point done = IpadCheckoutLayout.done(driver.manage().window().getSize());

        if (!clickAccessibleDone()) {
            tap(done);
        }

        try {
            wait.until(ExpectedConditions.visibilityOfElementLocated(HOME_SCREEN));
        } catch (TimeoutException firstAttempt) {
            // A tap may arrive while the paid-screen animation is finishing.
            // Retry the reliable coordinate target once, then fail clearly.
            tap(done);
            try {
                wait.until(ExpectedConditions.visibilityOfElementLocated(HOME_SCREEN));
            } catch (TimeoutException secondAttempt) {
                throw new TimeoutException(
                        "The payment completion action did not return to the Home screen.",
                        secondAttempt);
            }
        }
        logger.log(System.Logger.Level.INFO, "Home screen verified after payment");
    }

    /**
     * Allow a short payment animation window for builds that expose a stable
     * completion marker. Current builds expose neither marker, so this bounded
     * wait falls through to the proven coordinate strategy.
     */
    private void waitForPaymentCompleteSignal() {
        try {
            new WebDriverWait(driver, ConfigManager.timeout("wait.payment.marker.seconds", 2)).until(ignored ->
                    isVisible(PAYMENT_COMPLETE_SCREEN)
                            || isVisible(DONE_BUTTON)
                            || isVisible(DONE_BUTTON_BY_LABEL));
        } catch (TimeoutException noAccessibleMarker) {
            logger.log(System.Logger.Level.DEBUG,
                    "No accessible payment-completion marker; using the existing iPad fallback");
        }
    }

    private boolean clickAccessibleDone() {
        List<WebElement> doneButtons = visibleElements(DONE_BUTTON).stream().filter(WebElement::isEnabled).toList();
        if (doneButtons.isEmpty()) {
            doneButtons = visibleElements(DONE_BUTTON_BY_LABEL).stream().filter(WebElement::isEnabled).toList();
        }

        if (doneButtons.size() > 1) {
            throw new IllegalStateException("Multiple enabled Done buttons; payment completion is ambiguous");
        }
        return doneButtons.stream()
                .filter(WebElement::isDisplayed)
                .filter(WebElement::isEnabled)
                .findFirst()
                .map(doneButton -> {
                    doneButton.click();
                    return true;
                })
                .orElse(false);
    }

}
