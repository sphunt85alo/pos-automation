package com.pos.reporting;

import com.pos.utils.ConfigManager;
import org.testng.*;
import org.testng.xml.XmlSuite;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** One report and one delivery attempt per completed TestNG invocation, including IDE runs. */
public class RunReportListener implements IReporter {
    private static final System.Logger LOG = System.getLogger(RunReportListener.class.getName());
    record Row(String suite, String name, String status, long millis, String error) {
        Row(String name, String status, long millis, String error) {
            this(name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : "Unspecified", name, status, millis, error);
        }
    }

    @Override
    public void generateReport(List<XmlSuite> xmlSuites, List<ISuite> suites, String outputDirectory) {
        Path directory = null;
        try {
            String runId = Instant.now().toString().replace(':', '-') + "-" + UUID.randomUUID().toString().substring(0, 8);
            directory = Path.of(setting("report.output.directory", "results/run-reports"), runId);
            Files.createDirectories(directory);
            List<Row> rows = new ArrayList<>();
            int configurationFailures = 0;
            long start = Long.MAX_VALUE, end = 0;
            for (ISuite suite : suites) for (ISuiteResult result : suite.getResults().values()) {
                ITestContext context = result.getTestContext();
                start = Math.min(start, context.getStartDate().getTime());
                end = Math.max(end, context.getEndDate().getTime());
                add(rows, context.getPassedTests(), "PASS");
                add(rows, context.getFailedTests(), "FAIL");
                add(rows, context.getSkippedTests(), "SKIP");
                add(rows, context.getFailedButWithinSuccessPercentageTests(), "FAIL");
                configurationFailures += context.getFailedConfigurations().size();
                add(rows, context.getFailedConfigurations(), "CONFIGURATION FAIL");
                add(rows, context.getSkippedConfigurations(), "CONFIGURATION SKIP");
            }
            rows.sort(Comparator.comparing(Row::name).thenComparing(Row::status));
            String status = status(rows);
            long duration = end >= start ? end - start : 0;
            writeAllureEnvironment();
            String html = render(runId, rows, configurationFailures, duration);
            String emailHtml = html; // Keep the existing table email compatible with mail clients.
            if (ConfigManager.getBoolean("report.summary.enabled", true))
                html = SummaryReport.write(directory, runId, rows, duration, html);
            Files.writeString(directory.resolve("report.html"), html);
            LOG.log(System.Logger.Level.INFO, "Run report: {0}", directory.resolve("report.html").toAbsolutePath());
            if (!Boolean.parseBoolean(setting("report.email.enabled", "true"))) {
                writeStatus(directory, "DISABLED: report.email.enabled=false");
                return;
            }
            if (!setting("report.email.provider", "microsoft365").equals("microsoft365")
                    || !setting("report.email.sendOn", "every-run").equals("every-run"))
                throw new IllegalArgumentException("Supported delivery: microsoft365 / every-run");
            List<String> recipients = Arrays.stream(setting("report.email.to", "shashank.kondoor@vendor.aloyoga.com").split(","))
                    .map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
            String sender = System.getenv("M365_SENDER");
            if (sender == null || sender.isBlank()) sender = setting("report.email.from", "");
            new GraphMailSender().send(sender, recipients, "[" + status + "] POS test report | " + runId, emailHtml);
            writeStatus(directory, "ACCEPTED: Microsoft Graph accepted the email; final mailbox delivery is not confirmed.");
        } catch (Exception | LinkageError e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            // Do not log response bodies, tokens or arbitrary exception messages containing secrets.
            String message = "REPORT/EMAIL ERROR: " + e.getClass().getSimpleName();
            if (e instanceof IllegalArgumentException || e instanceof java.io.IOException)
                message += " (check sender/authentication, network, permissions and report output access)";
            LOG.log(System.Logger.Level.WARNING, message);
            if (directory != null) try { writeStatus(directory, message); }
            catch (java.io.IOException statusError) {
                LOG.log(System.Logger.Level.WARNING, "Unable to persist delivery status ({0})", statusError.getClass().getSimpleName());
            }
        }
    }

    private static void add(List<Row> rows, IResultMap results, String status) {
        for (ITestResult result : results.getAllResults()) {
            Throwable error = result.getThrowable();
            // Exception type is safe for distribution; full messages/stack traces stay in Allure.
            String outcome = status.equals("FAIL") && !(error instanceof AssertionError) ? "BROKEN" : status;
            rows.add(new Row(result.getTestClass().getName(),
                    result.getTestClass().getName() + "." + result.getMethod().getMethodName(), outcome, Math.max(0, result.getEndMillis() - result.getStartMillis()),
                    error == null ? "" : error.getClass().getName()));
        }
    }

