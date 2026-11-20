package com.pos.pages;

import com.pos.mobile.ConfiguredLocators;
import com.pos.mobile.CustomerValues;
import com.pos.mobile.ResidentRadioState;
import org.openqa.selenium.OutputType;
import com.pos.utils.ConfigManager;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import io.appium.java_client.AppiumBy;
import java.time.MonthDay;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.StaleElementReferenceException;

/** Reusable form actions with separate create/edit mappings; assertions remain in tests. */
public class CustomerFormPage extends CustomerPage {
    public enum Mode { CREATE, EDIT }

    private final ConfiguredLocators locators = new ConfiguredLocators("/locators/customer.properties");
    private final Mode mode;

    public CustomerFormPage(IOSDriver driver) { this(driver, Mode.CREATE); }

    public CustomerFormPage(IOSDriver driver, Mode mode) {
        super(driver);
        this.mode = java.util.Objects.requireNonNull(mode);
    }

    private By field(String name) {
        String prefix = switch (name) {
            case "firstName", "lastName", "email", "phone", "save", "cancel" ->
                    mode == Mode.CREATE ? "customer.ui.createForm." : "customer.ui.editForm.";
            default -> "customer.ui.";
        };
        return locators.get(prefix + name);
    }

    /** The native email keyboard obscures optional fields in the embedded customer form. */
    public void dismissKeyboard() {
        By keyboard = AppiumBy.className("XCUIElementTypeKeyboard");
        if (!isVisible(keyboard)) return;
        clickElement(field("hideKeyboard"));
        waitUntilHidden(keyboard);
    }

    private WebElement formElement(String name) {
        // Dismiss before the first lookup: a focused keyboard can change a field's
        // visibility between two native snapshots even when the first reports true.
        dismissKeyboard();
        By locator = field(name);
        WebElement element = wait.until(ExpectedConditions.presenceOfElementLocated(locator));
        if (!element.isDisplayed()) gestures.scrollTo(element);
        return findElement(locator);
    }

    public void waitUntilOpen() { waitForScreen(field("firstName"), mode + " form"); }

    public boolean isOpen() { return isVisible(field("firstName")); }

    public void enterIdentity(String firstName, String lastName, String email) {
        enterContactDetails(firstName, lastName, email, null);
    }

    public void enterPhone(String phone) {
        enterField("phone", phone, null);
    }

    /** Select once, then verify the state exposed by the native control. */
    public void selectLocalResident() {
        formElement("localResident");
        WebElement resident = wait.until(ExpectedConditions.elementToBeClickable(field("localResident")));
        if (!localResidentSelected(resident)) resident.click();
        wait.until(ignored -> {
            List<WebElement> matches = visibleElements(field("localResident"));
            return matches.size() == 1 && matches.getFirst().isEnabled() && localResidentSelected(matches.getFirst());
        });
    }

    private boolean localResidentSelected(WebElement resident) {
        if (resident.isSelected()) return true;
        return ResidentRadioState.selected(driver.getScreenshotAs(OutputType.BYTES), resident.getRect(),
                driver.manage().window().getSize());
    }

    /** One keyboard transition per input; the final field never uses Return to submit. */
    public void enterContactDetails(String firstName, String lastName, String email, String phone) {
        enterField("firstName", firstName, "lastName");
        enterField("lastName", lastName, "email");
        enterField("email", email, phone == null ? null : "phone");
        if (phone != null) enterField("phone", phone, null);
    }

    /** Prepare, type once, then complete the keyboard transition before returning. */
    private void enterField(String name, String text, String nextField) {
        java.util.Objects.requireNonNull(text);
        if (focusedField(name) == null) focusField(name);
        WebElement input = waitForFocusedField(name);
        input.clear();
        // Clearing can rebuild the native field and change its validation label.
        waitForFocusedField(name).sendKeys(text);
        if (nextField == null) finishKeyboardEntry();
        else advanceTo(name, nextField);
    }

    private WebElement focusedField(String name) {
        try {
            List<WebElement> matches = visibleElements(field(name));
            if (matches.size() == 1 && matches.getFirst().isEnabled()
                    && matches.getFirst().equals(driver.switchTo().activeElement())) return matches.getFirst();
            return null;
        } catch (NoSuchElementException | StaleElementReferenceException transientFocus) {
            // WDA throws when nothing is focused or the accessibility tree rebuilds.
            return null;
        }
    }

    private WebElement waitForFocusedField(String name) {
        return wait.until(ignored -> focusedField(name));
    }

    private void focusField(String name) {
        formElement(name).click();
        waitForFocusedField(name);
    }

    private List<String> keyboardActions(String key, String defaults) {
        List<String> actions = java.util.Arrays.stream(ConfigManager.getProperty(key, defaults).split(","))
                .map(String::trim).filter(action -> !action.isEmpty()).toList();
        if (actions.isEmpty()) throw new IllegalArgumentException(key + " must contain a keyboard action");
        return actions;
    }

