package com.pos.mobile;

import io.appium.java_client.AppiumBy;
import org.openqa.selenium.By;
import java.util.Objects;

public final class IosLocators {
    private IosLocators() { }

    public static String escapePredicateValue(String value) {
        return Objects.requireNonNull(value, "Predicate value").replace("\\", "\\\\").replace("'", "\\'");
    }

    public static By buttonContaining(String value) {
        return AppiumBy.iOSNsPredicateString("type == 'XCUIElementTypeButton' AND name CONTAINS[c] '"
                + escapePredicateValue(value) + "'");
    }
}
