package com.pos.reporting;

import com.pos.utils.ConfigManager;
import org.openqa.selenium.json.Json;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.*;

/** Local, self-contained suite dashboard. Configuration events never inflate test charts. */
final class SummaryReport {
    private static final List<String> STATUSES = List.of("PASS", "FAIL", "BROKEN", "SKIP");
    private static final List<Color> COLORS = List.of(new Color(0x22845a), new Color(0xcf4454),
            new Color(0xd68b19), new Color(0x8794a8));

    record Counts(long passed, long failed, long broken, long skipped,
                  long configurationFailures, long configurationSkipped, long durationMillis) {
        long total() { return passed + failed + broken + skipped; }
        double passRate() { return total() == 0 ? 0 : 100.0 * passed / total(); }
        String status() {
            if (failed + broken + configurationFailures > 0) return "FAIL";
            return total() == 0 || skipped + configurationSkipped > 0 ? "INCOMPLETE" : "PASS";
        }
        Map<String, Object> json() {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("status", status()); values.put("total", total());
            values.put("passed", passed); values.put("failed", failed); values.put("broken", broken);
            values.put("skipped", skipped); values.put("configurationFailures", configurationFailures);
            values.put("configurationSkipped", configurationSkipped);
            values.put("passRate", total() == 0 ? null : passRate()); values.put("durationMillis", durationMillis);
            return values;
        }
    }

    static Counts counts(List<RunReportListener.Row> rows, long duration) {
        return new Counts(count(rows, "PASS"), count(rows, "FAIL"), count(rows, "BROKEN"), count(rows, "SKIP"),
                count(rows, "CONFIGURATION FAIL"), count(rows, "CONFIGURATION SKIP"), duration);
    }

    private static long count(List<RunReportListener.Row> rows, String status) {
        return rows.stream().filter(r -> r.status().equals(status)).count();
    }

    static String write(Path directory, String runId, List<RunReportListener.Row> rows,
                        long duration, String detailHtml) throws IOException {
        if (!ConfigManager.getProperty("report.summary.groupBy", "testClass").equals("testClass"))
            throw new IllegalArgumentException("report.summary.groupBy supports testClass");
        if (!ConfigManager.getProperty("report.summary.chart.type", "pie").equals("pie"))
            throw new IllegalArgumentException("report.summary.chart.type supports pie");
        boolean perSuite = ConfigManager.getBoolean("report.summary.chart.perSuite", true);
        Map<String, List<RunReportListener.Row>> suites = new TreeMap<>();
        for (var row : rows) suites.computeIfAbsent(row.suite(), ignored -> new ArrayList<>()).add(row);
        Counts overall = counts(rows, duration);
        List<Map<String, Object>> suiteJson = new ArrayList<>();
        StringBuilder cards = new StringBuilder("<section class=\"dashboard\"><h2>Execution summary</h2><div class=\"charts\">");
        cards.append(card(directory, "overall.png", "All suites", overall));
        int index = 0;
        for (var suite : suites.entrySet()) {
            // Suite time is summed scenario duration, distinct from overall wall-clock duration.
            long suiteDuration = suite.getValue().stream().filter(r -> STATUSES.contains(r.status()))
                    .mapToLong(RunReportListener.Row::millis).sum();
            Counts values = counts(suite.getValue(), suiteDuration);
            Map<String, Object> item = values.json(); item.put("name", suite.getKey());
            item.put("displayName", ReportNames.suiteName(suite.getKey()));
            suiteJson.add(item);
            if (perSuite) cards.append(card(directory, "suite-" + (++index) + ".png", ReportNames.suiteName(suite.getKey()), values));
        }
        cards.append("</div><p class=\"note\">Pie charts count test invocations only. Setup and cleanup events are separate; any configuration failure makes the run fail. Overall time is elapsed time; suite time sums scenario durations.</p></section>");
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("schemaVersion", 1); summary.put("runId", runId);
        summary.put("overall", overall.json()); summary.put("suites", suiteJson);
        Map<String, String> environment = new LinkedHashMap<>();
        for (String key : List.of("report.environment", "deviceName", "platformName", "platformVersion",
                "bundleId", "report.app.version", "report.build"))
            environment.put(key, ConfigManager.getProperty(key, "Not specified"));
        summary.put("environment", environment);
        Files.writeString(directory.resolve("summary.json"), new Json().toJson(summary));
        String style = "<style>body{max-width:1200px;margin:36px auto;padding:0 24px;background:#f4f7fb}h1{font-size:28px}h2{font-size:21px}.charts{display:flex;flex-wrap:wrap;gap:20px}.card{background:white;border:1px solid #dce3ed;border-radius:14px;padding:22px;flex:1 1 270px;max-width:370px}.card h3{margin:0;overflow-wrap:anywhere;font-size:18px}.badge{font-size:12px;font-weight:bold;color:#475569}.card img{width:100%;max-width:300px}.legend{display:grid;grid-template-columns:1fr 1fr;gap:9px}.note{font-size:13px;color:#58677c}.dashboard{margin:28px 0}table{width:100%;background:white;border-collapse:collapse;font-size:13px}th{background:#e8edf5}td,th{border:1px solid #dce3ed;text-align:left}a{color:#245dc1}</style>";
        return detailHtml.replace("</head>", style + "</head>")
                .replace("<!-- suite-results -->", cards);
    }