    private void advanceTo(String currentField, String nextField) {
        By keyboardLocator = AppiumBy.className("XCUIElementTypeKeyboard");
        WebElement keyboard;
        if (!isVisible(keyboardLocator)) {
            // The native keyboard can disappear or rebuild after typing. Reopen it
            // on the populated input, without entering the value a second time.
            wait.until(ExpectedConditions.elementToBeClickable(field(currentField))).click();
            try {
                keyboard = findElement(keyboardLocator);
            } catch (TimeoutException keyboardStayedHidden) {
                // A second tap may show a selection menu instead of a keyboard.
                // The next field can still be focused and populated without Return.
                focusField(nextField);
                return;
            }
        } else {
            keyboard = findElement(keyboardLocator);
        }
        if (!gestures.tapKeyboardAction(keyboard,
                keyboardActions("customer.keyboard.advanceActions", "Return,Next")))
            throw new IllegalStateException("No configured Return/Next action is available on the keyboard");
        boolean nextIsFocused;
        try {
            String outcome = wait.until(ignored -> {
                // A rebuilding accessibility tree may briefly omit the form.
                if (driver.findElements(field("firstName")).isEmpty()) return null;
                if (!isVisible(keyboardLocator)) return "dismissed";
                if (focusedField(nextField) != null) return "focused";
                return null;
            });
            nextIsFocused = outcome.equals("focused");
        } catch (TimeoutException unchangedFocus) {
            // Return was sent once. If it neither advanced nor dismissed, hide the
            // keyboard explicitly and focus the next input; never retype the value.
            if (driver.findElements(field("firstName")).isEmpty())
                throw new IllegalStateException("Keyboard action unexpectedly closed the customer form", unchangedFocus);
            if (!isVisible(keyboardLocator)) throw unchangedFocus;
            dismissKeyboard();
            nextIsFocused = false;
        }
        if (!nextIsFocused) focusField(nextField);
    }

    private void finishKeyboardEntry() {
        By keyboardLocator = AppiumBy.className("XCUIElementTypeKeyboard");
        if (!isVisible(keyboardLocator)) return;
        List<String> actions = keyboardActions("customer.keyboard.finishActions", "Done,Hide keyboard");
        if (actions.stream().anyMatch(action -> action.equalsIgnoreCase("Return")
                || action.equalsIgnoreCase("Enter") || action.equalsIgnoreCase("Next")))
            throw new IllegalArgumentException("Final keyboard actions must use Done/Hide keyboard, not Return/Next");
        if (!gestures.tapKeyboardAction(findElement(keyboardLocator),
                actions))
            throw new IllegalStateException("No configured Done/Hide keyboard action is available");
        waitUntilHidden(keyboardLocator);
    }

