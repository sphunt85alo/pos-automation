package com.pos.listeners;

import io.appium.java_client.ios.IOSDriver;
import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.ITestResult;
import com.pos.reporting.ReportNames;
import io.qameta.allure.Allure;
import io.qameta.allure.model.Label;

public final class TestListener implements IInvokedMethodListener {
    public static final String SUITE_DRIVER = "com.pos.suite.driver";

    @Override public void beforeInvocation(IInvokedMethod method, ITestResult result) {
        if (!method.isTestMethod()) return;
        String suite = result.getTestClass().getName();
        String identity = suite + "." + result.getMethod().getMethodName();
        Allure.getLifecycle().updateTestCase(test -> {
            test.getLabels().removeIf(label -> label.getName().equals("suite") || label.getName().equals("subSuite"));
            test.getLabels().add(new Label().setName("suite").setValue(ReportNames.suiteName(suite)));
            String display = ReportNames.scenarioName(identity);
            if (!display.equals(identity)) test.setName(display);
        });
    }

    @Override public void afterInvocation(IInvokedMethod method, ITestResult result) {
        if (result.getStatus() != ITestResult.FAILURE) return;
        // Includes @Before/@After failures while a session is available. Using the suite
        // attribute prevents a rejected concurrent suite from capturing another device.
        Object session = result.getTestContext().getSuite().getAttribute(SUITE_DRIVER);
        if (session instanceof IOSDriver driver) FailureEvidence.capture(driver);
    }
}
