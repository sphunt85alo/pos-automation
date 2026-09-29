package com.pos.listeners;

import io.appium.java_client.ios.IOSDriver;
import io.qameta.allure.Allure;
import org.openqa.selenium.OutputType;
import java.io.ByteArrayInputStream;

/** Best-effort diagnostics must never replace the original test/configuration failure. */
public final class FailureEvidence {
    private static final System.Logger LOG = System.getLogger(FailureEvidence.class.getName());
    private FailureEvidence() { }

    public static void capture(IOSDriver driver) {
        if (driver == null || driver.getSessionId() == null) return;
        attempt("Failure Screenshot", () -> Allure.addAttachment("Failure Screenshot", "image/png",
                new ByteArrayInputStream(driver.getScreenshotAs(OutputType.BYTES)), ".png"));
        attempt("Failure Page Source", () -> Allure.addAttachment("Failure Page Source", "application/xml",
                driver.getPageSource(), ".xml"));
    }

    public static void note(String title, String message) {
        attempt(title, () -> Allure.addAttachment(title, "text/plain", message));
    }

    static void attempt(String operation, Runnable action) {
        try { action.run(); }
        catch (RuntimeException error) {
            LOG.log(System.Logger.Level.WARNING, "{0} could not be recorded ({1})", operation, error.getClass().getSimpleName());
        }
    }
}
