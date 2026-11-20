package com.pos.mobile;

import com.pos.utils.PropertiesResource;
import io.appium.java_client.AppiumBy;
import org.openqa.selenium.By;
import java.util.Properties;

/** UI mappings can be overridden through the same configuration precedence as device settings. */
public final class ConfiguredLocators {
    private final Properties defaults;

    public ConfiguredLocators(String resource) { defaults = PropertiesResource.load(resource); }

    public By get(String key) {
        String value = PropertiesResource.setting(defaults, key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing locator: " + key);
        return parse(value);
    }

    public static By parse(String value) {
        int separator = value.indexOf('=');
        if (separator <= 0 || value.substring(separator + 1).isBlank())
            throw new IllegalArgumentException("Locator must use strategy=value");
        String target = value.substring(separator + 1);
        return switch (value.substring(0, separator)) {
            case "accessibility" -> AppiumBy.accessibilityId(target);
            case "predicate" -> AppiumBy.iOSNsPredicateString(target);
            case "classChain" -> AppiumBy.iOSClassChain(target);
            case "xpath" -> By.xpath(target);
            default -> throw new IllegalArgumentException("Unsupported locator strategy");
        };
    }
}
