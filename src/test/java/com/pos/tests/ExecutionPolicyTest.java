package com.pos.tests;

import org.testng.Assert;
import org.testng.annotations.Test;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

public class ExecutionPolicyTest {
    @Test public void acceptsSerialAndRejectsParallelSuiteOrTest() {
        XmlSuite suite = new XmlSuite();
        BaseTest.requireSerialExecution(suite);
        suite.setParallel(XmlSuite.ParallelMode.METHODS);
        Assert.expectThrows(IllegalArgumentException.class, () -> BaseTest.requireSerialExecution(suite));
        suite.setParallel(XmlSuite.ParallelMode.NONE);
        XmlTest test = new XmlTest(suite);
        test.setParallel(XmlSuite.ParallelMode.CLASSES);
        Assert.expectThrows(IllegalArgumentException.class, () -> BaseTest.requireSerialExecution(suite));
    }
    @Test public void suiteHooksRejectParallelBeforeStartingAppium() throws Exception {
        String oldEmail = System.getProperty("report.email.enabled");
        String oldOutput = System.getProperty("report.output.directory");
        try {
            System.setProperty("report.email.enabled", "false");
            System.setProperty("report.output.directory", java.nio.file.Files.createTempDirectory("pos-policy-test-").toString());
            XmlSuite suite = new XmlSuite();
            suite.setName("Rejected parallel suite");
            suite.setParallel(XmlSuite.ParallelMode.METHODS);
            XmlTest test = new XmlTest(suite);
            test.setName("Rejected parallel test");
            test.setXmlClasses(java.util.List.of(new org.testng.xml.XmlClass(ParallelSuiteFixture.class)));
            org.testng.TestNG runner = new org.testng.TestNG();
            runner.setUseDefaultListeners(false);
            runner.setVerbose(0);
            runner.setXmlSuites(java.util.List.of(suite));
            java.util.List<Throwable> configurationErrors = new java.util.ArrayList<>();
            runner.addListener(new org.testng.IConfigurationListener() {
                @Override public void onConfigurationFailure(org.testng.ITestResult result) {
                    configurationErrors.add(result.getThrowable());
                }
            });
            runner.run();
            Assert.assertEquals(configurationErrors.size(), 1, "Only the deliberate parallel rejection should fail");
            Assert.assertTrue(configurationErrors.getFirst() instanceof IllegalArgumentException);
            Assert.assertTrue(configurationErrors.getFirst().getMessage().contains("parallel execution is unsupported"));
            Assert.assertNull(com.pos.drivers.DriverFactory.getDriver());
        } finally {
            if (oldEmail == null) System.clearProperty("report.email.enabled"); else System.setProperty("report.email.enabled", oldEmail);
            if (oldOutput == null) System.clearProperty("report.output.directory"); else System.setProperty("report.output.directory", oldOutput);
        }
    }
}
