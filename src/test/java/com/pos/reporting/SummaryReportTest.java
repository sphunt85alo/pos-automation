package com.pos.reporting;

import org.openqa.selenium.json.Json;
import org.testng.Assert;
import org.testng.annotations.Test;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;

public class SummaryReportTest {
    @Test public void configurationFailuresFailAnOtherwiseGreenChartWithoutAddingTests() {
        var rows = List.of(row("SanitySuite", "cash", "PASS"), row("SanitySuite", "cleanup", "CONFIGURATION FAIL"));
        var counts = SummaryReport.counts(rows, 2000);
        Assert.assertEquals(counts.total(), 1L);
        Assert.assertEquals(counts.passRate(), 100.0);
        Assert.assertEquals(counts.configurationFailures(), 1L);
        Assert.assertEquals(counts.status(), "FAIL");
        Assert.assertEquals(RunReportListener.status(rows), "FAIL");
    }

    @Test public void distinguishesAllPassSkippedOnlyEmptyAndBrokenResults() {
        Assert.assertEquals(SummaryReport.counts(List.of(row("Suite", "case", "PASS")), 1).status(), "PASS");
        Assert.assertEquals(SummaryReport.counts(List.of(row("Suite", "case", "SKIP")), 1).status(), "INCOMPLETE");
        Assert.assertNull(SummaryReport.counts(List.of(), 0).json().get("passRate"));
        Assert.assertEquals(SummaryReport.counts(List.of(row("Suite", "case", "BROKEN")), 1).status(), "FAIL");
        Assert.assertEquals(RunReportListener.status(List.of(row("Suite", "case", "BROKEN"))), "FAIL");
    }

    @Test public void writesPortablePreviewWithMatchingSuiteCountsAndPngCharts() throws Exception {
        Path output = Path.of("target/report-preview/current"); Files.createDirectories(output);
        var rows = List.of(row("SanitySuite", "cash", "PASS"), row("SanitySuite", "edp", "PASS"),
                row("SanitySuite", "id", "SKIP"), row("CustomerSuite", "create", "FAIL"),
                row("CustomerSuite", "lookup", "BROKEN"), row("CustomerSuite", "cleanup", "CONFIGURATION FAIL"));
        String html = SummaryReport.write(output, "PREVIEW — synthetic fixture results", rows, 10000,
                RunReportListener.render("PREVIEW — synthetic fixture results", rows, 1, 10000));
        Files.writeString(output.resolve("report.html"), html);
        Map<?, ?> summary = new Json().toType(Files.readString(output.resolve("summary.json")), Map.class);
        Map<?, ?> overall = (Map<?, ?>) summary.get("overall");
        Assert.assertEquals(((Number) overall.get("total")).intValue(), 5);
        Assert.assertEquals(((Number) overall.get("configurationFailures")).intValue(), 1);
        Assert.assertEquals(overall.get("status"), "FAIL");
        List<?> suites = (List<?>) summary.get("suites"); Assert.assertEquals(suites.size(), 2);
        long total = suites.stream().map(Map.class::cast).map(m -> (Number) m.get("total")).mapToLong(Number::longValue).sum();
        Assert.assertEquals(total, 5L);
        Assert.assertTrue(html.contains("data:image/png;base64,"));
        Assert.assertNotNull(ImageIO.read(output.resolve("overall.png").toFile()));
        Assert.assertTrue(Files.isRegularFile(output.resolve("suite-1.png")));
        Assert.assertTrue(Files.isRegularFile(output.resolve("suite-2.png")));
        Assert.assertFalse(html.contains("<script"));
        Assert.assertEquals(html.split("<section class=\"dashboard\">", -1).length - 1, 1,
                "Multi-suite reports must have one dashboard, not one copy per table");
        Assert.assertTrue(html.contains("<h2>Sanity Suite</h2>"));
        Assert.assertTrue(html.contains("<h2>Customer Suite</h2>"));
    }

    @Test public void perSuiteFlagAndUnsupportedSettingsAreEnforced() throws Exception {
        String key = "report.summary.chart.perSuite", old = System.getProperty(key);
        String group = System.getProperty("report.summary.groupBy");
        Path output = Files.createTempDirectory("summary-flags-");
        try {
            System.setProperty(key, "false");
            var rows = List.of(row("Suite<script>", "case", "PASS"));
            SummaryReport.write(output, "run", rows, 1, RunReportListener.render("run", rows, 0, 1));
            Assert.assertFalse(Files.exists(output.resolve("suite-1.png")));
            System.setProperty("report.summary.groupBy", "unsupported");
            Assert.expectThrows(IllegalArgumentException.class,
                    () -> SummaryReport.write(output, "run", rows, 1, ""));
        } finally {
            restore(key, old); restore("report.summary.groupBy", group);
        }
    }

    private static RunReportListener.Row row(String suite, String name, String status) {
        return new RunReportListener.Row(suite, suite + "." + name, status, 1000, "");
    }
    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key); else System.setProperty(key, value);
    }
}
