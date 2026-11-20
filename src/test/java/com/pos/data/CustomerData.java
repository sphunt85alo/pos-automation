package com.pos.data;

import com.pos.utils.PropertiesResource;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Properties;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicLong;

/** Input year and expected persisted year are deliberately separate. */
public record CustomerData(String firstName, String lastName, String email, String phone,
                           MonthDay birthday, Integer yearToSelect, Integer expectedYear) {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicLong LAST_TIMESTAMP = new AtomicLong();

    public enum Scenario {
        REQUIRED("required", "c1"), MONTH_DAY("monthDay", "c2"), FULL_BIRTHDAY("fullBirthday", "c3");
        private final String key;
        private final String code;
        Scenario(String key, String code) { this.key = key; this.code = code; }
    }

    public CustomerData {
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank())
            throw new IllegalArgumentException("Customer names must not be blank");
        if (email == null || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("Customer email must be valid");
        if (phone != null && !phone.matches("\\+?[0-9 ()-]{7,25}"))
            throw new IllegalArgumentException("Customer phone must be a supported phone number");
        if (birthday == null && (yearToSelect != null || expectedYear != null))
            throw new IllegalArgumentException("Birthday year requires a month and day");
        if (birthday != null) {
            if (expectedYear != null && expectedYear < 1)
                throw new IllegalArgumentException("Birthday year must be positive");
            // LocalDate.of rejects an invalid leap day rather than silently adjusting it.
            if (expectedYear != null) LocalDate.of(expectedYear, birthday.getMonthValue(), birthday.getDayOfMonth());
            if (yearToSelect != null && !yearToSelect.equals(expectedYear))
                throw new IllegalArgumentException("Selected year must match expected year");
        }
    }

    public static CustomerData load(Scenario scenario) {
        Properties defaults = PropertiesResource.load("/testdata/add-customer.properties");
        String prefix = "customer." + scenario.key + ".";
        String template = required(defaults, "customer.emailTemplate");
        if (!template.contains("{unique}"))
            throw new IllegalArgumentException("customer.emailTemplate must contain {unique} for independent executions");
        // Generate once: entry, persisted assertions and cleanup use the same identity.
        String unique = uniqueSuffix();
        String email = template.replace("{unique}", unique)
                .replace("{scenario}", scenario.key).replace("{scenarioCode}", scenario.code);
        String phoneTemplate = scenario == Scenario.REQUIRED ? null : required(defaults, prefix + "phone");
        if (phoneTemplate != null && !phoneTemplate.contains("{phoneSequence}"))
            throw new IllegalArgumentException(prefix + "phone must contain {phoneSequence} for independent executions");
        MonthDay birthday = scenario == Scenario.REQUIRED ? null : MonthDay.of(
                integer(defaults, prefix + "month"), integer(defaults, prefix + "day"));
        Integer year = scenario == Scenario.FULL_BIRTHDAY ? integer(defaults, prefix + "year") : null;
        Integer expected = year;
        String firstName = required(defaults, prefix + "firstName");
        String lastName = required(defaults, prefix + "lastName");
        long sequence = CustomerSequence.next(Path.of(required(defaults, "customer.sequenceFile")));
        if (phoneTemplate != null && sequence > 7_999_999L)
            throw new IllegalStateException("Customer phone sequence exhausted; configure a new phone prefix and sequence file");
        String phone = phoneTemplate == null ? null
                : phoneTemplate.replace("{phoneSequence}", Long.toString(2_000_000L + sequence));
        return new CustomerData(name(firstName, sequence, unique, true),
                name(lastName, sequence, unique, false), email, phone, birthday, year, expected);
    }

    /** Monotonic within this JVM; random suffix reduces collisions across independent JVMs. */
    private static String uniqueSuffix() {
        long timestamp = LAST_TIMESTAMP.updateAndGet(previous -> Math.max(System.currentTimeMillis(), previous + 1));
        String random = Long.toString(RANDOM.nextLong(2_176_782_336L), 36); // 36^6
        return Long.toString(timestamp, 36) + "000000".substring(random.length()) + random;
    }

    /** First names require a varying suffix; literal last names (Automation) remain unchanged. */
    private static String name(String template, long sequence, String unique, boolean firstName) {
        String value = template.replace("{sequence}", Long.toString(sequence)).replace("{unique}", unique);
        return firstName && !template.contains("{sequence}") && !template.contains("{unique}")
                ? value + sequence : value;
    }

    private static String required(Properties defaults, String key) {
        String value = PropertiesResource.setting(defaults, key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing test data: " + key);
        return value;
    }

    private static int integer(Properties defaults, String key) {
        try { return Integer.parseInt(required(defaults, key)); }
        catch (NumberFormatException error) { throw new IllegalArgumentException(key + " must be an integer"); }
    }

    @Override public String toString() { return "CustomerData[customer details omitted]"; }
}
