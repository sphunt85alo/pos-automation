# Test reports and Microsoft 365 email

Every completed TestNG invocation containing a test that extends `BaseTest` generates
`results/run-reports/<UTC-timestamp>-<unique-id>/report.html` and `delivery-status.txt`.
This works in IntelliJ and Maven. The report contains test totals, per-test outcomes,
durations, configured device/environment information, and configuration failures.
It uses the current TestNG results, never old XML files. The recipient is currently
`shashank.kondoor@vendor.aloyoga.com` and delivery is attempted for passing, failing,
and incomplete runs.

## Microsoft 365 setup

Ask the Microsoft 365 administrator to configure an Entra application for app-only
Microsoft Graph sending (`Mail.Send` application permission with admin consent),
with access restricted to the approved sender mailbox. Set these environment
variables in the terminal or IntelliJ run configuration:

- `M365_TENANT_ID`: your tenant ID
- `M365_CLIENT_ID`: the application's client ID
- `M365_CLIENT_SECRET`: its secret value, supplied securely
- `M365_SENDER`: the approved sender mailbox address

Do not put credentials in the repository. `report.email.from` is an optional
non-secret fallback for the sender. No sender or credentials have been supplied
by this implementation, so live delivery requires this setup.

References:
- https://learn.microsoft.com/en-us/graph/api/user-sendmail
- https://learn.microsoft.com/en-us/entra/identity-platform/v2-oauth2-client-creds-grant-flow

## Run

From this module directory, run `mvn verify` or run `SanitySuite` from IntelliJ.
The email has the HTML summary in its body and the same report as an attachment.
Use `-Dreport.email.enabled=false` to generate reports without sending mail.
Recipients can be changed with `report.email.to` in `config.properties`, or
`-Dreport.email.to=address@example.com,other@example.com`.

Available metadata settings: `report.environment`, `report.app.version`, and
`report.build`. Device fields come from the existing configuration. Configure
`report.allure.url` with an HTTPS URL only if a report is published there; this
implementation does not publish reports. The HTML summary is generated independently
of Allure and email does not wait for Maven's later Allure generation phase.

Maven's existing `post-integration-test` phase generates the full Allure report.
For IDE runs, use `mvn allure:report` afterward. Raw Allure results remain under
`results/allure-results`; that existing directory is shared across runs, so archive
or clear it before a new run if you want a report for only that execution. The
new HTML summaries are isolated per run and do not have this limitation.

## Delivery status and limitations

`ACCEPTED` means Graph returned HTTP 202, not proof of final mailbox delivery.
`DISABLED` means email was explicitly disabled. `REPORT/EMAIL ERROR` means reporting
or delivery failed; check environment variables, permissions, connectivity and
output-directory access. Email errors do not change the test status. Explicit
HTTP 429 throttling is retried at most twice with a maximum 30-second delay each.
Network errors and server errors are not retried automatically to avoid duplicate
messages after an ambiguous send result. Oversized reports are retained locally
and rejected for email rather than silently truncated.

Full exception messages, parameters, screenshots and page source are kept out of
the distributed summary; available evidence remains in Allure. The email includes
exception types. Allure artifacts may contain sensitive test data.

The callback runs once for each TestNG invocation that loads the listener, not
once per test method. Tests outside `BaseTest` must register `RunReportListener`
explicitly. Compilation failures, forced process termination and failures before
TestNG starts cannot trigger this callback. A CI always-run stage would be needed
to notify about those infrastructure failures. Appium tests are not run by the
reporting unit tests.

## Validation

`mvn -Dtest=RunReportTest test` checks escaping, Graph payload/attachment encoding,
isolated run reports and passing/failing/skipped/configuration-failure results.
It disables email and uses in-process test fixtures; it needs no device or mailbox.
