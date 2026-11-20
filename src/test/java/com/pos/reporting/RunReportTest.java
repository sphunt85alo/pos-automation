package com.pos.reporting;

import org.testng.Assert;
import org.testng.TestNG;
import org.testng.SkipException;
import org.testng.annotations.*;
import org.openqa.selenium.json.Json;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class RunReportTest {
    @Test public void customerReportUsesAddCustomerTitleAndExactScenarioNames() throws Exception {
        var rows = List.of(
                new RunReportListener.Row("com.pos.tests.CustomerSuite.addCustomerWithFullBirthday", "PASS", 1250, ""),
                new RunReportListener.Row("com.pos.tests.CustomerSuite.addCustomerWithMonthAndDay", "PASS", 2500, ""),
                new RunReportListener.Row("com.pos.tests.CustomerSuite.addCustomerWithRequiredFields", "BROKEN", 3000, "IllegalStateException"));
        String html = RunReportListener.render("PREVIEW — synthetic customer results", rows, 0, 6750);
        Assert.assertTrue(html.contains("<title>Add Customer</title>"));
        Assert.assertTrue(html.contains("<h1>Add Customer</h1>"));
        for (String heading : List.of("Test Scenarios", "Status", "Duration (Seconds)", "Error Type"))
            Assert.assertTrue(html.contains("<th>" + heading + "</th>"));
        Assert.assertTrue(html.contains("<td>add Customer With FullBirthday</td><td>PASS</td><td>1.25</td><td>N/A</td>"));
        Assert.assertTrue(html.contains("<td>addCustomer WithMonthAndDay</td><td>PASS</td><td>2.5</td><td>N/A</td>"));
        Assert.assertTrue(html.contains("<td>add Customer WithRequiredFields</td><td>BROKEN</td><td>3.0</td><td>IllegalStateException</td>"));
        Assert.assertFalse(html.contains("com.pos.tests.CustomerSuite"));
        for (var row : rows) {
            String method = row.name().substring(row.name().lastIndexOf('.') + 1);
            Assert.assertEquals(com.pos.tests.CustomerSuite.class.getMethod(method).getAnnotation(Test.class).description(),
                    ReportNames.scenarioName(row.name()));
        }
        Path output = Path.of("target/report-preview/customer"); Files.createDirectories(output);
        Files.writeString(output.resolve("report.html"), SummaryReport.write(output,
                "PREVIEW — synthetic customer results", rows, 6750, html));
        Map<?, ?> summary = new Json().toType(Files.readString(output.resolve("summary.json")), Map.class);
        Map<?, ?> suite = (Map<?, ?>) ((List<?>) summary.get("suites")).getFirst();
        Assert.assertEquals(suite.get("name"), "com.pos.tests.CustomerSuite");
        Assert.assertEquals(suite.get("displayName"), "Add Customer");
    }

    @Test public void failedScenariosAndCleanupAppearAtBottomWithoutChangingTotals() throws Exception {
        var rows = List.of(
                new RunReportListener.Row("com.pos.tests.SanitySuite.cleanUpEdpScenario", "CONFIGURATION FAIL", 500, "org.openqa.selenium.TimeoutException"),
                new RunReportListener.Row("com.pos.tests.SanitySuite.applyFtEmployeeDiscount", "BROKEN", 2000, "IllegalStateException"),
                new RunReportListener.Row("com.pos.tests.SanitySuite.simpleSale", "PASS", 1000, ""),
                new RunReportListener.Row("com.pos.tests.SanitySuite.edpRequiresIdConfirmation", "SKIP", 0, ""),
                new RunReportListener.Row("com.pos.tests.SanitySuite.anotherScenario", "FAIL", 100, "AssertionError"));
        String html = RunReportListener.render("PREVIEW — synthetic failure ordering", rows, 1, 3600);
        int pass = html.indexOf("<td>Simple Sale</td>"), skip = html.indexOf("<td>Role Validation for EDP Title Enable</td>");
        int broken = html.indexOf("<td>Apply FT Employee EDP Discount</td>"), failed = html.indexOf("<td>com.pos.tests.SanitySuite.anotherScenario</td>");
        int cleanup = html.indexOf("<td>EDP Clean Up</td>");
        Assert.assertTrue(pass >= 0 && pass < skip && skip < broken && broken < failed && failed < cleanup);
        Assert.assertFalse(html.contains("com.pos.tests.SanitySuite.cleanUpEdpScenario"));
        Assert.assertTrue(html.contains("<td>EDP Clean Up</td><td>CONFIGURATION FAIL</td><td>0.5</td><td>org.openqa.selenium.TimeoutException</td>"));
        Assert.assertEquals(SummaryReport.counts(rows, 3600).total(), 4L);
        Assert.assertEquals(SummaryReport.counts(rows, 3600).configurationFailures(), 1L);
        Assert.assertEquals(RunReportListener.status(rows), "FAIL");
        Path output = Path.of("target/report-preview/failures-last"); Files.createDirectories(output);
        Files.writeString(output.resolve("report.html"), SummaryReport.write(output,
                "PREVIEW — synthetic failure ordering", rows, 3600, html));
    }

    @Test public void nativeAllureNamesChangeWithoutChangingTestIdentity() throws Exception {
        var previous = io.qameta.allure.Allure.getLifecycle();
        var lifecycle = new io.qameta.allure.AllureLifecycle(new io.qameta.allure.FileSystemResultsWriter(
                Files.createTempDirectory("allure-display-test-")));
        String identity = "com.pos.tests.SanitySuite.applyFtEmployeeDiscount";
        var test = new io.qameta.allure.model.TestResult().setUuid(UUID.randomUUID().toString())
                .setName("Original title").setFullName(identity);
        test.getLabels().add(new io.qameta.allure.model.Label().setName("suite").setValue("Old suite"));
        test.getLabels().add(new io.qameta.allure.model.Label().setName("subSuite").setValue("Old class"));
        try {
            io.qameta.allure.Allure.setLifecycle(lifecycle);
            lifecycle.scheduleTestCase(test); lifecycle.startTestCase(test.getUuid());
            var result = proxy(org.testng.ITestResult.class, Map.of(
                    "getTestClass", proxy(org.testng.ITestClass.class, Map.of("getName", "com.pos.tests.SanitySuite")),
                    "getMethod", proxy(org.testng.ITestNGMethod.class, Map.of("getMethodName", "applyFtEmployeeDiscount"))));
            new com.pos.listeners.TestListener().beforeInvocation(
                    proxy(org.testng.IInvokedMethod.class, Map.of("isTestMethod", true)), result);
            Assert.assertEquals(test.getName(), "Apply FT Employee EDP Discount");
            Assert.assertEquals(test.getFullName(), identity);
            Assert.assertEquals(test.getLabels().stream().filter(l -> l.getName().equals("suite"))
                    .map(io.qameta.allure.model.Label::getValue).toList(), List.of("Sanity Suite"));
            Assert.assertFalse(test.getLabels().stream().anyMatch(l -> l.getName().equals("subSuite")));
            lifecycle.stopTestCase(test.getUuid());
        } finally { io.qameta.allure.Allure.setLifecycle(previous); }
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> methods) {
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (object, method, args) -> methods.get(method.getName())));
    }

    @Test public void sanityTableUsesRequestedTitlesColumnsAndNoErrorPlaceholder() throws Exception {
        var rows = List.of(
                new RunReportListener.Row("com.pos.tests.SanitySuite.simpleSale", "PASS", 1250, ""),
                new RunReportListener.Row("com.pos.tests.SanitySuite.applyFtEmployeeDiscount", "BROKEN", 2500, "org.openqa.selenium.TimeoutException"),
                new RunReportListener.Row("com.pos.tests.SanitySuite.edpRequiresIdConfirmation", "SKIP", 0, ""));
        String html = RunReportListener.render("preview", rows, 0, 3750);
        Assert.assertTrue(html.contains("<title>Sanity Suite</title>"));
        Assert.assertTrue(html.contains("<h1>Sanity Suite</h1>"));
        for (String heading : List.of("Test Scenarios", "Status", "Duration (Seconds)", "Error Type"))
            Assert.assertTrue(html.contains("<th>" + heading + "</th>"));
        Assert.assertTrue(html.contains("<td>Simple Sale</td><td>PASS</td><td>1.25</td><td>N/A</td>"));
        Assert.assertTrue(html.contains("<td>Apply FT Employee EDP Discount</td><td>BROKEN</td><td>2.5</td><td>org.openqa.selenium.TimeoutException</td>"));
        Assert.assertTrue(html.contains("<td>Role Validation for EDP Title Enable</td><td>SKIP</td><td>0.0</td><td>N/A</td>"));
        Assert.assertFalse(html.contains("com.pos.tests.SanitySuite"));
        Path output = Path.of("target/report-preview/sanity"); Files.createDirectories(output);
        Files.writeString(output.resolve("report.html"), SummaryReport.write(output,
                "PREVIEW — synthetic scenario results", rows, 3750,
                RunReportListener.render("PREVIEW — synthetic scenario results", rows, 0, 3750)));
        for (var row : rows) {
            String method = row.name().substring(row.name().lastIndexOf('.') + 1);
            String description = com.pos.tests.SanitySuite.class.getMethod(method).getAnnotation(Test.class).description();
            Assert.assertEquals(description, ReportNames.scenarioName(row.name()));
        }
    }

    @Test public void rendersEscapedFailuresAndIncompleteRuns() {
        var rows = List.of(new RunReportListener.Row("sale<script>", "FAIL", 1250, "AssertionError"));
        String html = RunReportListener.render("run", rows, 0, 2000);
        Assert.assertTrue(html.contains("sale&lt;script&gt;"));
        Assert.assertFalse(html.contains("sale<script>"));
        Assert.assertTrue(html.contains("Failed: 1"));
        Assert.assertEquals(RunReportListener.status(rows), "FAIL");
        Assert.assertEquals(RunReportListener.status(List.of()), "INCOMPLETE");
        Assert.assertEquals(RunReportListener.status(List.of(new RunReportListener.Row("sale", "SKIP", 0, ""))), "INCOMPLETE");
    }

    @Test public void graphPayloadContainsRecipientAndMatchingAttachment() {
        String html = "<h1>Sale & \"report\"</h1>";
        Map<?, ?> payload = new Json().toType(GraphMailSender.payload(List.of("test@example.com"), "Result", html), Map.class);
        Map<?, ?> message = (Map<?, ?>) payload.get("message");
        Assert.assertEquals(((Map<?, ?>) message.get("body")).get("content"), html);
        Map<?, ?> attachment = (Map<?, ?>) ((List<?>) message.get("attachments")).getFirst();
        Assert.assertEquals(new String(Base64.getDecoder().decode((String) attachment.get("contentBytes")), StandardCharsets.UTF_8), html);
        Map<?, ?> recipient = (Map<?, ?>) ((List<?>) message.get("toRecipients")).getFirst();
        Assert.assertEquals(((Map<?, ?>) recipient.get("emailAddress")).get("address"), "test@example.com");
    }

    @Test public void completedRunsCreateSeparateReportsIncludingSetupFailures() throws Exception {
        Path output = Files.createTempDirectory("pos-report-test-");
        String oldOutput = System.getProperty("report.output.directory");
        String oldEnabled = System.getProperty("report.email.enabled");
        try {
            System.setProperty("report.output.directory", output.toString());
            System.setProperty("report.email.enabled", "false");
            for (Class<?> fixture : List.of(MixedResults.class, SetupFailure.class)) {
                TestNG runner = new TestNG();
                runner.setUseDefaultListeners(false);
                runner.setVerbose(0);
                runner.setTestClasses(new Class<?>[]{fixture});
                runner.addListener(new RunReportListener());
                runner.run();
            }
            try (var files = Files.list(output)) {
                List<Path> runs = files.toList();
                Assert.assertEquals(runs.size(), 2);
                List<String> reports = new ArrayList<>();
                for (Path run : runs) {
                    reports.add(Files.readString(run.resolve("report.html")));
                    Map<?, ?> summary = new Json().toType(Files.readString(run.resolve("summary.json")), Map.class);
                    Assert.assertEquals(((Map<?, ?>) summary.get("overall")).get("status"), "FAIL");
                    Assert.assertTrue(Files.exists(run.resolve("overall.png")));
                    Assert.assertTrue(Files.readString(run.resolve("delivery-status.txt")).contains("DISABLED"));
                }
                Assert.assertTrue(reports.stream().anyMatch(r -> r.contains("Passed: 1 | Failed: 1 | Skipped: 1")));
                Assert.assertTrue(reports.stream().anyMatch(r -> r.contains("Configuration failures: 1")));
                Assert.assertTrue(reports.stream().noneMatch(r -> r.contains("private customer detail")));
            }
        } finally {
            restore("report.output.directory", oldOutput);
            restore("report.email.enabled", oldEnabled);
        }
    }
    private static void restore(String name, String value) {
        if (value == null) System.clearProperty(name); else System.setProperty(name, value);
    }
}