    private static String card(Path directory, String filename, String title, Counts counts) throws IOException {
        byte[] png = pie(counts);
        Files.write(directory.resolve(filename), png);
        StringBuilder html = new StringBuilder("<article class=\"card\"><h3>")
                .append(RunReportListener.escape(title)).append("</h3><p class=\"badge\">")
                .append(counts.status()).append(" · ").append(counts.total()).append(" tests</p><img alt=\"")
                .append(RunReportListener.escape(title)).append(" test status pie chart\" src=\"data:image/png;base64,")
                .append(Base64.getEncoder().encodeToString(png)).append("\"><div class=\"legend\">");
        long[] amounts = {counts.passed, counts.failed, counts.broken, counts.skipped};
        String[] labels = {"Passed", "Failed", "Broken", "Skipped"};
        for (int i = 0; i < amounts.length; i++) {
            double percent = counts.total() == 0 ? 0 : 100.0 * amounts[i] / counts.total();
            html.append("<span><b style=\"color:").append(String.format("#%06x", COLORS.get(i).getRGB() & 0xffffff))
                    .append("\">●</b> ").append(labels[i]).append(": ").append(amounts[i])
                    .append(String.format(Locale.ROOT, " (%.1f%%)</span>", percent));
        }
        return html.append("</div><p class=\"note\">Setup/cleanup failures: ").append(counts.configurationFailures)
                .append(" · skipped: ").append(counts.configurationSkipped)
                .append(String.format(Locale.ROOT, "<br>Duration: %.1f seconds</p></article>", counts.durationMillis / 1000.0)).toString();
    }

    static byte[] pie(Counts counts) throws IOException {
        BufferedImage image = new BufferedImage(520, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Color.WHITE); g.fillRect(0, 0, 520, 400);
            g.setColor(new Color(0xe3e8f0)); g.fillOval(90, 30, 340, 340);
            double start = 90;
            long[] values = {counts.passed, counts.failed, counts.broken, counts.skipped};
            if (counts.total() > 0) for (int i = 0; i < values.length; i++) {
                double angle = 360.0 * values[i] / counts.total();
                g.setColor(COLORS.get(i));
                g.fill(new Arc2D.Double(90, 30, 340, 340, start, -angle, Arc2D.PIE)); start -= angle;
            }
            g.setColor(Color.WHITE); g.fillOval(145, 85, 230, 230);
            g.setColor(new Color(0x243247)); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 46));
            String label = counts.total() == 0 ? "—" : String.format(Locale.ROOT, "%.1f%%", counts.passRate());
            center(g, label, 205);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 21));
            center(g, counts.total() == 0 ? "No tests" : "passed", 240);
        } finally { g.dispose(); }
        ByteArrayOutputStream output = new ByteArrayOutputStream(); ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static void center(Graphics2D g, String text, int y) {
        g.drawString(text, (520 - g.getFontMetrics().stringWidth(text)) / 2, y);
    }
}
