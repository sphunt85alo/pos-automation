# pos-automation

Appium/XCUITest tests use one serial iPad session per TestNG suite. Run Maven from
this directory with Java 24 or newer. Device configuration follows
`config.properties.example`; use `-Dconfig.file=/absolute/path/config.properties`
or `POS_CONFIG_FILE` for an external configuration file.

## Suite summary and Allure reports

The local summary includes an overall status pie chart and a chart per test class
(`SanitySuite`, `CustomerSuite`, etc.), with counts, percentages, duration and
pass rate. Runtime exceptions are Broken; assertion failures are Failed.
Setup/cleanup failures are listed separately and make the run fail without
inflating the pie chart's test count. Allure's default synthetic configuration
results remain visible, so its total can be higher by those configuration failures.

Suite headings use readable names, for example **Sanity Suite**. Results tables
use **Test Scenarios**, **Status**, **Duration (Seconds)** and **Error Type**;
missing errors display **N/A**. The Sanity scenarios display as **Simple Sale**,
**Apply FT Employee EDP Discount**, and **Role Validation for EDP Title Enable**.
The same names and suite label are applied to native Allure test results while
Java method names and Maven test selectors remain unchanged.
Failed and broken scenarios appear after passed/skipped rows in each suite's
summary table; failed setup/cleanup entries follow them at the bottom.
`SanitySuite.cleanUpEdpScenario` displays as **EDP Clean Up**, and
`SanitySuite.cleanUpSimpleSale` displays as **Simple Sale Clean Up**. These configuration
failures remain separate from the pie chart's scenario counts.
CustomerSuite uses **Add Customer** as its report title. Its
scenarios display as **add Customer With FullBirthday**, **addCustomer WithMonthAndDay**,
and **add Customer WithRequiredFields**. The underlying CustomerSuite grouping
identity and sequential execution priorities are retained.

```properties
report.summary.enabled=true
report.summary.groupBy=testClass
report.summary.chart.type=pie
report.summary.chart.perSuite=true
```

`groupBy=testClass` and `chart.type=pie` are the supported values. Turning off
`perSuite` retains the overall chart and per-suite JSON statistics. Turning off
`summary.enabled` retains the original table report. Each report folder contains
`report.html`, `summary.json`, `overall.png`, and numbered suite PNGs. The HTML
embeds its chart images and can be opened by itself. Configuration, employee PINs,
customer details, and test parameters are not dumped into summary metadata; only
the existing environment/device/app/build fields are included.

For isolated results and reliable Allure generation, use the wrapper from this
directory (Maven is discovered on PATH, with the existing IntelliJ installation
as a fallback):

```sh
python3 scripts/run_suites.py --suites SanitySuite
python3 scripts/run_suites.py --suites SanitySuite,CustomerSuite
python3 scripts/run_suites.py --suites 'SanitySuite#applyFtEmployeeDiscount'
# Optional flags: --config /absolute/config.properties --maven-arg=-o
```

The wrapper disables email and writes a new folder under `results/run-reports`
(`--output` changes this parent). Each folder has test/report logs, `run.json`,
an `index.html` landing page, isolated `allure-results`, generated `allure-report`,
and a timestamped `summary` subfolder. It attempts Allure generation after failed
tests and returns the original test failure code; a report failure or missing
summary also produces a nonzero result. It never copies prior test results into
a new run. Only Allure history from the latest report for the same selection is
carried forward, preserving trend data separately from current results.

To follow links into Allure, serve the printed run folder over HTTP and open
the landing page; Allure's assets require a web server:

```sh
python3 -m http.server 8080 --directory results/run-reports/YOUR_RUN_ID
```

Open `http://localhost:8080`. A published detailed report can still be linked
through the existing `report.allure.url` setting. The existing email delivery
keeps its table summary; the pie charts are saved in the local report. Validation
does not send email. Direct IDE runs still produce local summaries; use
`-Djava.awt.headless=true` in the IDE run configuration for chart rendering.
Maven sets this automatically. Surefire results are isolated in
`target/unit-allure-results`; the wrapper supplies a unique results directory.

Device-free validation and an intentionally failing report preview:

```sh
mvn test -Dtest=RunReportTest,SummaryReportTest -Dreport.email.enabled=false
python3 -m unittest discover -s scripts -p 'test_run_suites.py'
# Expected exit code 1: fixtures deliberately fail to exercise failure reporting.
python3 scripts/run_suites.py --unit-tests MixedResults,SetupFailure --output target/report-workflow-preview
```

