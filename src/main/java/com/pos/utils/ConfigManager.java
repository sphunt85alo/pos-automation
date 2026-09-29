package com.pos.utils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Properties;
import java.util.function.Function;

/** Configuration precedence: JVM property, POS_* environment variable, selected file, default. */
public final class ConfigManager {
    private static final Properties PROPERTIES = load();

    private ConfigManager() { }

    private static Properties load() {
        Properties values = new Properties();
        String file = System.getProperty("config.file", System.getenv("POS_CONFIG_FILE"));
        try (InputStream input = file == null || file.isBlank()
                ? ConfigManager.class.getClassLoader().getResourceAsStream("config.properties")
                : Files.newInputStream(Path.of(file))) {
            // A file is optional for environments supplying all settings externally.
            if (input != null) values.load(input);
            return values;
        } catch (IOException e) {
            throw new IllegalStateException("Unable to load automation configuration", e);
        }
    }

    public static String getProperty(String key) { return getProperty(key, null); }

    public static String getProperty(String key, String defaultValue) {
        return resolve(key, defaultValue, PROPERTIES, System::getProperty, System::getenv);
    }

    static String resolve(String key, String fallback, Properties file,
                          Function<String, String> system, Function<String, String> environment) {
        String value = system.apply(key);
        if (value == null || value.isBlank()) value = environment.apply(environmentKey(key));
        if (value == null || value.isBlank()) value = file.getProperty(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    public static String environmentKey(String key) {
        return "POS_" + key.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .replaceAll("[^a-zA-Z0-9]", "_").toUpperCase(Locale.ROOT);
    }

    public static String require(String key) {
        String value = getProperty(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing required setting: " + key);
        return value;
    }

    public static int getIntProperty(String key) {
        return parseInteger(key, require(key));
    }

    public static int positiveInt(String key, int defaultValue) {
        int value = parseInteger(key, getProperty(key, Integer.toString(defaultValue)));
        if (value <= 0) throw new IllegalArgumentException(key + " must be positive");
        return value;
    }

    private static int parseInteger(String key, String value) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException e) { throw new IllegalArgumentException(key + " must be an integer"); }
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        String value = getProperty(key, Boolean.toString(defaultValue));
        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
            throw new IllegalArgumentException(key + " must be true or false");
        return Boolean.parseBoolean(value);
    }

    public static Duration timeout(String key, int defaultSeconds) {
        return Duration.ofSeconds(positiveInt(key, defaultSeconds));
    }
}
