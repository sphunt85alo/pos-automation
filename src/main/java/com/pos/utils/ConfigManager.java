package com.pos.utils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class ConfigManager {

    private static final Properties properties = new Properties();

    static {
        // Load config.properties from classpath
        try (InputStream input = ConfigManager.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) {
                throw new RuntimeException("Unable to find config.properties in resources");
            }
            properties.load(input);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load config.properties file", e);
        }
    }

    // Get property with fallback to System properties (CLI overrides)
    public static String getProperty(String key) {
        String systemValue = System.getProperty(key);
        return systemValue != null && !systemValue.isBlank()
                ? systemValue
                : properties.getProperty(key);
    }

    public static String getProperty(String key, String defaultValue) {
        String systemValue = System.getProperty(key);
        return systemValue != null && !systemValue.isBlank()
                ? systemValue
                : properties.getProperty(key, defaultValue);
    }

    public static int getIntProperty(String key) {
        return Integer.parseInt(getProperty(key));
    }
}