`SummaryReportTest` also writes a clearly marked synthetic dashboard to
`target/report-preview/current/report.html`. This preview is not a device test run.

## WebDriverAgent reuse and app state

For POS screens that continuously update, `wda.idle.timeout.seconds=1` limits
XCTest's native idle wait. The value must be a positive integer; leaving it unset
preserves the driver default. Page objects continue to wait for their required
elements and screen transitions. This setting reduces slow taps; it does not
replace device certificate trust or XCTest authorization.

`DriverFactory` applies these defaults through the existing configuration precedence:

```properties
wda.useNewWDA=false
wda.showXcodeLog=false
app.noReset=true
app.forceAppLaunch=false
app.shouldTerminateApp=false
```

The driver reuses a healthy running WDA listener when available, and preserves POS
state instead of forcing a restart at suite startup. Each TestNG suite still owns
one Appium session shared by its serial tests; teardown quits that session. This
does not reconnect to an old session ID after a previous Maven process has ended.
Failure recovery can still restart POS. Tests therefore need a clean Home/cart
starting state, and existing cleanup remains responsible for leaving that state.

Run all customer combinations in one Maven invocation to share that session.
Explicit TestNG priorities order them 1 → 2 → 3 without dependencies that would
skip later scenarios after a failure:

```sh
mvn test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=CustomerSuite -Dwda.useNewWDA=false -Dwda.showXcodeLog=true \
  -Dreport.email.enabled=false
```

Three separate Maven invocations create three separate driver sessions, even
when launched sequentially. `showXcodeLog` captures a new Xcode launch; attaching
to a cached WDA does not produce a new Xcode build/test log.

To connect explicitly to an already running WDA listener, optionally set:

```properties
wda.webDriverAgentUrl=http://127.0.0.1:8100/
```

The endpoint must already be reachable from the Mac, including any USB port
forwarding. Its HTTP status endpoint is `/status`. Leave the URL unset for normal
WDA detection/startup. Setting a URL together with `wda.useNewWDA=true` is rejected
before session creation; choose either an existing listener or a deliberate WDA
rebuild/reinstall. URLs must use HTTP(S) without embedded credentials or fragments.

An external Appium server can also be selected with the existing
`appium.server.managed=false` and `appium.server.url=http://127.0.0.1:4723/` settings.
The Appium server must already be running. Keeping that server alive does not keep
the suite's driver session alive after teardown.

These options do not fix iPad authorization: enable **Settings > Developer > Enable
UI Automation**, enable Developer Mode, trust the device/development app as required,
and keep the iPad unlocked. After repairing a Code 41 authorization failure, restart
the failed WDA process once before attempting to reuse it.

Environment overrides include `POS_WDA_USE_NEW_WDA`, `POS_WDA_SHOW_XCODE_LOG`, `POS_WDA_WEB_DRIVER_AGENT_URL`,
`POS_APP_NO_RESET`, `POS_APP_FORCE_APP_LAUNCH`, and `POS_APP_SHOULD_TERMINATE_APP`.

For recovery after Code 41, stop other automation targeting the iPad, unlock it and
confirm Enable UI Automation is ON. Stop the failed WDA runner. Leave
`wda.webDriverAgentUrl` unset at every configuration source and run:

```sh
python3 scripts/recover_wda.py
# Also validate Combination 1 twice after successful reuse checks (creates test customers):
python3 scripts/recover_wda.py --with-customer-checks
# After fixing device certificate trust, resume without another uninstall:
python3 scripts/recover_wda.py --reuse-only --with-customer-checks
# If Maven is not on PATH, append --mvn /absolute/path/to/mvn.
# For external configuration, append --config-file /absolute/path/config.properties.
```

This explicit command starts one fresh WDA with Xcode logs enabled, checks UI
lookup and screenshot authorization, closes the Appium session, and starts two
more sessions with `useNewWDA=false` and Xcode logging disabled. It checks the
reuse log marker on both subsequent sessions. Each phase has its own log under
`target/wda-recovery/`, with a `results.json` summary. It stops on the first failure
or a five-minute phase timeout, and does not automatically retry installation.
The overrides exist only in each Maven invocation; configuration files remain
unchanged. `WdaSessionCheck` runs only when explicitly selected, not as part of
the normal customer suites. A fresh WDA startup is a recovery attempt, not a
guaranteed authorization fix. If Code 41 persists, inspect the captured Xcode
error before attempting another reinstall.

