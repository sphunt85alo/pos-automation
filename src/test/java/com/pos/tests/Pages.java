package com.pos.tests;

import com.pos.pages.AddCustomerPage;
import com.pos.pages.AssociateLoginPage;
import com.pos.pages.HomePage;
import io.appium.java_client.ios.IOSDriver;

public class Pages {
    private final IOSDriver driver;

    public Pages(IOSDriver driver) {
        this.driver = driver;
    }

    private AssociateLoginPage associateLoginPage;
    private HomePage homePage;
    private AddCustomerPage addCustomerPage;

    public AssociateLoginPage login(){
        if (associateLoginPage == null){
            associateLoginPage = new AssociateLoginPage(driver);
        }
        return associateLoginPage;
    }

    public HomePage homePage(){
        if(homePage == null){
            homePage = new HomePage(driver);
        }
        return homePage;
    }

    public AddCustomerPage addCustomerPage(){
        if(addCustomerPage == null){
            addCustomerPage = new AddCustomerPage(driver);
        }
        return addCustomerPage;
    }
}
