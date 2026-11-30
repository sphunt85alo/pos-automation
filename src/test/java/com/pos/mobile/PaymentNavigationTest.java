package com.pos.mobile;

import com.pos.pages.HomePage;
import com.pos.pages.PaymentOptionsPage;
import com.pos.pages.PaymentCompletePage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class PaymentNavigationTest {
    @Test public void edpCheckoutWithIncorrectVisibilityUsesExactControlBoundsOnce() throws Exception {
        String old = System.getProperty("wait.element.seconds");
        System.setProperty("wait.element.seconds", "1");
        try (Fixture f = new Fixture()) {
            f.executor.hiddenCheckout = true;
            PaymentOptionsPage page = new PaymentOptionsPage(f.driver);
            page.selectCashPayment();
            AtomicInteger submissions = new AtomicInteger();
            page.selectTotalCashOption(() -> {
                Assert.assertEquals(f.executor.stage, 1);
                Assert.assertEquals(f.executor.coordinateTaps, 1);
                submissions.incrementAndGet();
            });
            Assert.assertEquals(submissions.get(), 1);
            Assert.assertEquals(f.executor.stage, 2);
            Assert.assertEquals(f.executor.coordinateTaps, 2);
            Assert.assertEquals(f.executor.cashTaps + f.executor.exactTaps, 0);
        } finally {
            if (old == null) System.clearProperty("wait.element.seconds"); else System.setProperty("wait.element.seconds", old);
        }
    }

    @Test public void accessibleCashAndExactPresetSubmitOnceWithoutCoordinateFallback() throws Exception {
        try (Fixture f = new Fixture()) {
            PaymentOptionsPage page = new PaymentOptionsPage(f.driver);
            page.selectCashPayment();
            AtomicInteger submissions = new AtomicInteger();
            page.selectTotalCashOption(() -> {
                Assert.assertEquals(f.executor.exactTaps, 0);
                submissions.incrementAndGet();
            });
            Assert.assertEquals(submissions.get(), 1);
            Assert.assertEquals(f.executor.cashTaps, 1);
            Assert.assertEquals(f.executor.exactTaps, 1);
            Assert.assertEquals(f.executor.coordinateTaps, 0);
        }
    }

    @Test public void anEmptyCartAloneCannotProvePaymentCompletion() throws Exception {
        String old = System.getProperty("wait.element.seconds");
        System.setProperty("wait.element.seconds", "1");
        try (Fixture f = new Fixture()) {
            f.executor.stage = 3;
            new HomePage(f.driver).waitUntilSaleCartEmpty();
            var error = Assert.expectThrows(TimeoutException.class,
                    () -> new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose());
            Assert.assertTrue(error.getMessage().contains("waiting for the receipt screen"));
            Assert.assertTrue(f.executor.doneTaps.isEmpty());
        } finally {
            if (old == null) System.clearProperty("wait.element.seconds"); else System.setProperty("wait.element.seconds", old);
        }
    }

    @Test public void anOpenCompletionScreenFailsAfterOneDoneTap() throws Exception {
        String old = System.getProperty("wait.element.seconds");
        System.setProperty("wait.element.seconds", "1");
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            var error = Assert.expectThrows(TimeoutException.class,
                    () -> new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose());
            Assert.assertTrue(error.getMessage().contains("waiting for checkout completion to close after Done"));
            Assert.assertEquals(f.executor.doneTaps, List.of("done"));
            Assert.assertEquals(f.executor.coordinateTaps, 0);
        } finally {
            if (old == null) System.clearProperty("wait.element.seconds"); else System.setProperty("wait.element.seconds", old);
        }
    }

    @Test public void doneClosesCheckoutAndTheCartIsReadyWithoutALockScreenControl() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.currentReceipt = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            new HomePage(f.driver).waitUntilSaleCartEmpty();
            Assert.assertEquals(f.executor.doneTaps, List.of("receipt-done"));
            Assert.assertEquals(f.executor.lockControlLookups, 0);
            Assert.assertEquals(f.executor.exactTaps, 0);
        }
    }

    @Test public void receiptPromptRequiresCompleteCheckoutBeforeCartIsReady() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.currentReceipt = true;
            f.executor.showReceiptPrompt = true;
            f.executor.staleAfterNavigation = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            Assert.assertEquals(f.executor.stage, 3, "The confirmation must dismiss the prompt");
            new HomePage(f.driver).waitUntilSaleCartEmpty();
            Assert.assertEquals(f.executor.doneTaps, List.of("receipt-done", "complete-checkout"));
            Assert.assertEquals(f.executor.exactTaps, 0);
        }
    }

    @Test public void staleDoneOnOpenReceiptReacquiresTheButtonOnce() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.currentReceipt = true;
            f.executor.staleBeforeNavigation = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            Assert.assertFalse(f.executor.staleBeforeNavigation);
            Assert.assertEquals(f.executor.doneTaps, List.of("receipt-done"));
        }
    }

    @Test public void receiptDoneWaitsForEnablementAndReacquiresAStaleButton() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.currentReceipt = true;
            f.executor.disableReceiptOnce = true;
            f.executor.refreshReceiptOnce = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            Assert.assertFalse(f.executor.disableReceiptOnce);
            Assert.assertFalse(f.executor.refreshReceiptOnce);
            Assert.assertEquals(f.executor.doneTaps, List.of("receipt-done"));
            Assert.assertEquals(f.executor.coordinateTaps, 0);
            Assert.assertEquals(f.executor.exactTaps, 0);
        }
    }

    @Test public void staleDoneTapCanHaveAlreadyClosedCheckout() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.currentReceipt = true;
            f.executor.staleAfterNavigation = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            Assert.assertEquals(f.executor.doneTaps, List.of("receipt-done"));
        }
    }

    @Test public void legacyDoneRemainsSupportedOnItsOwnScreen() throws Exception {
        try (Fixture f = new Fixture()) {
            f.executor.stage = 2;
            f.executor.legacyNavigatesHome = true;
            new PaymentCompletePage(f.driver).tapDoneAndWaitForCheckoutToClose();
            Assert.assertEquals(f.executor.doneTaps, List.of("done"));
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Executor executor = new Executor();
        final IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        Fixture() throws Exception { }
        public void close() { try { driver.quit(); } finally { executor.client.close(); } }
    }
    private static final class Executor extends HttpCommandExecutor {
        int stage, cashTaps, exactTaps, coordinateTaps, lockControlLookups;
        boolean hiddenCheckout;
        boolean currentReceipt, disableReceiptOnce, refreshReceiptOnce, staleAfterNavigation, legacyNavigatesHome;
        boolean showReceiptPrompt, staleBeforeNavigation;
        final List<String> doneTaps = new java.util.ArrayList<>();
        Executor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }
        Map<String,String> element(String id) { return Map.of("element-6066-11e4-a52e-4f735466cecf", id); }
        String lookup(String selector) {
            if (selector.startsWith("//*[@name='")) selector = selector.substring(11, selector.length() - 2);
            if (selector.equals("Screen.CheckoutSelectPayment.Cash")) return stage == 0 ? "cash" : null;
            if (selector.equals("Screen.AcceptCash.AmountReceivedOption1")) return stage == 1 ? "exact" : null;
            if (selector.equals("Screen.CheckoutComplete")) return stage == 2 && currentReceipt ? "receipt" : null;
            if (selector.equals("Screen.CheckoutComplete.DoneButton")) return stage == 2 && currentReceipt ? "receipt-done" : null;
            if (selector.equals("Screen.PaymentComplete")) return stage == 2 ? "complete" : null;
            if (selector.equals("Payment.Complete.Done")) return stage == 2 ? "done" : null;
            if (selector.equals("Component.Dialog")) return stage == 4 ? "dialog" : null;
            if (selector.equals("Screen.Cart.AddCustomerRow")) return stage == 3 ? "add-customer" : null;
            if (selector.endsWith(".lockScreen")) lockControlLookups++;
            if (selector.equals("Screen.Home")) return "background-home";
            return null;
        }
        @Override public Response execute(Command c) {
            String command = c.getName(); Object value = null;
            if (command.equals("newSession")) value = Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
            if (command.equals("findElement") || command.equals("findElements")) {
                String id = lookup(String.valueOf(c.getParameters().get("value")));
                if (command.equals("findElements")) value = id == null ? List.of() : List.of(element(id));
                else { if (id == null) throw new NoSuchElementException("missing"); value = element(id); }
            }
            if (command.equals("findChildElements")) {
                Assert.assertEquals(c.getParameters().get("id"), "dialog");
                String selector = String.valueOf(c.getParameters().get("value"));
                if (selector.contains("Customer may still be selecting receipt option"))
                    value = List.of(element("receipt-prompt-title"));
                else if (selector.contains("Component.Dialog.PrimaryButton") && selector.contains("Complete checkout"))
                    value = List.of(element("complete-checkout"));
                else throw new AssertionError("Unexpected checkout dialog selector");
            }
            if (command.equals("isElementDisplayed")) value = !hiddenCheckout;
            if (command.equals("isElementEnabled")) {
                value = true;
                if ("receipt-done".equals(c.getParameters().get("id"))) {
                    if (disableReceiptOnce) {
                        disableReceiptOnce = false;
                        value = false;
                    } else if (refreshReceiptOnce) {
                        refreshReceiptOnce = false;
                        throw new StaleElementReferenceException("Receipt re-rendered during enabled check");
                    }
                }
            }
            if (command.equals("getElementRect")) value = Map.of("x",108,"y",278,"width",252,"height",105);
            if (command.equals("getWindowRect") || command.equals("getCurrentWindowSize"))
                value = Map.of("x",0,"y",0,"width",1180,"height",820);
            if (command.equals("clickElement")) {
                switch (String.valueOf(c.getParameters().get("id"))) {
                    case "cash" -> { cashTaps++; stage = 1; }
                    case "exact" -> { exactTaps++; stage = 2; }
                    case "receipt-done" -> {
                        if (staleBeforeNavigation) {
                            staleBeforeNavigation = false;
                            throw new StaleElementReferenceException("Receipt re-rendered before the tap");
                        }
                        doneTaps.add("receipt-done");
                        stage = showReceiptPrompt ? 4 : 3;
                        if (staleAfterNavigation) throw new StaleElementReferenceException("Checkout UI changed during the tap");
                    }
                    case "complete-checkout" -> { doneTaps.add("complete-checkout"); stage = 3; }
                    case "done" -> {
                        doneTaps.add("done");
                        if (legacyNavigatesHome) stage = 3;
                    }
                }
            }
            if (command.equals("executeScript")) { coordinateTaps++; if (hiddenCheckout) stage++; }
            Response r = new Response(); r.setSessionId("payment-test"); r.setStatus(0); r.setState("success"); r.setValue(value); return r;
        }
    }
}