If Xcode reports that the Developer App certificate is not trusted, open iPad
Settings → General → VPN & Device Management and trust the relevant Developer App
certificate. Then use `--reuse-only` to start the installed WDA and perform the
two reuse checks without uninstalling it again.

## WDA reuse diagnostics

`DriverFactory` validates native application lookup and screenshot access before
publishing a session to tests. A successful WDA `/status` response alone does not
prove XCTest authorization. The polling budget is `wda.health.timeout.seconds=10`;
it does not interrupt a native command already in flight. A failed check closes
the candidate session and preserves the original error. Startup errors identify
`XCTEST_AUTHORIZATION_DENIED`, `DEVICE_PAIRING_INVALID`, or
`WDA_STARTUP_OR_UI_ACCESS_FAILED`. On Code 41 only, startup may restart the
installed WDA runner once and retry session creation. This macOS recovery uses
`devicectl` to identify exactly one `WebDriverAgentRunner-Runner` process on the
configured device, terminates it, and lets Appium relaunch it with `useNewWDA=false`.
It never uninstalls WDA or resets POS. Ambiguous/missing runners, invalid pairing,
failed native commands, and a failed second attempt stop recovery. Both startup
errors are retained if the retry fails. Disable with
`wda.restartOnAuthorizationFailure=false`. Recovery is bypassed when a WDA URL
is pinned or `useNewWDA=true` is explicitly selected.

Compare three serial session checks using a server per suite with three checks
using one persistent Appium process:

```sh
python3 scripts/recover_wda.py --reuse-only --server-mode compare \
  --mvn '/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn'
```

Use `--server-mode persistent` to start a temporary server shared across phases,
or `--server-mode external` with `--server-url http://127.0.0.1:4723` and
`--server-log /path/to/appium.log` to use an existing server. Only a server started by this command is stopped by it. Supply `--appium`
when its executable is not on PATH or in the configured JetBrains Node fallback.
The script does not change configuration files. Leave `wda.webDriverAgentUrl`
unset to validate Appium's cached-runner detection; a pinned URL bypasses that path.

Add `--with-sanity-checks` to run two cash sales **only after** all three session
checks pass. This creates two store transactions. Each later reuse check and the
second sale must show Appium's cached-WDA marker as well as successful native UI
access, without needing a runner restart. Diagnostic runs disable startup recovery
by default to expose lifecycle failures. Add `--recover-authorization` to allow
one recovery in each invocation; a restart during a later reuse check still fails
strict reuse validation. Missing evidence fails validation even if Maven exits
zero. In compare mode a failed managed-server check still permits the persistent-server comparison;
a failed check skips subsequent phases within that mode. Overall success requires
both modes to pass.

Each mode writes phase logs, before/after WDA and Appium status snapshots, process
ownership snapshots, and `results.json` under `target/wda-recovery/<run>/<mode>/`.
A top-level `summary.json` records each mode's result. Status snapshots may be
unavailable after USB forwarding is closed; UI access and Maven results determine
success. Xcode logs are enabled for every diagnostic phase, but attaching to an
existing WDA does not produce a new Xcode launch log. Each Maven phase has a
five-minute timeout; termination cleans up the phase's process group.

For recovery plus repeated sales validation:

```sh
python3 scripts/recover_wda.py --reuse-only --server-mode persistent \
  --recover-authorization --with-sanity-checks \
  --mvn '/Applications/IntelliJ IDEA.app/Contents/plugins/maven-plugin/lib/maven3/bin/mvn'
```

The default command without `--reuse-only` retains the explicit one-time
`useNewWDA=true` recovery behavior described above, followed by a normal baseline
session and two reuse checks. The fresh bootstrap is separate because Appium may
stop a `useNewWDA=true` runner at teardown. Use it only when a deliberate
rebuild/reinstall is needed. Repeated Code 41 requires device authorization and
runner lifecycle diagnosis; use the comparison results to choose server ownership
for the affected environment.

Device-free workflow checks:

```sh
python3 -m unittest discover -s scripts -p 'test_recover_wda.py'
mvn test -Dtest=DriverFactoryTest -Dreport.email.enabled=false
```

## EDP discount scenarios