    static String status(List<Row> rows) {
        if (rows.stream().anyMatch(r -> r.status().contains("FAIL") || r.status().equals("BROKEN"))) return "FAIL";
        if (rows.isEmpty() || rows.stream().anyMatch(r -> r.status().contains("SKIP"))) return "INCOMPLETE";
        return "PASS";
    }

    static String render(String runId, List<Row> rows, int configurationFailures, long duration) {
        long passed = rows.stream().filter(r -> r.status().equals("PASS")).count();
        long failed = rows.stream().filter(r -> r.status().equals("FAIL")).count();
        long broken = rows.stream().filter(r -> r.status().equals("BROKEN")).count();
        long skipped = rows.stream().filter(r -> r.status().equals("SKIP")).count();
        Map<String, List<Row>> suites = new TreeMap<>();
        for (Row row : rows) suites.computeIfAbsent(row.suite(), ignored -> new ArrayList<>()).add(row);
        String title = suites.size() == 1 ? ReportNames.suiteName(suites.keySet().iterator().next()) : "Test Suite Results";
        StringBuilder html = new StringBuilder("<!doctype html><html><head><meta charset=\"UTF-8\"><title>")
                .append(escape(title)).append("</title></head><body style=\"font-family:Arial,sans-serif;color:#243247\">");
        html.append("<h1>").append(escape(title)).append("</h1><p>Status: ").append(status(rows))
                .append("</p><p>Run: ").append(escape(runId))
                .append("</p><p>Total tests: ").append(passed + failed + broken + skipped).append(" | Passed: ").append(passed)
                .append(" | Failed: ").append(failed).append(" | Skipped: ").append(skipped)
                .append(" | Broken: ").append(broken)
                .append(" | Configuration failures: ").append(configurationFailures)
                .append("</p><p>Run duration: ").append(duration / 1000.0).append(" seconds</p>");
        for (String key : List.of("report.environment", "deviceName", "platformName", "platformVersion", "bundleId", "report.app.version", "report.build"))
            html.append("<p>").append(escape(key)).append(": ").append(escape(setting(key, "Not specified"))).append("</p>");
        html.append("<!-- suite-results -->");
        for (var suite : suites.entrySet()) {
            if (suites.size() > 1) html.append("<h2>").append(escape(ReportNames.suiteName(suite.getKey()))).append("</h2>");
            html.append("<table cellpadding=\"8\" cellspacing=\"0\" border=\"1\"><tr><th>Test Scenarios</th><th>Status</th><th>Duration (Seconds)</th><th>Error Type</th></tr>");
            // Stable ordering keeps other rows in place; failed cleanup follows failed scenarios.
            List<Row> ordered = suite.getValue().stream().sorted(Comparator.comparingInt(row -> switch (row.status()) {
                case "FAIL", "BROKEN" -> 1;
                case "CONFIGURATION FAIL" -> 2;
                default -> 0;
            })).toList();
            for (Row row : ordered) html.append("<tr><td>").append(escape(ReportNames.scenarioName(row.name()))).append("</td><td>")
                    .append(escape(row.status())).append("</td><td>").append(row.millis() / 1000.0)
                    .append("</td><td>").append(escape(row.error() == null || row.error().isBlank() ? "N/A" : row.error())).append("</td></tr>");
            html.append("</table>");
        }
        html.append("<p>Detailed steps, stack traces and available failure evidence remain in Allure. Customer data and test parameters are omitted from this email.</p>");
        String url = setting("report.allure.url", "");
        if (url.startsWith("https://")) html.append("<p><a href=\"").append(escape(url)).append("\">Open detailed Allure report</a></p>");
        return html.append("</body></html>").toString();
    }

    static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
    private static String setting(String key, String fallback) { return ConfigManager.getProperty(key, fallback); }
    private static void writeAllureEnvironment() throws java.io.IOException {
        Path results = Path.of(System.getProperty("allure.results.directory", "results/allure-results"));
        Files.createDirectories(results);
        Properties environment = new Properties();
        for (String key : List.of("report.environment", "deviceName", "platformName", "platformVersion",
                "bundleId", "report.app.version", "report.build"))
            environment.setProperty(key, setting(key, "Not specified"));
        try (var output = Files.newOutputStream(results.resolve("environment.properties"))) {
            environment.store(output, "Non-sensitive POS test environment");
        }
    }
    private static void writeStatus(Path directory, String message) throws java.io.IOException {
        Files.writeString(directory.resolve("delivery-status.txt"), Instant.now() + " " + message + System.lineSeparator());
        LOG.log(System.Logger.Level.INFO, message);
    }
}
