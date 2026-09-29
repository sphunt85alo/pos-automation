# iPad automation review and refactor

The repository uses Java, TestNG, Appium Java Client 9.2.2 and XCUITest. The refactor
keeps `SanitySuite.simpleSale` and its existing actions: sign in with the configured
associate PIN, search/add the same customer, assert the customer appears, add SKU
`W5604R014`, apply the configured quantity increment, dismiss the editor, check out,
select cash, select the exact-total preset, finish and wait for Home. It preserves
one driver session per suite, failure-only app recovery, and leaving the successful
app on Home after session closure. It does not introduce retries of sale/payment
operations or automatically rotate/reset the iPad.

The current scenario sets `sale.additionalQuantity=0`, so it leaves the initial
quantity unchanged. Quantity increments remain configurable.

## Findings, changes and compatibility

| Finding | Refactoring and reason | Possible effect on existing tests |
| --- | --- | --- |
| Scenario data mixed into test code | `SaleData` validates a dedicated `testdata/simple-sale.properties` resource. JVM/environment/file overrides support different environments. PIN remains in secret configuration. | Original SKU, customer and quantity increment remain defaults. Invalid data fails before UI actions; data has not been made random. |
| Mutable `pages` instance field in the suite | Each `simpleSale` invocation constructs its own lazy `Pages` aggregate. Driver/page references are final and null-checked. | Same pages and sequence; no shared page cache across invocations. |
| Local-file-only configuration with late null failures | `ConfigManager` resolves JVM property > `POS_*` environment > selected file > default. Files can be omitted for environment-only execution. Required settings and timeouts validate explicitly. | Existing keys still work. Blank values now fall back to defaults; malformed settings fail earlier. External configuration replaces, rather than merges with, the classpath file. |
| Setup overwrote the JVM-wide server URL | `AppiumServer` owns local service startup/shutdown; setup passes its URL directly into `DriverFactory`. External servers are selectable. | Local mode still starts a free-port server. `appium.server.url` is used only with `appium.server.managed=false`; no global URL is mutated. Local binding is explicitly loopback. |
| Session initialization could leak a created session/server | Driver creation, zero implicit timeout setup and cleanup are one operation. Failed timeout setup quits the candidate; startup failure closes the owned service. Quit clears references even on failure. Original causes and suppressed cleanup exceptions are retained. | Repeated initialization now fails instead of silently reusing a session. Successful suite behavior is unchanged. |
| Static driver was not parallel-safe | Preserve serial suite reuse with a single-suite lease, suite-scoped resource ownership, and rejection of XML parallelism, invocation thread pools and declared parallel data providers. Page objects stay per invocation. | Previously unsafe parallel runs now fail early. This is not in-process parallel support. Multiple devices require separate JVM/workspaces and independent resources. |
| WDA isolation settings were absent | Optional `wda.local.port`, `wda.mjpeg.port`, and `wda.derivedDataPath` capabilities; retain current signing defaults. | No changes when omitted. Separate device processes on one Mac must use unique WDA ports/build paths and UDIDs. |
| Duplicated dynamic predicates and native gesture calls | `IosLocators` centralizes predicate escaping; `IosGestures` centralizes taps/scrolling with bounds checks. Existing accessibility IDs and the quantity-row XPath fallback are retained. | Same native target strategy. Invalid/off-window targets now fail explicitly. No unverified accessibility IDs were invented. |
| Cart selection depended on globally matching titles or the last row | Restrict title centers to cart-row bounds, remember the last added SKU, fail when multiple cart rows match, permit the old coordinate fallback only for a single row. | The existing single-product flow is retained. Tests opening a different SKU or relying on ambiguous/multiple rows must supply a reliable cart-row locator. |
| Save/Done selection could click hidden/unrelated controls | Require a unique visible enabled control. Editor dismissal accepts a hidden control as well as a stale one. | Ambiguous Save/Done screens fail rather than guessing. Builds that hide rather than destroy the editor now work. |
| Shared waits lacked configuration and stale observation handling | Default element wait stays 10 seconds; recovery stays 15 seconds; payment-marker wait stays 2 seconds. Retry stale observations inside waits, not clicks/typing/payments. Inputs wait for enabled visibility. | May expose disabled controls that were previously typed into. No UI sleeps introduced; implicit wait remains zero. |
| iPad geometry assumptions spread among pages | `IpadCheckoutLayout` names the existing fractional Cash/total/Done/header targets; regression checks preserve their exact rounding and coordinates. | Targets are unchanged for the supported layout. This is not validation of all orientations, resolutions or multitasking layouts. |
| Evidence only handled failed test methods; attachment errors could escape | `TestListener` also observes configuration failures using the owning suite's driver. `FailureEvidence` independently attempts screenshot/source attachments and logs attachment errors without replacing the original failure. | More diagnostics when a session exists; startup failures before a session exists cannot have device screenshots. Evidence is captured before failure recovery for test methods. |
| Console prints and personal data in step labels | JDK logging gives component names, levels and timestamps; Allure retains business steps. Customer email is omitted from step/assertion labels; PIN is not logged. | Report wording changes. Screenshots, page source and original exception traces can still contain customer data. |
| Compiler source/target could accidentally use newer JDK APIs | Maven now uses `maven.compiler.release=24`. | Same Java 24 bytecode target; newer APIs cannot accidentally compile under a newer local JDK. Dependencies were not upgraded. |
| Generated IDE TestNG output appeared as untracked source | Ignore `/test-output/`. | Does not delete or change generated reports. |

