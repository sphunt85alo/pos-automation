package com.pos.utils;

import org.testng.Assert;
import org.testng.annotations.Test;
import java.util.Map;
import java.util.Properties;

public class ConfigManagerTest {
    @Test public void resolvesOverridesInDocumentedOrder() {
        Properties file = new Properties();
        file.setProperty("deviceName", "file-device");
        Assert.assertEquals(ConfigManager.resolve("deviceName", "default", file,
                Map.of("deviceName", "cli-device")::get, Map.of("POS_DEVICE_NAME", "env-device")::get), "cli-device");
        Assert.assertEquals(ConfigManager.resolve("deviceName", "default", file,
                key -> "", Map.of("POS_DEVICE_NAME", "env-device")::get), "env-device");
        Assert.assertEquals(ConfigManager.resolve("deviceName", "default", file, key -> null, key -> null), "file-device");
        Assert.assertEquals(ConfigManager.resolve("absent", "default", file, key -> null, key -> null), "default");
        Assert.assertEquals(ConfigManager.environmentKey("wda.derivedDataPath"), "POS_WDA_DERIVED_DATA_PATH");
    }

    @Test public void rejectsInvalidTimeoutsWithoutEchoingValues() {
        String key = "test.validation.timeout";
        try {
            System.setProperty(key, "0");
            Assert.expectThrows(IllegalArgumentException.class, () -> ConfigManager.timeout(key, 10));
            System.setProperty(key, "secret-invalid-value");
            Exception error = Assert.expectThrows(IllegalArgumentException.class, () -> ConfigManager.timeout(key, 10));
            Assert.assertFalse(error.getMessage().contains("secret-invalid-value"));
        } finally { System.clearProperty(key); }
    }
}