`SanitySuite` includes independent `applyFtEmployeeDiscount` (`edp-ft`) and
`edpRequiresIdConfirmation` (`edp-id-required`) tests. Both use group `edp`, read
`managerAssociate` through `ConfigManager`, and explicitly lock and sign in so
an existing Home session cannot silently retain the wrong associate. The cash
sale explicitly signs in with `associate`. EDP teardown clears only the cart
claimed empty by that scenario and restores the configured associate.

`EdpDiscountPage` owns employee phone entry, Verify, employee details, ID
confirmation, Apply, and Change Number. `Pages` creates it lazily per invocation.
Native selectors captured on 2026-10-26 live in `locators/edp.properties` and use
the existing configuration override mechanism. `EdpCartPage` waits for the line
discount and recalculated totals instead of treating modal dismissal as success.
The positive `applyFtEmployeeDiscount` scenario skips the cart item editor,
validates the discount, and then uses the same cash checkout flow as Simple Sale.
Both require a payment completion screen and verify that checkout emptied the cart
and detached the customer. Simple Sale also verifies the updated cart quantity
before payment. EDP restores the normal associate after checkout or after removing
the unpaid cart in the ID-confirmation scenario.

Before cash submission, recovery can relaunch the app to exit checkout and clear a
cart whose customer and product match the test. After submission is attempted,
recovery relaunches and checks the cart without clearing it or retrying payment.
If the cart cannot be verified empty, the remaining scenarios in that TestNG suite
are skipped. The original checkout failure is retained even when recovery verifies
an empty cart.
On builds that incorrectly report the displayed checkout controls as invisible
after EDP, cash selection uses the unique control's native bounds, requiring an
enabled target inside the window. The exact-total action is tapped once.

The configured regression fixture is employee phone `3475851178`, returned name
`James Lee`, and SKU `W5604R014`. The live manager flow applied
`RETAIL_ONLY_EMPLOYEE_DISCOUNT`, reducing the one-item price from $118.00 to
$59.00. `edp.ft.expectedPercent=50` records this observed regression baseline;
it is not independent confirmation of the business policy. Confirm the approved
rate before treating these assertions as policy validation. The employee screen
exposes name, job title, location, and spending limits, but no FT/PT status label;
FT is the supplied fixture classification. Expected employee name and rate remain
configurable independently of the current app response.

Settings in `config.properties` (or the existing JVM/environment overrides):

```properties
managerAssociate=YOUR_MANAGER_ASSOCIATE_PIN
edp.ft.employeePhone=3475851178
edp.ft.employeeName=James Lee
edp.ft.sku=W5604R014
edp.ft.expectedPercent=50
edp.roundingMode=HALF_UP
edp.discountName=RETAIL_ONLY_EMPLOYEE_DISCOUNT
wait.edp.screen.seconds=30
# Optional; otherwise reuse sale.customerEmail.
# edp.customerEmail=YOUR_TEST_CUSTOMER_EMAIL
```

The observed custom ID radio always reports native `selected=false`, including
when checked. The page taps it once and verifies the application's Apply button
becomes enabled. Repeated confirmation does not toggle it off. Apply is guarded
until verification and ID confirmation succeed. The positive scenario checks
the EDP entry becomes disabled afterward, preventing a second application.
Changing employee number invalidates the page's verification state.

The cart checks are scoped to one USD item with quantity one: the same product
title, expected net and original prices, EDP discount name, matching subtotal,
and total equal to recalculated subtotal plus displayed tax. They do not claim
to independently validate the tax rate, FT eligibility policy, mixed carts,
excluded SKUs, or discount stacking. Those scenarios need their own approved
fixtures and expectations. Existing cart contents cause a failure rather than
being cleared. Successful EDP tests leave Home with an empty cart and the normal
associate signed in. Failure cleanup errors preserve the original test failure.

```sh
# Both EDP scenarios; the positive scenario completes a cash sale.
mvn test-compile failsafe:integration-test failsafe:verify \
  -Dit.test=SanitySuite -Dgroups=edp -Dreport.email.enabled=false

# Only the positive EDP cash-sale scenario.
mvn test-compile failsafe:integration-test failsafe:verify \
  '-Dit.test=SanitySuite#applyFtEmployeeDiscount' -Dreport.email.enabled=false

# Device-free checks.
mvn test -Dreport.email.enabled=false
```

## Customer module

`CustomerSuite` implements three independent tests:

