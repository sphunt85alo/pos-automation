package com.pos.tests;

import com.pos.pages.AddCustomerPage;
import com.pos.pages.AssociateLoginPage;
import com.pos.pages.CartItemEditorPage;
import com.pos.pages.HomePage;
import com.pos.pages.PaymentCompletePage;
import com.pos.pages.PaymentOptionsPage;
import io.appium.java_client.ios.IOSDriver;

/** Page objects scoped to a single test invocation; never share across sessions. */
public final class Pages {
    private final IOSDriver driver;

    public Pages(IOSDriver driver) {
        this.driver = java.util.Objects.requireNonNull(driver, "Pages require an initialized iOS driver");
    }

    private AssociateLoginPage associateLoginPage;
    private HomePage homePage;
    private AddCustomerPage addCustomerPage;
    private CartItemEditorPage cartItemEditorPage;
    private PaymentOptionsPage paymentOptionsPage;
    private PaymentCompletePage paymentCompletePage;

    public AssociateLoginPage login() {
        if (associateLoginPage == null) {
            associateLoginPage = new AssociateLoginPage(driver);
        }
        return associateLoginPage;
    }

    public HomePage homePage() {
        if (homePage == null) {
            homePage = new HomePage(driver);
        }
        return homePage;
    }

    public AddCustomerPage addCustomerPage() {
        if (addCustomerPage == null) {
            addCustomerPage = new AddCustomerPage(driver);
        }
        return addCustomerPage;
    }

    public PaymentOptionsPage paymentOptionsPage() {
        if (paymentOptionsPage == null) {
            paymentOptionsPage = new PaymentOptionsPage(driver);
        }
        return paymentOptionsPage;
    }

    public CartItemEditorPage cartItemEditorPage() {
        if (cartItemEditorPage == null) {
            cartItemEditorPage = new CartItemEditorPage(driver);
        }
        return cartItemEditorPage;
    }

    public PaymentCompletePage paymentCompletePage() {
        if (paymentCompletePage == null) {
            paymentCompletePage = new PaymentCompletePage(driver);
        }
        return paymentCompletePage;
    }
}
