package com.pos.tests;

import io.qameta.allure.testng.AllureTestNg;
import org.testng.Assert;
import org.testng.IAnnotationTransformer;
import org.testng.ITestResult;
import org.testng.TestListenerAdapter;
import org.testng.TestNG;
import org.testng.annotations.IListenersAnnotation;
import org.testng.annotations.Test;
import org.testng.xml.XmlClass;
import org.testng.xml.XmlSuite;
import org.testng.xml.XmlTest;

import java.util.List;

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
    @Test public void suiteHooksRejectParallelSuiteBeforeStartingAppium() {
        assertRejected(ParallelSuiteFixture.class, "regularInvocation", XmlSuite.ParallelMode.METHODS,
                "parallel execution is unsupported");
    }

    @Test public void suiteHooksRejectParallelDataProvidersBeforeStartingAppium() {
        assertRejected(ParallelProviderFixture.class, "providedInvocation", XmlSuite.ParallelMode.NONE,
                "Parallel data providers cannot share one iPad session");
    }

    @Test public void suiteHooksRejectPooledInvocationsBeforeStartingAppium() {
        assertRejected(PooledInvocationsFixture.class, "pooledInvocation", XmlSuite.ParallelMode.NONE,
                "Parallel test invocations cannot share one iPad session");
    }

    private static void assertRejected(Class<? extends SessionStartupFixture> fixtureClass, String testMethod,
                                       XmlSuite.ParallelMode mode, String expectedMessage) {
        XmlSuite suite = new XmlSuite();
        suite.setName("Execution policy fixture " + testMethod);
        suite.setParallel(mode);
        XmlTest test = new XmlTest(suite);
        test.setName("Rejected " + testMethod);
        test.setXmlClasses(List.of(new XmlClass(fixtureClass)));

        TestNG runner = new TestNG();
        runner.setUseDefaultListeners(false);
        runner.setListenersToSkipFromBeingWiredInViaServiceLoaders(AllureTestNg.class.getName());
        runner.addListener(new IAnnotationTransformer() {
            @Override
            public void transform(IListenersAnnotation annotation, Class<?> testClass) {
                annotation.setValue(java.util.Arrays.copyOf(annotation.getValue(), 0));
            }
        });
        runner.setVerbose(0);
        runner.setXmlSuites(List.of(suite));
        TestListenerAdapter results = new TestListenerAdapter();
        runner.addListener(results);
        runner.run();

        Assert.assertEquals(results.getConfigurationFailures().size(), 1);
        ITestResult failure = results.getConfigurationFailures().getFirst();
        Assert.assertEquals(failure.getMethod().getMethodName(), "setUpSuite");
        SessionStartupFixture instance = fixtureClass.cast(failure.getInstance());
        Assert.assertEquals(instance.startupCalls, 0, "Session startup must be untouched");
        Assert.assertEquals(instance.bodyCalls.get(), 0, "The rejected test body must never execute");
        Assert.assertTrue(failure.getThrowable() instanceof IllegalArgumentException, String.valueOf(failure.getThrowable()));
        Assert.assertTrue(failure.getThrowable().getMessage().contains(expectedMessage), failure.getThrowable().getMessage());
        Assert.assertFalse(results.getSkippedTests().isEmpty(), "TestNG must report a skipped scenario");
        for (ITestResult skipped : results.getSkippedTests()) {
            Assert.assertEquals(skipped.getMethod().getMethodName(), testMethod);
        }
        Assert.assertTrue(results.getPassedTests().isEmpty());
        Assert.assertTrue(results.getFailedTests().isEmpty());
    }
}
