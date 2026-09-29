package com.pos.listeners;

import io.appium.java_client.ios.IOSDriver;
import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.ITestResult;

public final class TestListener implements IInvokedMethodListener {
    public static final String SUITE_DRIVER = "com.pos.suite.driver";

    @Override public void afterInvocation(IInvokedMethod method, ITestResult result) {
        if (result.getStatus() != ITestResult.FAILURE) return;
        // Includes @Before/@After failures while a session is available. Using the suite
        // attribute prevents a rejected concurrent suite from capturing another device.
        Object session = result.getTestContext().getSuite().getAttribute(SUITE_DRIVER);
        if (session instanceof IOSDriver driver) FailureEvidence.capture(driver);
    }
}
