# Implementation status · 16 December 2026

All six modules implemented. The payment refactor passed 3 strategy tests and 13 integration tests in evidence/bonus-tests.txt. The final Java 17 Maven package completed with thirteen PostgreSQL integration tests passed, none failed or skipped. See ../evidence/tests.txt and the test method mapping in traceability.md. The tests include database constraints, session revocation, CSRF rejection, foreign records, simultaneous last-copy checkout, stale quotes, checkout replay, authenticated HTTP callbacks, payment replay and conflict, stock release, refunds, fulfillment and reports.

## Final demonstration

The captioned browser recording uses an isolated schema. See evidence/demo.txt and submission/video-chapters.txt. It verifies EGP 210 collected on delivery and exclusion of an EGP 130 refunded order. The team must complete the human execution records in OBRS-Tests.docx.

## Cash on delivery

V3 enables confirmed cash orders. The store holds stock until the administrator records cash collection and delivery together. The original online sandbox screen is superseded by the single Pay action. Previous evidence describing timeout controls refers to the earlier build. cashCancellation and cashCollectedAtDelivery test cancellation, stock, reporting, role and repeat submission protection.

## Reader sales update

Implemented the additional consignment flow in docs/reader-sales.md. V2 migrated the existing demo database. Guest Add to cart now preserves the choice for ten minutes, with a checkbox on sign-in. Verified the changed local administrator password, the VS Code start command against the running server and a separate Edge sale from photo upload through sold status. Original screenshots predate the navigation addition.

## Browser checks

Automated Edge sessions exercised the local website. Evidence is relative to ../evidence.

|File|Observed result|
|---|---|
|purchase.txt|Customer bought Letters at Dusk. Timeout stayed pending, success paid, admin processed, shipped, edited tracking and delivered. Customer saw tracking. Sales EGP 130 including EGP 30 shipping.|
|management.txt|Search and pagination, registration, profile edit, cart changes, local password reset, admin book and inventory saves, suspension/reactivation and empty report exercised.|
|refund.txt|Packaged app purchase at 360 px, paid cancellation request and admin refund authorization. The cancelled EGP 140 order did not increase reported revenue.|
|responsive.txt|Final packaged site rendered the four screenshot pages at both widths. Six admin screens returned 200 with no page overflow at 360 px.|
|home, catalog, checkout and admin PNG files|Actual Edge captures with suffixes -1366 and -360. These show the demo database at capture time.|

Initial checks found a proxied Spring bean field access error, a template expression error and horizontal scrolling inside mobile admin tables. Moved queries into model methods, corrected the list expression and stacked mobile table cells. Rechecks passed. Installed Chrome exited during automated startup, so Edge was used. The portable PostgreSQL 19 server exceeded Flyway's tested version range. The migration succeeded. The normal Maven build used the downloaded Maven distribution. The wrapper, native setup, Compose and TLS profile were supplied without separate execution.

## Decisions and remaining work

- Reports use inclusive UTC settlement dates. Low stock means at most three sellable copies. Sandbox payment uncertainty keeps reservations until verified resolution. The single supported sandbox method is a test wallet. No real payment, carrier, refund or external email integration.
- The six modules share a Java package. Typed records and SQL projections replace some UML DTOs. Controller paths use Spring path variables. Address changes have their own endpoint. Spring transaction annotations provide transaction boundaries. Shipment creation and dispatch happen together. Demo.java supplies the environment-gated seed.
- The merged 94-page SRS v3.1, 59 original diagrams and 16 extension diagrams with editable sources, 11-page test register and automated Edge video are in submission/. The student reports manual use. The print forms leave outcomes and evidence blank. The bonus appendix covers two UML diagrams, five patterns and responsive screenshots. Jira reconciliation and GitHub usage remain unverified. No external Jira or GitHub changes. Proposed OBRS-24 correction is Java 17 / Spring Boot / Spring MVC / Thymeleaf.
- NFR-02, 04, 07 and 11 have implementation and partial verification. No measured coverage percentage. NFR-03 and 08 have responsive browser evidence only. NFR-10 has access controls and an operator procedure. NFR-01, 05, 06 and 09 require performance, hosting, scaling and restore exercises. Cross-browser, TLS, accessibility and production readiness remain unverified.



