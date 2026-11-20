package com.pos.data;

import org.testng.Assert;
import org.testng.annotations.Test;
import java.time.DateTimeException;
import java.time.MonthDay;
import java.util.HashMap;
import java.util.Map;
import java.nio.file.Path;
import java.nio.file.Files;
import java.io.IOException;

public class CustomerDataTest {
    private String previousSequenceFile;
    private Path sequenceDirectory;

    @org.testng.annotations.BeforeMethod
    public void isolateSequence() throws IOException {
        previousSequenceFile = System.getProperty("customer.sequenceFile");
        sequenceDirectory = Files.createTempDirectory("customer-data-test-");
        System.setProperty("customer.sequenceFile", sequenceDirectory.resolve("sequence").toString());
    }

    @org.testng.annotations.AfterMethod(alwaysRun = true)
    public void restoreSequence() throws IOException {
        if (previousSequenceFile == null) System.clearProperty("customer.sequenceFile");
        else System.setProperty("customer.sequenceFile", previousSequenceFile);
        if (sequenceDirectory != null) {
            Files.deleteIfExists(sequenceDirectory.resolve("sequence"));
            Files.deleteIfExists(sequenceDirectory);
        }
    }

    @Test public void scenariosKeepInputYearSeparateFromDefaultAndGenerateUniqueEmails() {
        CustomerData required = CustomerData.load(CustomerData.Scenario.REQUIRED);
        CustomerData monthDay = CustomerData.load(CustomerData.Scenario.MONTH_DAY);
        CustomerData full = CustomerData.load(CustomerData.Scenario.FULL_BIRTHDAY);
        Assert.assertNull(required.phone());
        Assert.assertNull(required.birthday());
        Assert.assertNull(required.yearToSelect());
        Assert.assertNull(required.expectedYear());
        Assert.assertNotNull(monthDay.phone());
        Assert.assertNotNull(monthDay.birthday());
        Assert.assertNull(monthDay.yearToSelect(), "Partial birthday must never select a year");
        Assert.assertNull(monthDay.expectedYear(), "Observed month/day-only birthday has no displayed year");
        Assert.assertNotNull(full.yearToSelect());
        Assert.assertEquals(full.yearToSelect(), full.expectedYear());
        Assert.assertNotEquals(required.email(), CustomerData.load(CustomerData.Scenario.REQUIRED).email());
        Assert.assertFalse(full.toString().contains(full.email()));
    }

    @Test public void scenarioOverridesAreValidatedBeforeUiActions() {
        Map<String, String> overrides = Map.of("customer.emailTemplate", "customer-{unique}@example.org",
                "customer.fullBirthday.year", "2000", "customer.fullBirthday.month", "2",
                "customer.fullBirthday.day", "29");
        Map<String, String> previous = new HashMap<>();
        overrides.forEach((key, value) -> { previous.put(key, System.getProperty(key)); System.setProperty(key, value); });
        try {
            CustomerData leap = CustomerData.load(CustomerData.Scenario.FULL_BIRTHDAY);
            Assert.assertEquals(leap.expectedYear(), Integer.valueOf(2000));
            Assert.assertEquals(leap.birthday(), MonthDay.of(2, 29));
            Assert.assertTrue(leap.email().endsWith("@example.org"));
            System.setProperty("customer.fullBirthday.year", "2001");
            Assert.expectThrows(DateTimeException.class, () -> CustomerData.load(CustomerData.Scenario.FULL_BIRTHDAY));
            System.setProperty("customer.emailTemplate", "fixed@example.org");
            Assert.expectThrows(IllegalArgumentException.class, () -> CustomerData.load(CustomerData.Scenario.REQUIRED));
        } finally {
            previous.forEach((key, value) -> { if (value == null) System.clearProperty(key); else System.setProperty(key, value); });
        }
    }

