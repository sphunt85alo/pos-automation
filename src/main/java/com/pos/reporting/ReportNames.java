package com.pos.reporting;

import java.util.Map;

/** Presentation names only; Java method identities and test selection stay unchanged. */
public final class ReportNames {
    private static final Map<String, String> SCENARIOS = Map.of(
            "com.pos.tests.SanitySuite.simpleSale", "Simple Sale",
            "com.pos.tests.SanitySuite.applyFtEmployeeDiscount", "Apply FT Employee EDP Discount",
            "com.pos.tests.SanitySuite.edpRequiresIdConfirmation", "Role Validation for EDP Title Enable",
            "com.pos.tests.SanitySuite.cleanUpEdpScenario", "EDP Clean Up",
            "com.pos.tests.SanitySuite.cleanUpSimpleSale", "Simple Sale Clean Up",
            "com.pos.tests.CustomerSuite.addCustomerWithFullBirthday", "add Customer With FullBirthday",
            "com.pos.tests.CustomerSuite.addCustomerWithMonthAndDay", "addCustomer WithMonthAndDay",
            "com.pos.tests.CustomerSuite.addCustomerWithRequiredFields", "add Customer WithRequiredFields");

    private ReportNames() { }

    public static String scenarioName(String method) { return SCENARIOS.getOrDefault(method, method); }

    public static String suiteName(String suite) {
        // Requested presentation title; grouping and selectors retain the CustomerSuite identity.
        if (suite.equals("com.pos.tests.CustomerSuite")) return "Add Customer";
        String simple = suite.substring(suite.lastIndexOf('.') + 1);
        return simple.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
    }
}