| Method | Input | Birthday expectation |
| --- | --- | --- |
| `addCustomerWithRequiredFields` | First name, last name, email | Month/day unset; phone empty |
| `addCustomerWithMonthAndDay` | Names, email, phone, birthday month/day | Year remains unspecified |
| `addCustomerWithFullBirthday` | Names, email, phone, birthday month/day/year | Exact selected date |

Each invocation generates sequential customer names and a short unique email, starts from Home (signing in only when
the PIN screen is visible), opens the creation form, fills the selected fields,
saves, checks the customer attached to the cart, opens customer details and taps
Done. It verifies that the same customer remains attached, then taps the top-right
cart trash icon and verifies Add Customer returns. Contact fields and birthday
values are checked on the creation form before saving. Tests have no method dependencies
and must remain serial. Failed invocations attempt to detach the test customer
before the inherited app recovery; cleanup errors do not replace the test failure.
Created customer records remain in the store.

### UI mappings requiring device verification

The captured creation hierarchy confirms **New Customer**, **First Name (required)**,
**Last Name (required)**, **Email Address (required)**, **Phone Number**, **Local Resident**, **Birthday**,
**Save & Add to Cart**, and **Cancel**. These names are mapped in
`src/test/resources/locators/customer.properties`. Edit this source resource;
`target/test-classes/locators/customer.properties` is regenerated by Maven.
Birthday opens the separate `Screen.UIExtensionModal` Birthday page. Device XML
confirmed staged option buttons: selecting Month enables Day, selecting Day enables
Year and Proceed. Combination 2 selects May and 15 and leaves Year blank; its applied
summary is `Birthday, May , 15`. Combination 3 selects August, 24, then 1990. The old
1920 default was an unverified assumption; the observed page and summary expose no
year when it is omitted, so the form checks an unset year rather than inventing one.

Options are scoped to buttons within the modal to exclude duplicate static text.
Offscreen options are revealed with bounded drags inside the list, then tapped once.
Native scroll-to-element failed on this custom list during inspection. Selection
checks read the observed `Month, May`, `Day, 15`, and `Year, 1990` tab labels.
Proceed must be enabled, close the Birthday page and return to the customer form.
The applied date is then read from its summary. The parser supports the observed
comma-separated summary, including an optional year; a configurable
`customer.birthday.summaryFormat` supports other full-date presentations.

Combinations 2 and 3 select Local Resident after Phone and before Birthday.
Both use the same button-specific Local Resident locator, excluding identically
named text descendants that can appear after selection. Month/day then selects
May 15 without a year; full birthday selects August 24 with year 1990 from the
configured fixtures.
`selectLocalResident()` dismisses the keyboard, scrolls the control into view,
waits for it to be enabled, and taps once only if it is unchecked. The observed
custom button does not expose checked state through native `isSelected()`, and
the app exposes only a native automation context. When native selected state is
false, a targeted visual check reads the central part of the radio icon at the
button's left edge, scaled from logical bounds to screenshot pixels. Checked and
unchecked saved device captures validated the contrast thresholds. Ambiguous
images fail instead of triggering an unverified tap. It then verifies checked
state before continuing. A disabled control or unsuccessful selection fails
without repeated taps. Combination 1 skips this step. The visual fallback assumes
the observed light-theme radio layout and requires validation after layout/theme changes.

Contact entry uses **Next/Return** actions scoped to the native keyboard between
first name, last name, email, and optional phone. All contact fields, including
standalone phone entry, use one `enterField` method: bring the field into view,
confirm it is visible, enabled and focused, clear and enter its value once, then
tap the available configured keyboard action. If the action advances focus,
entry continues in that field; if it dismisses the keyboard, the next field is
explicitly tapped and awaited until visible, enabled and focused before typing.
If the action leaves focus unchanged, the form hides the
keyboard and focuses the next field after the configured field wait. Inputs and
keyboard actions are not blindly repeated. The final field uses **Done/Hide
keyboard**, and saving remains an explicit **Save & Add to Cart** action.

If the keyboard is absent immediately after typing, contact entry taps the populated
field once to reopen it and waits up to the configured field timeout. If it appears,
entry taps Return. If it stays hidden (including when a text-selection menu appears),
entry taps the next field directly and confirms visible, enabled focus before typing.
Values are entered once; keyboard absence alone does not prevent field progression.

