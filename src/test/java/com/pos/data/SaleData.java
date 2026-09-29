package com.pos.data;

import com.pos.utils.ConfigManager;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Scenario data is separate from device configuration and associate credentials. */
public record SaleData(String sku, String customerEmail, int additionalQuantity) {
    public SaleData {
        if (sku == null || sku.isBlank()) throw new IllegalArgumentException("sale.sku must not be blank");
        if (customerEmail == null || !customerEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("sale.customerEmail must be an email address");
        if (additionalQuantity < 0) throw new IllegalArgumentException("sale.additionalQuantity must not be negative");
    }

    public static SaleData load() {
        Properties data = new Properties();
        try (InputStream input = SaleData.class.getResourceAsStream("/testdata/simple-sale.properties")) {
            if (input == null) throw new IllegalStateException("Missing simple-sale test data resource");
            data.load(input);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to load simple-sale test data", e);
        }
        String quantity = ConfigManager.getProperty("sale.additionalQuantity", data.getProperty("sale.additionalQuantity"));
        int increments;
        try { increments = Integer.parseInt(quantity); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("sale.additionalQuantity must be an integer"); }
        return new SaleData(ConfigManager.getProperty("sale.sku", data.getProperty("sale.sku")),
                ConfigManager.getProperty("sale.customerEmail", data.getProperty("sale.customerEmail")), increments);
    }

    @Override public String toString() { return "SaleData[customer details omitted]"; }
}
