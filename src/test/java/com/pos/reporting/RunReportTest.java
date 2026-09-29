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
