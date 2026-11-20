package com.pos.data;

import com.pos.utils.ConfigManager;
import java.math.BigDecimal;

/** Approved business expectations are configured independently of the app's displayed discount. */
public record EdpData(String phone, String employeeName, String sku, String customerEmail, BigDecimal percent) {
    public EdpData {
        if (phone == null || !phone.matches("\\d{10}"))
            throw new IllegalArgumentException("edp.ft.employeePhone must contain ten digits");
        if (employeeName == null || employeeName.isBlank())
            throw new IllegalArgumentException("edp.ft.employeeName is required");
        if (sku == null || sku.isBlank()) throw new IllegalArgumentException("edp.ft.sku is required");
        if (customerEmail == null || !customerEmail.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("edp.customerEmail must be an email address");
        if (percent == null || percent.signum() <= 0 || percent.compareTo(new BigDecimal("100")) > 0)
            throw new IllegalArgumentException("edp.ft.expectedPercent must be greater than zero and at most 100");
    }

    public static EdpData loadFt() {
        String percent = ConfigManager.require("edp.ft.expectedPercent");
        BigDecimal parsed;
        try { parsed = new BigDecimal(percent); }
        catch (NumberFormatException error) { throw new IllegalArgumentException("edp.ft.expectedPercent must be numeric"); }
        return new EdpData(ConfigManager.getProperty("edp.ft.employeePhone", "4074379168"),
                ConfigManager.getProperty("edp.ft.employeeName", "James Lee"), ConfigManager.require("edp.ft.sku"),
                ConfigManager.getProperty("edp.customerEmail", SaleData.load().customerEmail()), parsed);
    }

    @Override public String toString() { return "EdpData[employee and customer details omitted]"; }
}