Compatibility aliases `HomePage.enterAddCustomerTitle`, `HomePage.openProduct`, and
`BasePage.isElementPresent` are retained. `openAddCustomer` and `isVisible` state
their actual responsibilities. The suite setup/teardown method signatures remain
usable by TestNG; suite context is read from the current configuration result
because TestNG 7.10 does not natively inject `ITestContext` into suite hooks.

## Configuration

Copy `src/test/resources/config.properties.example` to the ignored
`config.properties` for local use, or select an external file with
`-Dconfig.file=/absolute/path/environment.properties` / `POS_CONFIG_FILE`.
Secrets should be supplied externally. Example mappings:

| Property | Environment variable |
| --- | --- |
| `associate` | `POS_ASSOCIATE` |
| `deviceName` | `POS_DEVICE_NAME` |
| `udid` | `POS_UDID` |
| `bundleId` | `POS_BUNDLE_ID` |
| `appium.server.managed` | `POS_APPIUM_SERVER_MANAGED` |
| `sale.customerEmail` | `POS_SALE_CUSTOMER_EMAIL` |
| `wda.derivedDataPath` | `POS_WDA_DERIVED_DATA_PATH` |

The existing Microsoft 365 credentials remain `M365_*`; see `REPORTING.md`.
This refactor does not enable email, publish Allure, or change report timing.
Generating a report after the full run and publishing its URL is separate work.

## Remaining app-specific limitations

- Cash, exact-total and the completion screen do not consistently expose usable
  accessibility identifiers in the existing implementation. Request stable IDs
  for these controls, the quantity value/increment/save controls, and a cart row
  keyed by product variant/SKU. Verify them against the real accessibility tree
  before replacing fallbacks.
- The quantity-row XPath and English-label fallbacks are still compatibility
  paths. Locale changes require device verification and preferably app IDs.
- The current flow assumes a newly added product starts at quantity one. It does
  not read/assert the resulting quantity or verify the sale in a backend. Those
  would be new assertions, not behavior-preserving cleanup.
- A vanished payment-options screen does not prove that an inaccessible cash
  preset is ready. The existing marker wait/coordinate completion retry remains;
  a reliable cash-screen readiness marker requires an app accessibility change.
- No blanket stale-element/action retries were added: repeating a quantity tap or
  cash action could modify a transaction twice.
- True in-process parallel execution needs session-per-test/thread ownership,
  isolated device allocation, Appium/WDA ports, report paths, and independent
  customer/cart state. A ThreadLocal driver alone would not fix suite lifecycle.
- Port/build-path options prepare independent device processes; use separate
  workspaces/results paths and keep one process per device. Portrait, Split View,
  Stage Manager and keyboard/layout changes have not been tested here.
- The full Allure directory still accumulates results across runs. Run isolation
  and automatic publish-before-email remain outside this refactor. Do not treat
  the existing configurable Allure URL as evidence that a run was published.

## Validation

Run the device-free regression checks from the module directory:

```sh
mvn -Dtest=RunReportTest,ConfigManagerTest,IosUtilitiesTest,SaleDataTest,FailureEvidenceTest,DriverFactoryTest,ExecutionPolicyTest \
  -Dreport.email.enabled=false \
  -Dallure.results.directory=target/unit-allure-results test
```

The checks cover configuration precedence/validation, existing sale defaults,
predicate escaping, exact fallback coordinates, WDA capabilities, partial-session
cleanup, duplicate initialization, quit failure cleanup, evidence error containment,
real TestNG suite-hook rejection before device startup, and the existing report
summary/attachment tests. Driver tests use an in-memory command executor; no Appium
server or iPad is contacted and no email is sent.

A real-device `SanitySuite` run is still needed to confirm app hierarchy, control
uniqueness and gesture behavior. This refactor has not run another cash sale.

## References

- Selenium explicit waits and why implicit/explicit waits should not be mixed:
  https://www.selenium.dev/documentation/en/webdriver/waits/
- Appium XCUITest parallel resource requirements:
  https://github.com/appium/appium-xcuitest-driver/blob/master/docs/guides/parallel-tests.md
