package com.pos.reporting;

import org.openqa.selenium.json.Json;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/** App-only Microsoft 365 delivery. Credentials are read only from the environment. */
public final class GraphMailSender {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public void send(String sender, List<String> recipients, String subject, String html) throws Exception {
        String tenant = required("M365_TENANT_ID");
        String clientId = required("M365_CLIENT_ID");
        String secret = required("M365_CLIENT_SECRET");
        if (sender.isBlank()) throw new IllegalArgumentException("Set M365_SENDER or report.email.from");
        if (recipients.isEmpty()) throw new IllegalArgumentException("No report recipients configured");
        String form = "grant_type=client_credentials&client_id=" + encode(clientId)
                + "&client_secret=" + encode(secret) + "&scope=" + encode("https://graph.microsoft.com/.default");
        HttpRequest tokenRequest = HttpRequest.newBuilder(URI.create("https://login.microsoftonline.com/"
                        + encode(tenant) + "/oauth2/v2.0/token"))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        HttpResponse<String> tokenResponse = client.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
        if (tokenResponse.statusCode() != 200) throw new IOException("Microsoft authentication HTTP " + tokenResponse.statusCode());
        Map<?, ?> tokenBody = new Json().toType(tokenResponse.body(), Map.class);
        Object token = tokenBody.get("access_token");
        if (!(token instanceof String value) || value.isBlank()) throw new IOException("Microsoft returned no access token");
        String payload = payload(recipients, subject, html);
        // Stay below Graph's simple-request size limit. Never silently drop the report.
        if (payload.getBytes(StandardCharsets.UTF_8).length > 3_500_000)
            throw new IOException("Report exceeds inline email size limit; use the saved local report");
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://graph.microsoft.com/v1.0/users/"
                        + encode(sender) + "/sendMail"))
                .timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 202) return;
            // Retry only explicit throttling. Ambiguous network/5xx failures could duplicate mail.
            if (response.statusCode() != 429 || attempt == 2)
                throw new IOException("Microsoft Graph sendMail HTTP " + response.statusCode());
            long delay;
            try { delay = Long.parseLong(response.headers().firstValue("Retry-After").orElse("5")); }
            catch (NumberFormatException e) { throw new IOException("Graph throttled delivery; retry later"); }
            if (delay < 0 || delay > 30) throw new IOException("Graph throttled delivery; retry later");
            Thread.sleep(delay * 1000);
        }
    }

    static String payload(List<String> recipients, String subject, String html) {
        return new Json().toJson(Map.of("message", Map.of(
                "subject", subject,
                "body", Map.of("contentType", "HTML", "content", html),
                "toRecipients", recipients.stream().map(address -> Map.of("emailAddress", Map.of("address", address))).toList(),
                "attachments", List.of(Map.of("@odata.type", "#microsoft.graph.fileAttachment",
                        "name", "test-report.html", "contentType", "text/html",
                        "contentBytes", Base64.getEncoder().encodeToString(html.getBytes(StandardCharsets.UTF_8))))),
                "saveToSentItems", true));
    }

    private static String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing environment variable " + key);
        return value;
    }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20"); }
}
