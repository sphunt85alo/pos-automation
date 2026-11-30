package com.pos.tests;

import com.pos.drivers.AppiumServer;
import com.pos.drivers.DriverFactory;
import com.pos.listeners.FailureEvidence;
import com.pos.listeners.TestListener;
import com.pos.reporting.RunReportListener;
import com.pos.utils.ConfigManager;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.ITestContext;
import org.testng.ITestResult;
import org.testng.Reporter;
import org.testng.SkipException;
import org.testng.annotations.*;
import org.testng.xml.XmlSuite;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

@Listeners({TestListener.class, RunReportListener.class})
public class BaseTest {
    private static final System.Logger LOG = System.getLogger(BaseTest.class.getName());
    private static final AtomicBoolean SUITE_ACTIVE = new AtomicBoolean();
    private static final String OWNER = "com.pos.suite.owner";
    private static final String CART_UNVERIFIED = "com.pos.suite.cartUnverified";
    private static final String APP_RECOVERED = "com.pos.test.appRecovered";
    private static final By HOME_SCREEN = AppiumBy.accessibilityId("Screen.Home");
    private static final By PIN_SCREEN = AppiumBy.accessibilityId("Screen.PinVerification");
    private final AppiumServer appiumServer = new AppiumServer();

    @BeforeSuite(alwaysRun = true)
    @Parameters({"udid"})
    public void setUpSuite(@Optional("") String udid) {
        ITestContext context = currentContext();
        requireSerialExecution(context.getSuite().getXmlSuite());
        for (org.testng.ITestNGMethod method : context.getSuite().getAllMethods()) {
            if (method.getThreadPoolSize() > 1
                    || (method.getDataProviderMethod() != null && method.getDataProviderMethod().isParallel()))
                throw new IllegalArgumentException("Parallel test invocations cannot share one iPad session");
            requireSerialDataProviders(method.getRealClass());
            Test test = method.getConstructorOrMethod().getMethod().getAnnotation(Test.class);
            if (test != null && test.dataProviderClass() != Object.class)
                requireSerialDataProviders(test.dataProviderClass());
        }
        if (!SUITE_ACTIVE.compareAndSet(false, true))
            throw new IllegalStateException("Another suite owns the iPad session; use separate JVMs/devices for concurrent runs");
        context.getSuite().setAttribute(OWNER, this);
        try {
            startSession(udid);
            context.getSuite().setAttribute(TestListener.SUITE_DRIVER, DriverFactory.requireDriver());
        } catch (RuntimeException startupError) {
            try { appiumServer.close(); }
            catch (RuntimeException cleanupError) { startupError.addSuppressed(cleanupError); }
            context.getSuite().removeAttribute(OWNER);
            SUITE_ACTIVE.set(false);
            throw startupError;
        }
    }

    void startSession(String udid) {
        DriverFactory.initializeDriver(udid, appiumServer.start());
    }

    static void requireSerialExecution(XmlSuite suite) {
        if (suite.getParallel() != XmlSuite.ParallelMode.NONE
                || suite.getTests().stream().anyMatch(test -> test.getParallel() != XmlSuite.ParallelMode.NONE))
            throw new IllegalArgumentException("This suite reuses one iPad session; TestNG parallel execution is unsupported");
    }

    static void requireSerialDataProviders(Class<?> type) {
        requireSerialDataProviders(type, new java.util.HashSet<>());
    }