    /** The observed page advances Month -> Day -> Year; a null year remains unselected. */
    public void selectBirthday(MonthDay birthday, Integer year) {
        java.util.Objects.requireNonNull(birthday);
        if (year != null) LocalDate.of(year, birthday.getMonthValue(), birthday.getDayOfMonth());
        formElement("birthday").click();
        waitForScreen(field("birthday.proceed"), "birthday form with Proceed");
        if (pickerPart("month", "Month") != null) clickElement(field("month"));
        chooseBirthdayOption(birthday.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH));
        wait.until(ignored -> Integer.valueOf(birthday.getMonthValue()).equals(
                CustomerValues.month(pickerPart("month", "Month"))));
        chooseBirthdayOption(Integer.toString(birthday.getDayOfMonth()));
        wait.until(ignored -> Integer.valueOf(birthday.getDayOfMonth()).equals(
                CustomerValues.number(pickerPart("day", "Day"), "Day")));
        if (year != null) chooseBirthdayOption(year.toString());
        wait.until(ignored -> {
            BirthdayValues actual = readPickerBirthday();
            return Integer.valueOf(birthday.getMonthValue()).equals(actual.month())
                    && Integer.valueOf(birthday.getDayOfMonth()).equals(actual.day())
                    && java.util.Objects.equals(year, actual.year());
        });
        clickElement(field("birthday.proceed"));
        waitForScreenToClose(field("birthday.proceed"));
        waitForScreen(field("firstName"), "customer form after birthday Proceed");
        wait.until(ignored -> {
            BirthdayValues actual = readBirthday();
            return Integer.valueOf(birthday.getMonthValue()).equals(actual.month())
                    && Integer.valueOf(birthday.getDayOfMonth()).equals(actual.day())
                    && java.util.Objects.equals(year, actual.year());
        });
    }

    private String pickerPart(String name, String placeholder) {
        WebElement control = findElement(field(name));
        String label = control.getAttribute("label");
        if (label == null) label = control.getText();
        if (label == null || label.equals(placeholder)) return null;
        String prefix = placeholder + ",";
        if (!label.startsWith(prefix)) throw new IllegalStateException("Unexpected birthday tab: " + placeholder);
        return label.substring(prefix.length()).trim();
    }

    /** Only option buttons inside the observed UI-extension modal; never match duplicate static text. */
    private void chooseBirthdayOption(String text) {
        By option = AppiumBy.iOSNsPredicateString("type == 'XCUIElementTypeButton' AND name == '"
                + escapePredicateValue(text) + "'");
        for (int attempt = 0; attempt < 20; attempt++) {
            WebElement form = findElement(field("birthday.form"));
            List<WebElement> matches = wait.until(ignored -> {
                List<WebElement> options = findElement(field("birthday.form")).findElements(option);
                return options.isEmpty() ? null : options;
            });
            if (matches.size() > 1) throw new IllegalStateException("Birthday option is ambiguous");
            WebElement target = matches.getFirst();
            var bounds = form.getRect();
            var targetBounds = target.getRect();
            int bottom = findElement(field("birthday.proceed")).getRect().getY();
            if (target.isDisplayed() && target.isEnabled() && targetBounds.getY() >= bounds.getY() + bounds.getHeight() * .22
                    && targetBounds.getY() + targetBounds.getHeight() <= bottom) {
                target.click();
                return;
            }
            double x = bounds.getX() + bounds.getWidth() * .5;
            double upper = bounds.getY() + bounds.getHeight() * .38;
            double lower = bounds.getY() + bounds.getHeight() * .78;
            boolean upward = targetBounds.getY() > upper;
            driver.executeScript("mobile: dragFromToForDuration", java.util.Map.of("duration", .5,
                    "fromX", x, "toX", x, "fromY", upward ? lower : upper, "toY", upward ? upper : lower));
        }
        throw new IllegalStateException("Birthday option did not become visible within 20 scrolls");
    }

    public void save() {
        dismissKeyboard();
        clickElement(field("save"));
        waitForScreenToClose(field("firstName"));
    }

    public void cancelEditing() {
        dismissKeyboard();
        clickElement(field("cancel"));
        waitForScreenToClose(field("firstName"));
    }

    private String value(String name, String placeholder) {
        WebElement element = formElement(name);
        String value = element.getAttribute("value");
        if (value == null) value = element.getText();
        if (value == null) throw new IllegalStateException("Customer field has no readable value: " + name);
        String trimmed = value.trim();
        return trimmed.equalsIgnoreCase(placeholder) ? "" : trimmed;
    }

    public ContactValues readContactValues() {
        dismissKeyboard();
        String firstName = value("firstName", "Enter your first name");
        String lastName = value("lastName", "Enter your last name");
        String email = value("email", "Enter your email");
        String phone = value("phone", "Enter your phone number");
        return new ContactValues(firstName, lastName, email, phone);
    }

    public Values readValues() {
        ContactValues contact = readContactValues();
        BirthdayValues birthday = readBirthday();
        return new Values(contact.firstName(), contact.lastName(), contact.email(), contact.phone(),
                birthday.month(), birthday.day(), birthday.year());
    }

    private BirthdayValues readBirthday() {
        if (visibleElements(field("month")).isEmpty()) {
            // The observed empty form has one Birthday button and no date controls.
            // Do not open its picker: doing so could initialize a default date.
            WebElement summary = formElement("birthday");
            String label = summary.getAttribute("label");
            String date = summary.getAttribute("value");
            if ("Birthday".equals(label) && (date == null || date.isBlank()))
                return new BirthdayValues(null, null, null);
            String text = date == null || date.isBlank() ? label : date;
            if (text == null) throw new IllegalStateException("Birthday summary is not readable");
            text = text.replaceFirst("(?i)^Birthday\\s*[:,]?\\s*", "").trim();
            if (text.matches("[A-Za-z]+\\s*,\\s*[0-9]{1,2}(?:\\s*,\\s*[0-9]{4})?")) {
                String[] parts = text.split("\\s*,\\s*");
                int month = CustomerValues.month(parts[0].trim());
                int day = Integer.parseInt(parts[1].trim());
                Integer summaryYear = parts.length == 3 ? Integer.valueOf(parts[2].trim()) : null;
                MonthDay.of(month, day);
                if (summaryYear != null) LocalDate.of(summaryYear, month, day);
                return new BirthdayValues(month, day, summaryYear);
            }
            try {
                LocalDate parsed = LocalDate.parse(text, DateTimeFormatter.ofPattern(
                        ConfigManager.getProperty("customer.birthday.summaryFormat", "MMMM d, uuuu"), Locale.ENGLISH)
                        .withResolverStyle(ResolverStyle.STRICT));
                return new BirthdayValues(parsed.getMonthValue(), parsed.getDayOfMonth(), parsed.getYear());
            } catch (java.time.format.DateTimeParseException unreadable) {
                throw new IllegalStateException("Birthday summary does not match customer.birthday.summaryFormat", unreadable);
            }
        }
        return readPickerBirthday();
    }

    private BirthdayValues readPickerBirthday() {
        return new BirthdayValues(CustomerValues.month(pickerPart("month", "Month")),
                CustomerValues.number(pickerPart("day", "Day"), "Day"),
                CustomerValues.number(pickerPart("year", "Year"), "Year"));
    }

    private record BirthdayValues(Integer month, Integer day, Integer year) { }

    public record ContactValues(String firstName, String lastName, String email, String phone) {
        @Override public String toString() { return "Customer contact values [details omitted]"; }
    }

    public record Values(String firstName, String lastName, String email, String phone,
                         Integer month, Integer day, Integer year) {
        @Override public String toString() { return "Customer form values [details omitted]"; }
    }
}
