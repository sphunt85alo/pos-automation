package com.pos.mobile;

import com.pos.pages.CustomerFormPage;
import com.pos.pages.AssociateLoginPage;
import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.ios.options.XCUITestOptions;
import org.openqa.selenium.remote.Command;
import org.openqa.selenium.remote.HttpCommandExecutor;
import org.openqa.selenium.remote.Response;
import org.testng.Assert;
import org.testng.annotations.Test;
import java.net.URI;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Exercises native picker commands without contacting Appium or an iPad. */
public class CustomerFormPageTest {
    @org.testng.annotations.DataProvider(name = "contactCombinations")
    public Object[][] contactCombinations() {
        return new Object[][] {{null}, {"2025550101"}, {"2025550102"}};
    }

    @Test(dataProvider = "contactCombinations")
    public void returnDismissalExplicitlyFocusesEachNextField(String phone) throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.emailObscuredByKeyboard = true;
            fixture.page.enterContactDetails("Automation", "Required", "automation@example.com", phone);
            Assert.assertEquals(fixture.executor.typed.size(), phone == null ? 3 : 4);
            Assert.assertEquals(fixture.executor.clicked.stream().filter("Return"::equals).count(), phone == null ? 2L : 3L);
            Assert.assertEquals(fixture.executor.clicked.getLast(), "Hide keyboard");
            Assert.assertFalse(fixture.executor.keyboardVisible);
            Assert.assertFalse(fixture.executor.clicked.contains("Save & Add to Cart"));
            Assert.assertTrue(fixture.executor.clicked.contains("Last Name (required)"));
            Assert.assertTrue(fixture.executor.clicked.contains("Email Address (required)"));
            if (phone != null) Assert.assertEquals(fixture.executor.typed.getLast(), "Phone Number=" + phone);
        }
    }

    @Test public void nextAdvancesFocusWithoutHidingKeyboardBetweenInputs() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.nextAdvancesFocus = true;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.clicked,
                    List.of("First Name (required)", "Next", "Next", "Hide keyboard"));
            Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation",
                    "Last Name (required)=Required", "Email Address (required)=automation@example.com"));
        }
    }

    @Test public void hiddenKeyboardAfterTypingIsReopenedAndReturnTappedBeforeNextField() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.hideKeyboardAfterTyping = true;
            fixture.executor.noActiveElementThrows = true;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.clicked, List.of("First Name (required)",
                    "First Name (required)", "Return", "Last Name (required)",
                    "Last Name (required)", "Return", "Email Address (required)"));
            Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation",
                    "Last Name (required)=Required", "Email Address (required)=automation@example.com"));
        }
    }

    @Test public void keyboardStayingHiddenStillAllowsAllContactFieldsToBeEnteredOnce() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.hideKeyboardAfterTyping = true;
                fixture.executor.keyboardStaysHiddenAfterReopen = true;
                fixture.executor.noActiveElementThrows = true;
                fixture.page.enterContactDetails("Automation", "Required", "automation@example.com", "2025550101");
                Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation",
                        "Last Name (required)=Required", "Email Address (required)=automation@example.com",
                        "Phone Number=2025550101"));
                Assert.assertFalse(fixture.executor.clicked.contains("Return"));
                Assert.assertFalse(fixture.executor.clicked.contains("Save & Add to Cart"));
            }
        });
    }

    @Test public void selectionMenuOnReopenedFieldIsDismissedByFocusingNextInput() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.hideKeyboardAfterTyping = true;
                fixture.executor.keyboardStaysHiddenAfterReopen = true;
                fixture.executor.showSelectionMenuOnReopen = true;
                fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
                Assert.assertEquals(fixture.executor.selectionMenusOpened, 2);
                Assert.assertFalse(fixture.executor.selectionMenuVisible);
                Assert.assertEquals(fixture.executor.typed.size(), 3);
            }
        });
    }

    @Test public void delayedKeyboardAfterReopenStillUsesReturnOncePerTransition() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.hideKeyboardAfterTyping = true;
            fixture.executor.keyboardDelayPollsOnReopen = 2;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.clicked.stream().filter("Return"::equals).count(), 2L);
            Assert.assertEquals(fixture.executor.typed.size(), 3);
        }
    }

    @Test public void hiddenKeyboardFallbackStillRequiresNextFieldFocusBeforeTyping() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.hideKeyboardAfterTyping = true;
                fixture.executor.keyboardStaysHiddenAfterReopen = true;
                fixture.executor.refuseLastNameFocus = true;
                Assert.expectThrows(org.openqa.selenium.TimeoutException.class,
                        () -> fixture.page.enterIdentity("Automation", "Required", "automation@example.com"));
                Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation"));
                Assert.assertFalse(fixture.executor.clicked.contains("Save & Add to Cart"));
            }
        });
    }

    private interface FieldCheck { void run() throws Exception; }

    private static void withShortFieldWait(FieldCheck check) throws Exception {
        String key = "wait.customer.field.seconds", previous = System.getProperty(key);
        System.setProperty(key, "1");
        try { check.run(); }
        finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
    }

    @Test public void delayedFocusAfterReturnDismissalIsConfirmedBeforeTyping() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.focusDelayPolls = 2;
            fixture.page.enterContactDetails("Automation", "Required", "automation@example.com", "2025550101");
            Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation",
                    "Last Name (required)=Required", "Email Address (required)=automation@example.com",
                    "Phone Number=2025550101"));
            Assert.assertFalse(fixture.executor.keyboardVisible);
        }
    }

    @Test public void standalonePhoneEntryUsesTheSameFocusAndFinishFlow() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.focusDelayPolls = 2;
            fixture.page.enterPhone("2025550101");
            Assert.assertEquals(fixture.executor.typed, List.of("Phone Number=2025550101"));
            Assert.assertEquals(fixture.executor.clicked, List.of("Phone Number", "Hide keyboard"));
        }
    }

    @Test public void localResidentDismissesKeyboardAndSelectsOnce() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.keyboardVisible = true;
            fixture.page.selectLocalResident();
            fixture.page.selectLocalResident();
            Assert.assertEquals(fixture.executor.clicked, List.of("Hide keyboard", "Local Resident"));
            Assert.assertTrue(fixture.executor.localResidentSelected);
        }
    }

    @Test public void duplicateResidentTextDoesNotBlockEitherBirthdayFlow() throws Exception {
        for (Integer year : new Integer[]{null, 1990}) {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.duplicateResidentText = true;
                fixture.page.selectLocalResident();
                fixture.page.selectLocalResident();
                java.time.MonthDay birthday = year == null ? java.time.MonthDay.of(5, 15) : java.time.MonthDay.of(8, 24);
                fixture.page.selectBirthday(birthday, year);
                Assert.assertTrue(fixture.executor.localResidentSelected);
                Assert.assertEquals(java.util.Collections.frequency(fixture.executor.clicked, "Local Resident"), 1);
                Assert.assertTrue(fixture.executor.clicked.indexOf("Local Resident") < fixture.executor.clicked.indexOf("Birthday"));
                Assert.assertEquals(fixture.executor.selectedYear, year);
                Assert.assertFalse(fixture.executor.birthdayPickerOpen, "Proceed must return to the form");
            }
        }
    }

    @Test public void alreadySelectedLocalResidentIsNotToggledOff() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.localResidentSelected = true;
            fixture.page.selectLocalResident();
            Assert.assertTrue(fixture.executor.clicked.isEmpty());
            Assert.assertTrue(fixture.executor.localResidentSelected);
        }
    }

    @Test public void ambiguousLocalResidentIconFailsWithoutTogglingIt() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.ambiguousResidentScreenshot = true;
            Assert.expectThrows(IllegalStateException.class, fixture.page::selectLocalResident);
            Assert.assertTrue(fixture.executor.clicked.isEmpty());
        }
    }

    @Test public void localResidentIsScrolledIntoViewBeforeSelection() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.localResidentOffscreen = true;
            fixture.page.selectLocalResident();
            Assert.assertEquals(fixture.executor.scrolled, List.of("Local Resident"));
            Assert.assertEquals(fixture.executor.clicked, List.of("Local Resident"));
            Assert.assertTrue(fixture.executor.localResidentSelected);
        }
    }

    @Test public void failedLocalResidentSelectionDoesNotRetryOrProceedToBirthday() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.ignoreLocalResidentTap = true;
                Assert.expectThrows(org.openqa.selenium.TimeoutException.class, fixture.page::selectLocalResident);
                Assert.assertEquals(fixture.executor.clicked, List.of("Local Resident"));
                Assert.assertFalse(fixture.executor.localResidentSelected);
            }
        });
    }

    @Test public void disabledLocalResidentIsNotTapped() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.localResidentEnabled = false;
                Assert.expectThrows(org.openqa.selenium.TimeoutException.class, fixture.page::selectLocalResident);
                Assert.assertTrue(fixture.executor.clicked.isEmpty());
            }
        });
    }

    @Test public void absentActiveElementBeforeAndDuringFocusDoesNotPreventEntry() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.noActiveElementThrows = true;
            fixture.executor.focusDelayPolls = 2;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.typed.size(), 3);
            Assert.assertEquals(fixture.executor.clicked.getFirst(), "First Name (required)");
        }
    }

    @Test public void clearingFirstNameReacquiresItsChangedValidationLabelBeforeTypingOnce() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.replaceFirstNameOnClear = true;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.typed, List.of("First Name, This field is required=Automation",
                    "Last Name (required)=Required", "Email Address (required)=automation@example.com"));
        }
    }

    @Test public void unexpectedDriverErrorsAreNotTreatedAsAbsentFocus() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.activeElementFailure = new org.openqa.selenium.WebDriverException("Connection lost");
            Assert.expectThrows(org.openqa.selenium.WebDriverException.class,
                    () -> fixture.page.enterIdentity("Automation", "Required", "automation@example.com"));
            Assert.assertTrue(fixture.executor.typed.isEmpty());
        }
    }

    @Test public void missingAdvanceActionFailsWithoutRetypingOrSaving() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.advanceActionAvailable = false;
            Assert.expectThrows(IllegalStateException.class,
                    () -> fixture.page.enterIdentity("Automation", "Required", "automation@example.com"));
            Assert.assertEquals(fixture.executor.typed, List.of("First Name (required)=Automation"));
            Assert.assertFalse(fixture.executor.clicked.contains("Save & Add to Cart"));
        }
    }

    @Test public void unchangedReturnFocusFallsBackWithoutRepeatingInput() throws Exception {
        String key = "wait.customer.field.seconds", previous = System.getProperty(key);
        System.setProperty(key, "1");
        try (Fixture fixture = new Fixture()) {
            fixture.executor.returnLeavesFocusUnchanged = true;
            fixture.page.enterIdentity("Automation", "Required", "automation@example.com");
            Assert.assertEquals(fixture.executor.typed.size(), 3);
            Assert.assertEquals(fixture.executor.clicked.stream().filter("Return"::equals).count(), 2L);
            Assert.assertEquals(fixture.executor.clicked.stream().filter("Hide keyboard"::equals).count(), 3L);
            Assert.assertFalse(fixture.executor.keyboardVisible);
        } finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
    }

    @Test public void finalFieldCannotUseReturnToSubmitTheForm() throws Exception {
        String key = "customer.keyboard.finishActions", previous = System.getProperty(key);
        System.setProperty(key, "Return");
        try (Fixture fixture = new Fixture()) {
            Assert.expectThrows(IllegalArgumentException.class,
                    () -> fixture.page.enterIdentity("Automation", "Required", "automation@example.com"));
            Assert.assertEquals(fixture.executor.clicked.stream().filter("Return"::equals).count(), 2L,
                    "Return is allowed only between inputs");
            Assert.assertFalse(fixture.executor.clicked.contains("Save & Add to Cart"));
        } finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
    }

    @Test public void editFormUsesNativeIdsWithoutFallingBackToCreateLabels() throws Exception {
        try (Fixture fixture = new Fixture()) {
            var edit = new CustomerFormPage(fixture.driver, CustomerFormPage.Mode.EDIT);
            edit.waitUntilOpen();
            edit.enterIdentity("Automation", "Customer", "automation@example.com");
            Assert.assertTrue(fixture.executor.lookups.contains("Screen.CustomerInfo.FirstNameField"));
            Assert.assertTrue(fixture.executor.lookups.contains("Screen.CustomerInfo.LastNameField"));
            Assert.assertTrue(fixture.executor.lookups.contains("Screen.CustomerInfo.EmailField"));
            Assert.assertFalse(fixture.executor.lookups.contains("First Name (required)"));
            Assert.assertFalse(fixture.executor.lookups.contains("Last Name (required)"));
        }
    }

    @Test public void customerWaitBudgetsAreValidatedIndependently() throws Exception {
        String fieldKey = "wait.customer.field.seconds", screenKey = "wait.customer.screen.seconds";
        String oldField = System.getProperty(fieldKey), oldScreen = System.getProperty(screenKey);
        try (Fixture fixture = new Fixture()) {
            System.setProperty(fieldKey, "2");
            System.setProperty(screenKey, "12");
            new CustomerFormPage(fixture.driver);
            System.setProperty(screenKey, "0");
            var screenError = Assert.expectThrows(IllegalArgumentException.class,
                    () -> new CustomerFormPage(fixture.driver));
            Assert.assertTrue(screenError.getMessage().contains(screenKey));
            System.setProperty(screenKey, "12");
            System.setProperty(fieldKey, "0");
            var fieldError = Assert.expectThrows(IllegalArgumentException.class,
                    () -> new CustomerFormPage(fixture.driver));
            Assert.assertTrue(fieldError.getMessage().contains(fieldKey));
        } finally {
            if (oldField == null) System.clearProperty(fieldKey); else System.setProperty(fieldKey, oldField);
            if (oldScreen == null) System.clearProperty(screenKey); else System.setProperty(screenKey, oldScreen);
        }
    }

    @Test public void verifiesUntouchedBirthdayWithoutOpeningOrSelectingADate() throws Exception {
        try (Fixture fixture = new Fixture()) {
            var values = fixture.page.readValues();
            Assert.assertEquals(values.phone(), "", "The placeholder represents an empty optional phone field");
            Assert.assertNull(values.month());
            Assert.assertNull(values.day());
            Assert.assertNull(values.year());
            Assert.assertTrue(fixture.executor.clicked.isEmpty(), "Reading an untouched birthday must not open its picker");
            Assert.assertTrue(fixture.executor.typed.isEmpty());
        }
    }

    @Test public void doesNotTreatAnUnexpectedBirthdaySummaryAsEmpty() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.birthdayValue = "unrecognized date";
            Assert.expectThrows(IllegalStateException.class, fixture.page::readValues);
        }
    }

    @Test public void dismissesTheNativeKeyboardBeforeReadingOptionalFields() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.keyboardVisible = true;
            fixture.page.dismissKeyboard();
            Assert.assertEquals(fixture.executor.clicked, List.of("Hide keyboard"));
            Assert.assertFalse(fixture.executor.keyboardVisible);
            fixture.page.dismissKeyboard();
            Assert.assertEquals(fixture.executor.clicked.size(), 1, "Do not tap when the keyboard is already hidden");
        }
    }

    @Test public void sharedSessionAlreadyOnHomeDoesNotAttemptPinEntry() throws Exception {
        try (Fixture fixture = new Fixture()) {
            new AssociateLoginPage(fixture.driver).ensureSignedIn("1234");
            Assert.assertTrue(fixture.executor.typed.isEmpty());
            Assert.assertTrue(fixture.executor.lookups.isEmpty(), "Home must not trigger PIN digit lookup");
        }
    }

    @Test public void partialBirthdayNeverTouchesTheYearControl() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.page.selectBirthday(MonthDay.of(5, 15), null);
            Assert.assertTrue(fixture.executor.typed.isEmpty(), "Staged birthday uses buttons, not keyboard entry");
            Assert.assertFalse(fixture.executor.typed.stream().anyMatch(value -> value.startsWith("Year=")), "Default year must remain untouched");
            Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:May", "option:15", "Proceed"));
            Assert.assertNull(fixture.page.readValues().year());
        }
    }

    @Test public void fullBirthdayUsesObservedMonthDayYearStages() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.page.selectBirthday(MonthDay.of(2, 29), 2000);
            Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:February", "option:29", "option:2000", "Proceed"));
        }
    }

    @Test public void birthdayOptionsAreScrolledInsideTheModalBeforeTapping() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.birthdayOptionOffscreen = true;
            fixture.page.selectBirthday(MonthDay.of(8, 24), 1990);
            Assert.assertEquals(fixture.executor.scrolled, List.of("birthday options"));
            Assert.assertEquals(fixture.executor.clicked,
                    List.of("Birthday", "option:August", "option:24", "option:1990", "Proceed"));
            Assert.assertEquals(fixture.page.readValues().year(), Integer.valueOf(1990));
        }
    }

    @Test public void birthdayWaitsForDayOptionsAfterMonthHeaderUpdates() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.birthdayOptionDelay = 2;
            fixture.page.selectBirthday(MonthDay.of(5, 15), null);
            Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:May", "option:15", "Proceed"));
        }
    }

    @Test public void readsAppliedBirthdayWithoutOpeningThePicker() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.birthdayValue = "May 15, 1920";
            var actual = fixture.page.readValues();
            Assert.assertEquals(actual.month(), Integer.valueOf(5));
            Assert.assertEquals(actual.day(), Integer.valueOf(15));
            Assert.assertEquals(actual.year(), Integer.valueOf(1920));
            Assert.assertTrue(fixture.executor.clicked.isEmpty());
        }
    }

    @Test public void readsObservedYearlessBirthdayLabelWithoutInventingADefaultYear() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.executor.birthdayValue = "May , 15";
            var actual = fixture.page.readValues();
            Assert.assertEquals(actual.month(), Integer.valueOf(5));
            Assert.assertEquals(actual.day(), Integer.valueOf(15));
            Assert.assertNull(actual.year());
        }
    }

    @Test public void disabledProceedDoesNotAdvanceOrSave() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.proceedDisabled = true;
                Assert.expectThrows(org.openqa.selenium.TimeoutException.class,
                        () -> fixture.page.selectBirthday(MonthDay.of(5,15), null));
                Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:May", "option:15"));
            }
        });
    }

    @Test public void proceedMustClosePickerBeforeContinuing() throws Exception {
        String key = "wait.customer.screen.seconds", previous = System.getProperty(key);
        System.setProperty(key, "1");
        try (Fixture fixture = new Fixture()) {
            fixture.executor.proceedDoesNotClose = true;
            Assert.expectThrows(org.openqa.selenium.TimeoutException.class,
                    () -> fixture.page.selectBirthday(MonthDay.of(5,15), null));
            Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:May", "option:15", "Proceed"));
        } finally {
            if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
        }
    }

    @Test public void incorrectAppliedBirthdayIsRejectedAfterProceed() throws Exception {
        withShortFieldWait(() -> {
            try (Fixture fixture = new Fixture()) {
                fixture.executor.wrongBirthdaySummary = true;
                Assert.expectThrows(org.openqa.selenium.TimeoutException.class,
                        () -> fixture.page.selectBirthday(MonthDay.of(5,15), null));
                Assert.assertEquals(fixture.executor.clicked, List.of("Birthday", "option:May", "option:15", "Proceed"));
            }
        });
    }

    private static final class Fixture implements AutoCloseable {
        private final PickerExecutor executor = new PickerExecutor();
        private final IOSDriver driver = new IOSDriver(executor, new XCUITestOptions());
        private final CustomerFormPage page = new CustomerFormPage(driver);
        Fixture() throws Exception { }
        @Override public void close() { try { driver.quit(); } finally { executor.client.close(); } }
    }

    private static final class PickerExecutor extends HttpCommandExecutor {
        private final List<String> lookups = new ArrayList<>();
        private final List<String> typed = new ArrayList<>();
        private final List<String> clicked = new ArrayList<>();
        private final List<String> scrolled = new ArrayList<>();
        private boolean localResidentSelected;
        private boolean localResidentOffscreen;
        private boolean localResidentEnabled = true;
        private boolean ignoreLocalResidentTap;
        private boolean duplicateResidentText;
        private boolean ambiguousResidentScreenshot;
        private boolean keyboardVisible;
        private boolean emailObscuredByKeyboard;
        private boolean hideKeyboardAfterTyping;
        private boolean keyboardStaysHiddenAfterReopen;
        private boolean showSelectionMenuOnReopen;
        private boolean selectionMenuVisible;
        private int selectionMenusOpened;
        private int keyboardDelayPollsOnReopen;
        private int pendingKeyboardPolls;
        private boolean refuseLastNameFocus;
        private boolean nextAdvancesFocus;
        private boolean advanceActionAvailable = true;
        private boolean returnLeavesFocusUnchanged;
        private String focusedField;
        private int focusDelayPolls;
        private int remainingFocusPolls;
        private String pendingFocus;
        private String birthdayValue;
        private boolean birthdayPickerOpen;
        private Integer selectedYear;
        private String selectedMonth;
        private String selectedDay;
        private String birthdayStage = "month";
        private boolean birthdayOptionOffscreen;
        private int birthdayOptionDelay;
        private int pendingBirthdayOptionPolls;
        private boolean proceedDisabled;
        private boolean proceedDoesNotClose;
        private boolean wrongBirthdaySummary;
        private boolean noActiveElementThrows;
        private boolean replaceFirstNameOnClear;
        private boolean firstNameReplaced;
        private RuntimeException activeElementFailure;
        PickerExecutor() throws Exception { super(URI.create("http://127.0.0.1:1").toURL()); }

        @Override public Response execute(Command command) {
            Map<String, ?> parameters = command.getParameters();
            Object value = switch (command.getName()) {
                case "newSession" -> Map.of("platformName", "iOS", "appium:automationName", "XCUITest");
                case "findElement" -> {
                    String selector = selector(parameters);
                    if ((selector.equals("Proceed") || List.of("Month", "Day", "Year").contains(selector)) && !birthdayPickerOpen)
                        throw new org.openqa.selenium.NoSuchElementException("Birthday picker is closed");
                    if (selector.equals("XCUIElementTypeKeyboard")) updateKeyboardAppearance();
                    if (selector.equals("XCUIElementTypeKeyboard") && !keyboardVisible)
                        throw new org.openqa.selenium.NoSuchElementException("Keyboard hidden");
                    lookups.add(selector);
                    yield element(selector.equals("XCUIElementTypeKeyboard") ? "keyboard" : selector);
                }
                case "findElements" -> {
                    String selector = selector(parameters);
                    if (selector.equals("Proceed") || List.of("Month", "Day", "Year").contains(selector))
                        yield birthdayPickerOpen ? List.of(element(selector)) : List.of();
                    if (selector.equals("Local Resident")) {
                        boolean buttonOnly = parameters.get("value").toString().startsWith("type == 'XCUIElementTypeButton'");
                        yield duplicateResidentText && !buttonOnly
                                ? List.of(element(selector), element("resident-label-1"), element("resident-label-2"))
                                : List.of(element(selector));
                    }
                    if (selector.equals("Screen.Home") || selector.equals("Component.AppNavigation.TabBar.NavUtility.lockScreen"))
                        yield List.of(element("home"));
                    if (selector.equals("XCUIElementTypeKeyboard")) {
                        updateKeyboardAppearance();
                        yield keyboardVisible ? List.of(element("keyboard")) : List.of();
                    }
                    if (selector.endsWith("(required)") || selector.equals("First Name, This field is required") || selector.equals("Phone Number")
                            || selector.startsWith("Screen.CustomerInfo."))
                        yield List.of(element(selector));
                    yield List.of();
                }
                case "findChildElements" -> {
                    String selector = parameters.get("value").toString();
                    if ("Screen.UIExtensionModal".equals(parameters.get("id"))) {
                        if (pendingBirthdayOptionPolls > 0) { pendingBirthdayOptionPolls--; yield List.of(); }
                        String option = selector.substring(selector.indexOf("name == '") + 9, selector.length() - 1);
                        boolean month = java.util.Arrays.stream(java.time.Month.values()).anyMatch(m -> m.name().equalsIgnoreCase(option));
                        boolean allowed = birthdayStage.equals("month") ? month : option.matches("[0-9]+");
                        yield allowed && birthdayPickerOpen ? List.of(element("option:" + option)) : List.of();
                    }
                    if (!"keyboard".equals(parameters.get("id"))) throw new AssertionError("Action must be scoped to keyboard");
                    String action = nextAdvancesFocus ? "Next" : "Return";
                    if (advanceActionAvailable && selector.contains("'" + action + "'")) yield List.of(element(action));
                    if (selector.contains("'Hide keyboard'")) yield List.of(element("Hide keyboard"));
                    yield List.of();
                }
                case "getActiveElement" -> {
                    if (activeElementFailure != null) throw activeElementFailure;
                    if (pendingFocus != null && remainingFocusPolls-- <= 0) {
                        focusedField = pendingFocus;
                        pendingFocus = null;
                    }
                    if (noActiveElementThrows && focusedField == null)
                        throw new org.openqa.selenium.NoSuchElementException("No active element");
                    yield element(focusedField == null ? "unfocused" : focusedField);
                }
                case "clickElement" -> {
                    String id = parameters.get("id").toString();
                    clicked.add(id);
                    if (id.equals("Local Resident")) {
                        if (!ignoreLocalResidentTap) localResidentSelected = !localResidentSelected;
                        yield null;
                    }
                    if (id.equals("Birthday")) { birthdayPickerOpen = true; birthdayStage = "month"; yield null; }
                    if (id.equals("Month")) { birthdayStage = "month"; yield null; }
                    if (id.startsWith("option:")) {
                        String selected = id.substring(7);
                        switch (birthdayStage) {
                            case "month" -> { selectedMonth = selected; selectedDay = null; selectedYear = null; birthdayStage = "day"; pendingBirthdayOptionPolls = birthdayOptionDelay; }
                            case "day" -> { selectedDay = selected; birthdayStage = "year"; }
                            case "year" -> { selectedYear = Integer.valueOf(selected); birthdayStage = "review"; }
                            default -> throw new AssertionError("Option selected outside its stage");
                        }
                        yield null;
                    }
                    if (id.equals("Proceed")) {
                        if (!proceedDoesNotClose) {
                            birthdayPickerOpen = false;
                            birthdayValue = selectedMonth + " , " + (wrongBirthdaySummary ? "16" : selectedDay)
                                    + (selectedYear == null ? "" : " , " + selectedYear);
                        }
                        yield null;
                    }
                    if (id.equals("Hide keyboard")) keyboardVisible = false;
                    else if (id.equals("Return") || id.equals("Next")) {
                        if (nextAdvancesFocus) {
                            focusedField = switch (focusedField) {
                                case "First Name (required)" -> "Last Name (required)";
                                case "Last Name (required)" -> "Email Address (required)";
                                case "Email Address (required)" -> "Phone Number";
                                default -> throw new AssertionError("Unexpected focus transition");
                            };
                        } else if (!returnLeavesFocusUnchanged) keyboardVisible = false;
                    } else if (id.endsWith("(required)") || id.equals("Phone Number") || id.startsWith("Screen.CustomerInfo.")) {
                        selectionMenuVisible = false;
                        if (refuseLastNameFocus && id.equals("Last Name (required)")) yield null;
                        if (focusDelayPolls == 0) focusedField = id;
                        else {
                            pendingFocus = id;
                            remainingFocusPolls = focusDelayPolls;
                        }
                        keyboardVisible = true;
                        boolean reopening = hideKeyboardAfterTyping && !typed.isEmpty()
                                && typed.getLast().startsWith(id + "=");
                        if (reopening && keyboardStaysHiddenAfterReopen) {
                            keyboardVisible = false;
                            if (showSelectionMenuOnReopen) {
                                selectionMenuVisible = true;
                                selectionMenusOpened++;
                            }
                        } else if (reopening && keyboardDelayPollsOnReopen > 0) {
                            keyboardVisible = false;
                            pendingKeyboardPolls = keyboardDelayPollsOnReopen;
                        }
                    }
                    yield null;
                }
                case "isElementDisplayed" -> {
                    if ("Local Resident".equals(parameters.get("id"))) yield !localResidentOffscreen;
                    if (parameters.get("id").toString().startsWith("option:")) yield !birthdayOptionOffscreen;
                    if (List.of("Proceed", "Month", "Day", "Year").contains(parameters.get("id"))) yield birthdayPickerOpen;
                    if (emailObscuredByKeyboard && keyboardVisible
                            && "Email Address (required)".equals(parameters.get("id")))
                        yield "Email Address (required)".equals(focusedField);
                    yield true;
                }
                case "isElementEnabled" -> "Local Resident".equals(parameters.get("id")) ? localResidentEnabled
                        : !(proceedDisabled && "Proceed".equals(parameters.get("id")));
                case "isElementSelected" -> {
                    Assert.assertEquals(parameters.get("id"), "Local Resident");
                    yield false; // The observed custom control does not expose native selected state.
                }
                case "getElementRect" -> {
                    String id = parameters.get("id").toString();
                    if (id.equals("Screen.UIExtensionModal")) yield Map.of("x",0,"y",0,"width",320,"height",400);
                    if (id.equals("Proceed")) yield Map.of("x",200,"y",350,"width",100,"height",20);
                    if (id.startsWith("option:")) yield Map.of("x",20,"y",birthdayOptionOffscreen ? 830 : 120,"width",280,"height",20);
                    yield Map.of("x", 20, "y", 40, "width", 140, "height", 22);
                }
                case "getCurrentWindowSize" -> Map.of("width", 320, "height", 200);
                case "screenshot" -> residentScreenshot();
                case "executeScript" -> {
                    if (parameters.get("script").equals("mobile: dragFromToForDuration")) {
                        birthdayOptionOffscreen = false;
                        scrolled.add("birthday options");
                        yield null;
                    }
                    Assert.assertEquals(parameters.get("script"), "mobile: scrollToElement");
                    var args = (List<?>) parameters.get("args");
                    var scroll = (Map<?, ?>) args.getFirst();
                    Assert.assertEquals(scroll.get("elementId"), "Local Resident");
                    scrolled.add("Local Resident");
                    localResidentOffscreen = false;
                    yield null;
                }
                case "clearElement" -> {
                    if (replaceFirstNameOnClear && "First Name (required)".equals(parameters.get("id"))) {
                        firstNameReplaced = true;
                        focusedField = "First Name, This field is required";
                    }
                    yield null;
                }
                case "getElementTagName" -> "XCUIElementTypePickerWheel";
                case "getElementAttribute" -> {
                    String id = parameters.get("id").toString();
                    String attribute = parameters.get("name").toString();
                    if (id.equals("Birthday")) yield attribute.equals("label") ? "Birthday" + (birthdayValue == null ? "" : ", " + birthdayValue) : null;
                    yield switch (id) {
                        case "First Name (required)" -> "Automation";
                        case "Last Name (required)" -> "Required";
                        case "Email Address (required)" -> "automation@example.com";
                        case "Phone Number" -> "Enter your phone number";
                        case "Year" -> selectedYear == null ? "Year" : "Year, " + selectedYear;
                        case "Month" -> selectedMonth == null ? "Month" : "Month, " + selectedMonth;
                        case "Day" -> selectedDay == null ? "Day" : "Day, " + selectedDay;
                        default -> throw new AssertionError("Unexpected field attribute read");
                    };
                }
                case "sendKeysToElement" -> {
                    String id = parameters.get("id").toString();
                    if (firstNameReplaced && id.equals("First Name (required)"))
                        throw new org.openqa.selenium.StaleElementReferenceException("First Name was replaced after clear");
                    if (id.endsWith("(required)") || id.equals("Phone Number") || id.startsWith("Screen.CustomerInfo."))
                        Assert.assertEquals(id, focusedField, "Input must wait for field focus");
                    if (emailObscuredByKeyboard) keyboardVisible = true;
                    Object input = parameters.get("value");
                    String text;
                    if (input instanceof CharSequence[] parts) text = String.join("", parts);
                    else if (input instanceof List<?> parts) text = parts.stream().map(Object::toString)
                            .collect(java.util.stream.Collectors.joining());
                    else throw new AssertionError("Missing native sendKeys value");
                    typed.add(parameters.get("id") + "=" + text);
                    if (id.equals("Year")) selectedYear = Integer.parseInt(text);
                    if (id.equals("Month")) selectedMonth = text;
                    if (id.equals("Day")) selectedDay = text;
                    if (hideKeyboardAfterTyping) {
                        keyboardVisible = false;
                        focusedField = null;
                    }
                    yield null;
                }
                case "quit" -> null;
                default -> throw new AssertionError("Unexpected native command: " + command.getName());
            };
            Response response = new Response();
            response.setSessionId("customer-picker-stub");
            response.setStatus(0);
            response.setState("success");
            response.setValue(value);
            return response;
        }

        private Map<String, String> element(String id) {
            return Map.of("element-6066-11e4-a52e-4f735466cecf", id);
        }

        private void updateKeyboardAppearance() {
            if (pendingKeyboardPolls > 0 && --pendingKeyboardPolls == 0) keyboardVisible = true;
        }

        private String residentScreenshot() {
            try {
                var image = new java.awt.image.BufferedImage(640, 400, java.awt.image.BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < 400; y++) for (int x = 0; x < 640; x++) {
                    double radius = Math.hypot(x - 62, y - 102);
                    boolean dark = localResidentSelected ? radius <= 18 : radius >= 17 && radius <= 18;
                    if (ambiguousResidentScreenshot) dark = (x + y) % 2 == 0;
                    image.setRGB(x, y, dark ? 0 : 0xffffff);
                }
                var bytes = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(image, "png", bytes);
                return java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
            } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        }

        private String selector(Map<String, ?> parameters) {
            String selector = parameters.get("value").toString();
            if (selector.equals("type == 'XCUIElementTypeButton' AND name == 'Local Resident'")) return "Local Resident";
            for (String part : List.of("Month", "Day", "Year"))
                if (selector.startsWith("type == 'XCUIElementTypeButton' AND (name == '" + part + "'")) return part;
            if (selector.startsWith("type == 'XCUIElementTypeButton' AND (name == 'Birthday'")) return "Birthday";
            if (selector.startsWith("type == 'XCUIElementTypeButton' AND (name == 'Proceed'")) return "Proceed";
            if (selector.startsWith("type == 'XCUIElementTypeTextField' AND (label == 'First Name (required)'"))
                return firstNameReplaced ? "First Name, This field is required" : "First Name (required)";
            return selector;
        }
    }
}