    private static void requireSerialDataProviders(Class<?> type, java.util.Set<Class<?>> inspected) {
        if (!inspected.add(type)) return;
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            Test classTest = current.getDeclaredAnnotation(Test.class);
            if (classTest != null && classTest.dataProviderClass() != Object.class
                    && classTest.dataProviderClass() != current)
                requireSerialDataProviders(classTest.dataProviderClass(), inspected);
            for (java.lang.reflect.Method method : current.getDeclaredMethods()) {
                DataProvider provider = method.getAnnotation(DataProvider.class);
                if (provider != null && provider.parallel())
                    throw new IllegalArgumentException("Parallel data providers cannot share one iPad session");
            }
        }
    }

    @BeforeMethod(alwaysRun = true)
    public void requireVerifiedCart(ITestContext context) {
        if (Boolean.TRUE.equals(context.getSuite().getAttribute(CART_UNVERIFIED)))
            throw new SkipException("The previous scenario could not verify a clean POS device state");
    }

    protected void markCartUnverified(ITestResult result) {
        result.getTestContext().getSuite().setAttribute(CART_UNVERIFIED, true);
    }

    /** Successful tests remain on Home; only failed tests trigger app recovery. */
    @AfterMethod(alwaysRun = true)
    public void recoverAppAfterFailure(ITestResult result) {
        Object value = result.getTestContext().getSuite().getAttribute(TestListener.SUITE_DRIVER);
        if (result.getStatus() != ITestResult.FAILURE || !(value instanceof IOSDriver driver)
                || driver.getSessionId() == null) return;
        try {
            restartAppForRecovery(result);
        } catch (RuntimeException recoveryError) {
            warn("Unable to restart POS application after failure", recoveryError);
        }
    }

    protected void restartAppForRecovery(ITestResult result) {
        if (Boolean.TRUE.equals(result.getAttribute(APP_RECOVERED))) return;
        IOSDriver driver = DriverFactory.requireDriver();
        resetApp();
        new WebDriverWait(driver, ConfigManager.timeout("wait.recovery.seconds", 15))
                .ignoring(StaleElementReferenceException.class)
                .until(ignored -> isVisible(driver, HOME_SCREEN) || isVisible(driver, PIN_SCREEN));
        result.setAttribute(APP_RECOVERED, true);
        FailureEvidence.note("App recovery", "POS application restarted after test failure.");
    }

    @AfterSuite(alwaysRun = true)
    public void tearDownSuite() {
        ITestContext context = currentContext();
        // TestNG may invoke inherited suite hooks on different test-class instances.
        Object owner = context.getSuite().getAttribute(OWNER);
        if (!(owner instanceof BaseTest resources)) return;
        try {
            if (Boolean.getBoolean("appium.timings.enabled")) captureAppiumTimings();
            try { DriverFactory.quitDriver(); }
            catch (RuntimeException quitError) { warn("Unable to close iOS driver", quitError); }
        } finally {
            try { resources.appiumServer.close(); }
            catch (RuntimeException stopError) { warn("Unable to stop Appium server", stopError); }
            finally {
                context.getSuite().removeAttribute(TestListener.SUITE_DRIVER);
                context.getSuite().removeAttribute(OWNER);
                SUITE_ACTIVE.set(false);
            }
        }
    }

    private static void captureAppiumTimings() {
        IOSDriver driver = DriverFactory.getDriver();
        if (driver == null || driver.getSessionId() == null) return;
        try {
            var events = driver.getEvents();
            Path directory = Path.of(System.getProperty("allure.results.directory", "results/allure-results"));
            Files.createDirectories(directory);
            Path output = Files.createTempFile(directory, "appium-events-", ".json");
            events.save(output);
            LOG.log(System.Logger.Level.INFO, "Appium event timings: {0}", output.toAbsolutePath());
        } catch (IOException | RuntimeException error) {
            LOG.log(System.Logger.Level.WARNING, "Unable to capture Appium event timings ({0})",
                    error.getClass().getSimpleName());
        }
    }

    // TestNG 7.10 does not allow native ITestContext parameter injection into suite hooks.
    private static ITestContext currentContext() {
        ITestResult result = Reporter.getCurrentTestResult();
        if (result == null || result.getTestContext() == null)
            throw new IllegalStateException("Suite lifecycle must be invoked by TestNG");
        return result.getTestContext();
    }

    public void resetApp() {
        IOSDriver driver = DriverFactory.requireDriver();
        String bundleId = ConfigManager.require("bundleId");
        driver.terminateApp(bundleId);
        driver.activateApp(bundleId);
    }

    private static boolean isVisible(IOSDriver driver, By locator) {
        return driver.findElements(locator).stream().anyMatch(WebElement::isDisplayed);
    }

    private static void warn(String action, RuntimeException error) {
        String message = action + " (" + error.getClass().getSimpleName() + ")";
        LOG.log(System.Logger.Level.WARNING, message);
        FailureEvidence.note("Lifecycle warning", message);
    }
}