Configure action preference lists with `customer.keyboard.advanceActions=Return,Next`
and `customer.keyboard.finishActions=Done,Hide keyboard`. Return/Enter/Next are
rejected in the final-action list.

Live keyboard inspection on 2026-10-21 succeeded after earlier WDA Code 41
authorization failures. First name, last name and email each exposed Return and
Hide keyboard; Return dismissed the keyboard and left the creation form open.
The phone-only follow-up observed the same actions and Return behavior.

| Field | Current automation action | Live Return behavior |
| --- | --- | --- |
| First name | Next/Return, then confirm last-name focus | Dismisses keyboard |
| Last name | Next/Return, then confirm email focus | Dismisses keyboard |
| Email | Done/Hide keyboard in Combination 1; Next/Return when entering phone | Dismisses keyboard |
| Phone | Unset in Combination 1; Done/Hide keyboard when populated | Dismisses keyboard |

Clearing First Name can change its label to `First Name, This field is required`,
invalidating a previously located element. The creation locator accepts both
observed labels, and field entry reacquires the focused input after clearing it.
WDA can throw `NoSuchElementException` when no input is active; the focus check
treats that as unfocused, taps the field and waits for focus before typing.
Phone entry initially left no keyboard after typing;
explicitly tapping the populated phone field reopened it for the Return inspection.
The device-free tests simulate dismissal, focus advance and delayed focus; they
do not establish how the installed POS app handles Return.

Before initial field preparation and read-only verification, the form dismisses
the observed **Hide keyboard** control. It scrolls an existing offscreen field into
view before reading it. A missing
field still fails verification. For an untouched birthday, the captured UI exposes
only a **Birthday** button with no date value; verification checks that summary
without opening a picker or initializing a date. A populated summary is parsed
strictly; an unrecognized format fails instead of being treated as empty.

Navigation assumptions:

1. Home's Add Customer screen exposes New Customer.
2. Saving creates and attaches the customer to the cart.
3. All three combinations tap the matching cart customer and verify that its details
   screen opens with the observed Done button. It views details without reading
   Edit fields. After Done, it verifies the same customer remains in the cart,
   then taps the **top-right cart trash icon** (`Clear cart`). It waits for
   the customer row to disappear and `Screen.Cart.AddCustomerRow` to become visible.
   Contact fields, phone and birthday expectations are checked before saving:
   Combination 1 leaves phone and birthday unset; Combination 2 populates phone
   and May 15 while leaving year unspecified; Combination 3 populates
   phone and August 24, 1990. Configuration can override these defaults.
4. Failure cleanup closes the creation form or taps Done on details, then removes
   the matching customer using the same cart trash control.

`customer.ui.details.done` now uses the action-bar ID and Done label observed in
captured device XML. `customer.ui.cart.delete` uses the observed `Screen.Cart.AddCartButton` ID and
`Clear cart` label for the top-right trash icon. This clears the whole cart, so
`HomePage.deleteCustomerFromCart` requires the expected customer and rejects a
cart containing product rows before tapping it. The saved customer record remains
in the store. The test then verifies that the cart customer row disappears and
Add Customer returns.

Set `customer.ui.*` in the selected configuration file, as JVM properties, or through
`POS_*` environment variables. Supported locator syntax is `accessibility=...`,
`predicate=...`, `classChain=...`, or `xpath=...`. Use selectors that identify one
control on the active screen. The birthday helper targets the captured staged
button lists inside `Screen.UIExtensionModal`, with full English month names.
Other picker layouts require their own page actions and verified mappings.

### Reusable components and data

| Component | Purpose |
| --- | --- |
| `BaseTest` | Existing driver lifecycle, serial policy, failure evidence and app recovery |
| `AssociateLoginPage.ensureSignedIn` | Accept Home or PIN as the starting screen; also used by `SanitySuite` |
| `Pages` | Lazy page objects scoped to the invocation |
| `AddCustomerPage.openCreateCustomer` | Customer-search to creation-form navigation |
| `CustomerFormPage` | Shared actions with distinct CREATE/EDIT contact-field mappings, optional phone, birthday selection, save/cancel, read values |
| `CustomerPage` | Independent field-interaction and screen-transition waits for customer pages |
| `CustomerDetailsPage` | Open saved customer editing and detach from cart |
| `CustomerValues` | Normalize month names/numbers and phone punctuation for assertions |
| `ConfiguredLocators` | Resource-based locators with existing `ConfigManager` override precedence |
| `PropertiesResource` | Shared classpath property loading used by customer data and existing `SaleData` |
| `CustomerData` | Validate each scenario before UI actions; keep selected and expected year separate |

