package com.pos.utils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Classpath defaults; environment-specific overrides remain in ConfigManager. */
public final class PropertiesResource {
    private PropertiesResource() { }

    public static Properties load(String resource) {
        Properties values = new Properties();
        try (InputStream input = PropertiesResource.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing resource: " + resource);
            values.load(input);
            return values;
        } catch (IOException error) {
            throw new IllegalStateException("Unable to load resource: " + resource, error);
        }
    }

    public static String setting(Properties defaults, String key) {
        return ConfigManager.getProperty(key, defaults.getProperty(key));
    }
}
