package com.pos.drivers;

import com.pos.utils.ConfigManager;
import io.appium.java_client.service.local.AppiumDriverLocalService;
import io.appium.java_client.service.local.AppiumServiceBuilder;
import java.net.URI;
import java.net.URL;

/** Owns only a locally started server; never stops an externally managed Appium server. */
public final class AppiumServer implements AutoCloseable {
    private AppiumDriverLocalService service;

    public URL start() {
        if (!ConfigManager.getBoolean("appium.server.managed", true))
            return parseUrl(ConfigManager.require("appium.server.url"));
        if (service != null) throw new IllegalStateException("Appium server has already been started");
        service = new AppiumServiceBuilder().withIPAddress("127.0.0.1").usingAnyFreePort().build();
        try {
            service.start();
            if (!service.isRunning()) throw new IllegalStateException("Appium server did not start");
            return service.getUrl();
        } catch (RuntimeException startupError) {
            try { close(); }
            catch (RuntimeException cleanupError) { startupError.addSuppressed(cleanupError); }
            throw startupError;
        }
    }

    static URL parseUrl(String value) {
        return parseUrl(value, "appium.server.url");
    }

    static URL parseUrl(String value, String setting) {
        try {
            URI uri = URI.create(value);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null)
                throw new IllegalArgumentException("Invalid endpoint");
            return uri.toURL();
        } catch (IllegalArgumentException | java.net.MalformedURLException e) {
            // Do not echo an endpoint that might contain credentials.
            throw new IllegalArgumentException(setting + " must be an HTTP(S) URL without embedded credentials or fragments");
        }
    }

    @Override public void close() {
        AppiumDriverLocalService current = service;
        service = null;
        if (current != null) current.stop();
    }
}