Defaults live in `src/test/resources/testdata/add-customer.properties`.
`customer.emailTemplate` must contain `{unique}`. Optional `{scenarioCode}` expands
to `c1`, `c2`, or `c3`; existing `{scenario}` templates still expand to `required`,
`monthDay`, or `fullBirthday`. Emails retain a compact base-36 timestamp plus
six random characters (currently 28 characters including the domain).

All combinations use `SK1 Automation`, `SK2 Automation`, and so on. One shared
number is reserved when `CustomerData.load` generates a record. The local counter
is persisted in `.customer-data/sequence` (ignored by Git and preserved by Maven
clean). File locking prevents two local Maven processes using the same file from
reserving the same number. Configure `customer.sequenceFile` to select another
shared path. Separate machines with separate files have separate counters.
Failed/abandoned executions can leave gaps because numbers are reserved before
UI creation; they are not reused.

Combinations 2 and 3 also use this counter for distinct ten-digit phone numbers.
The default `202{phoneSequence}` expands to `202` plus `2000000 + sequence`.
Generation fails after sequence 7,999,999 rather than wrapping and reusing numbers.
Keep the counter file across runs; independent counters need different phone
prefixes to avoid overlap. Combination 1 leaves the phone empty.

First-name templates support `{sequence}` and `{unique}`; a plain first-name
value is treated as a prefix with the number appended. Last names are literal
unless a placeholder is supplied, so `Automation` remains fixed. Existing
`{unique}` name overrides remain supported.
Example overrides:

```properties
customer.emailTemplate={scenarioCode}{unique}@example.com
customer.sequenceFile=.customer-data/sequence
customer.required.firstName=SK{sequence}
customer.required.lastName=Automation
customer.monthDay.phone=202{phoneSequence}
customer.fullBirthday.year=1990
```

All settings follow JVM property > `POS_*` environment variable > selected config
file > resource default. Example: `customer.fullBirthday.year` maps to
`POS_CUSTOMER_FULL_BIRTHDAY_YEAR`. Use a test store. Phone templates must contain
`{phoneSequence}` so fixed overrides cannot accidentally reuse a phone number.

Customer field interactions use `wait.customer.field.seconds=5`; navigation,
save completion and customer attachment use `wait.customer.screen.seconds=15`.
Both remain configurable without changing the global `wait.element.seconds`.
These defaults reflect observed successful field lookups (normally under a
second); they do not cap native click/type commands that are already executing.
Keyboard and cleanup visibility checks remain immediate observations. Page methods
wait for their destination marker, so the suite does not repeat readiness waits.

Creation contact/action mappings use `customer.ui.createForm.*`; native editing
uses `customer.ui.editForm.*`. Migrate any prior `customer.ui.firstName`, `lastName`,
`email`, `phone`, `save` and `cancel` overrides to the corresponding form prefix.
All three methods share the wait policy and the direct-details/Done/cart trash
flow above. The suite verifies field values before saving and customer attachment
after saving and after Done.

### Execution

```sh
# Device-free checks (including customer data and native picker command checks).
mvn test -Dreport.email.enabled=false -Dallure.results.directory=target/unit-allure-results

# All three customer combinations on the configured device.
mvn verify -Dit.test=CustomerSuite -Dreport.email.enabled=false

# One combination.
mvn verify '-Dit.test=CustomerSuite#addCustomerWithMonthAndDay' -Dreport.email.enabled=false

# Feature or scenario group.
mvn verify -Dgroups=add-customer -Dreport.email.enabled=false
mvn verify -Dgroups=customer-birthday-full -Dreport.email.enabled=false

# Existing sales module only.
mvn verify -Dit.test=SanitySuite -Dreport.email.enabled=false
```

Groups shared by all customer methods: `customers`, `add-customer`. Scenario groups:
`customer-required`, `customer-birthday-month-day`, `customer-birthday-full`.
Failsafe discovers `*Suite.java`; Surefire excludes the lifecycle-only `BaseTest`
from device-free checks. A plain `mvn verify` selects both device modules.

Allure uses Epic **Shopify POS**, Feature **Customers**, Story **Add new customer**,
with steps for entry, defaults, save, details, Done and cart removal.
Existing listeners capture failure evidence and generate the run report.