    @Test public void allCombinationsUseOneIncreasingNameSequenceAndShortUniqueEmails() {
        withOverrides(Map.of(
                "customer.emailTemplate", "{scenarioCode}{unique}@example.com",
                "customer.required.firstName", "SK", "customer.required.lastName", "Automation",
                "customer.monthDay.firstName", "SK{sequence}", "customer.monthDay.lastName", "Automation",
                "customer.fullBirthday.firstName", "SK{sequence}", "customer.fullBirthday.lastName", "Automation"), () -> {
            var emails = new java.util.HashSet<String>();
            var phones = new java.util.HashSet<String>();
            int expected = 1;
            for (int repeat = 0; repeat < 20; repeat++) {
                for (CustomerData.Scenario scenario : CustomerData.Scenario.values()) {
                    CustomerData data = CustomerData.load(scenario);
                    Assert.assertEquals(data.firstName(), "SK" + expected++);
                    Assert.assertEquals(data.lastName(), "Automation");
                    Assert.assertTrue(data.email().startsWith("c" + (scenario.ordinal() + 1)));
                    Assert.assertTrue(data.email().endsWith("@example.com"));
                    Assert.assertTrue(data.email().length() < 32, "Default email must stay compact");
                    Assert.assertTrue(emails.add(data.email()), "Emails must differ across invocations");
                    if (scenario == CustomerData.Scenario.REQUIRED) Assert.assertNull(data.phone());
                    else {
                        Assert.assertTrue(data.phone().matches("202[2-9][0-9]{6}"), "Generated phone must have ten digits");
                        Assert.assertTrue(phones.add(data.phone()), "Phones must differ across scenarios and invocations");
                        Assert.assertEquals(data.phone(), "202" + (2_000_000 + expected - 1));
                    }
                    Assert.assertFalse(data.toString().contains(data.firstName()));
                }
            }
        });
    }

    @Test public void rejectsFixedPhoneOverrides() {
        withOverrides(Map.of("customer.monthDay.phone", "2025550101"), () ->
                Assert.expectThrows(IllegalArgumentException.class,
                        () -> CustomerData.load(CustomerData.Scenario.MONTH_DAY)));
    }

    @Test public void phoneSequenceNeverWraps() throws IOException {
        Path counter = sequenceDirectory.resolve("sequence");
        Files.writeString(counter, "7999998");
        Assert.assertEquals(CustomerData.load(CustomerData.Scenario.MONTH_DAY).phone(), "2029999999");
        Assert.expectThrows(IllegalStateException.class,
                () -> CustomerData.load(CustomerData.Scenario.FULL_BIRTHDAY));
    }

    @Test public void legacyUniqueNameAndEmailScenarioTemplatesRemainSupported() {
        withOverrides(Map.of("customer.required.firstName", "Custom{unique}",
                "customer.required.lastName", "{unique}Family",
                "customer.emailTemplate", "{scenario}-{unique}@example.org"), () -> {
            CustomerData data = CustomerData.load(CustomerData.Scenario.REQUIRED);
            Assert.assertTrue(data.firstName().startsWith("Custom"));
            String suffix = data.firstName().substring("Custom".length());
            Assert.assertFalse(suffix.isBlank());
            Assert.assertEquals(data.lastName(), suffix + "Family");
            Assert.assertEquals(data.email(), "required-" + suffix + "@example.org");
        });
    }

    private static void withOverrides(Map<String, String> overrides, Runnable assertions) {
        Map<String, String> previous = new HashMap<>();
        overrides.forEach((key, value) -> {
            previous.put(key, System.getProperty(key));
            System.setProperty(key, value);
        });
        try { assertions.run(); }
        finally {
            previous.forEach((key, value) -> {
                if (value == null) System.clearProperty(key); else System.setProperty(key, value);
            });
        }
    }

    @Test public void rejectsInconsistentBirthdayExpectations() {
        Assert.expectThrows(IllegalArgumentException.class, () -> new CustomerData(
                "Test", "Customer", "test@example.com", null, null, 1990, 1990));
        Assert.expectThrows(IllegalArgumentException.class, () -> new CustomerData(
                "Test", "Customer", "test@example.com", "2025550101", MonthDay.of(5, 15), 1990, 1920));
    }
}
