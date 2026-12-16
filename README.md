# OBRS · Online Book Reselling System

Spring MVC bookstore for new and pre-owned books. Local academic demonstration only. Use fictional details. No card fields, real transactions, external mail or carrier calls.

## VS Code on this Windows computer

Open the outer folder with pom.xml, .local and .vscode. Press Ctrl+Shift+B to run OBRS: Start, or use the integrated PowerShell terminal and run `.\local-demo.ps1`. If already running, open http://127.0.0.1:8080/ directly. Use Terminal > Run Task > OBRS: Test for the PostgreSQL suite. This is a Spring Boot project. Live Server cannot run the application.

The source ZIP excludes private local runtime files, credentials and database contents. On another machine use Fresh checkout below before using the VS Code tasks. The local password change affects only the existing demo database.

## Sell a used copy

Sign in as a customer, open Sell your book, add details and optionally upload a photo. ISBN-13 is optional. Leave it empty to receive a unique OB- code. Enter a valid ISBN to link an existing edition. Check My listings. In a second browser profile sign in as administrator and open Book submissions. Approve the copy or reject with a review note. A different customer can buy the approved copy through Books. The seller sees its current state without seeing buyer information. Read docs/reader-sales.md for the requirements and UML extension.

## This Windows workspace

Open http://127.0.0.1:8080/ while the app is running. The prepared local environment lives in ignored `.local`. The two randomly generated passwords are in separate local files. Read the matching file privately, without recording it in the demo.

|Role|Email|Password file|
|---|---|---|
|Customer|customer@obrs.test|.local/customer|
|Administrator|admin@obrs.test|.local/admin|

From the outer folder containing pom.xml, run in PowerShell after restarting Windows

```powershell
.\local-demo.ps1
```

This starts the isolated database if stopped and builds with the cached Java 17 and Maven runtime. Use `.\local-demo.ps1 -Test` to run the PostgreSQL suite. If port 8080 is busy, verify the process before launching another instance. Ctrl+C stops a foreground app. For the background instance, identify the listener with `Get-NetTCPConnection -LocalPort 8080 -State Listen`, verify the Java command line points to target/obrs-1.0.jar, then stop only that process. After stopping the app, stop this cluster using

```powershell
& .\.local\node_modules\@embedded-postgres\windows-x64\native\bin\pg_ctl.exe stop -D .local/data -m fast
```

The portable PostgreSQL server uses 127.0.0.1 port 55439, database postgres, local user obrs and an isolated data directory. This workspace was tested with Microsoft JDK 17.0.21.1, Maven 3.9.9, Spring Boot 3.5.7, Flyway 11.7.2, JDBC 42.7.8, PostgreSQL 19.0 and Bootstrap 5.3.3. Flyway warns that 19 exceeds its tested range. Use PostgreSQL 17 for a fresh setup.

## Fresh checkout

Install JDK 17, set JAVA_HOME and run from the directory containing pom.xml. Maven Wrapper downloads Maven on first use. If the wrapper cannot run, substitute installed Maven 3.9.9 (`mvn`) for `.\mvnw.cmd`. Docker is optional. The .env.example lists parameters for reference. Spring reads environment variables directly.

For native PostgreSQL, as a database administrator create a new database with a dedicated owner. Choose unused names if necessary. Do not point Flyway at an existing application database.

```sql
CREATE ROLE obrs LOGIN;
\password obrs
CREATE DATABASE obrs OWNER obrs;
```

The password command above runs in psql. In PowerShell set the same password when prompted. Use unique local passwords of at least eight characters for the seed accounts.

```powershell
$env:DB_URL='jdbc:postgresql://127.0.0.1:5432/obrs'
$env:DB_USER='obrs'
$env:DB_PASSWORD=[Net.NetworkCredential]::new('',(Read-Host 'Database password' -AsSecureString)).Password
$env:DEMO_ADMIN=[Net.NetworkCredential]::new('',(Read-Host 'Local admin password' -AsSecureString)).Password
$env:DEMO_CUSTOMER=[Net.NetworkCredential]::new('',(Read-Host 'Local customer password' -AsSecureString)).Password
$env:PAYMENT_SECRET=[guid]::NewGuid().ToString('N')
```

Alternatively skip the native SQL, set the same variables with new credentials and run

```powershell
docker compose up -d
$env:DB_URL='jdbc:postgresql://127.0.0.1:55432/obrs'
```

Wait for the database to accept connections. Run

```powershell
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests
& "$env:JAVA_HOME/bin/java.exe" -jar target/obrs-1.0.jar
```

Flyway applies src/main/resources/db/migration/V1__schema.sql , V2__used_book_submissions.sql V3__cash_on_delivery.sql and V4__optional_isbn.sql. Demo.java inserts local users only when their variables are present and leaves existing credentials intact. DEMO_CUSTOMER seeds 12 fictional titles and 24 variants only when books is empty. Both variables are required for the tests, which use a fresh test_UUID schema each run and retain it for inspection. The DB role needs permission to create schemas. Production data must never be used for this exercise.

## Walkthrough

1. Browse Books as a guest. Search for Atlas, compare used and new. Sign in as customer. Add an item and adjust quantity.
2. Enter a fictional address in Secure checkout, select billing and shipping, review fees and confirm. Cash on delivery is selected by default. Place order reserves the books. For online payment, select Online payment before placing the order and then press Pay. This is a demo wallet. The server verifies signed events. Failure, cancellation and timeout handling remain covered in tests.
3. In a separate browser session sign in as admin. Under Orders open a confirmed cash order or paid online order, start processing, enter carrier and a unique tracking reference, ship and mark delivered. For cash, confirm collection and delivery together. Sales include cash only after collection. Check customer tracking and Reports.
4. On a second paid order request cancellation before processing. Under admin Orders enter a unique simulated manual refund reference such as DEMO-REF-020. Check inventory and sales. No refund service is called.
5. Under Books maintain authors and categories, add a title with valid ISBN-13, save variants then set Inventory. Low stock means at most three available copies per active variant.
6. Use Forgot password and open the latest text file in the local outbox folder. The link expires after 20 minutes and works once. Reset revokes sessions. Keep outbox private.

## Design and limits

The six original controller/model pairs and the new ListingController and ListingModel live in src/main/java/obrs. Spring transactions wrap parameterized JDBC through Database. ShoppingCart owns its items. Customer and Administrator extend User. Record types represent form and business data, with SQL projections for view tables. Thymeleaf templates and local Bootstrap assets render server responses. Photos come from the supplied poster asset. Covers use original CSS.

Access enforces customer or administrator roles on application endpoints by default. Browser writes require CSRF proof. Sessions use opaque cookies, SHA-256 token hashes and eight-hour expiry. Passwords use salted BCrypt cost 11. The local gateway signs server-built events using HMAC-SHA256. The online Pay button exercises the adapter. Cash orders reject gateway events. POST /payments/events separately accepts JSON PaymentEvent plus X-Signature over its canonical payload. If PAYMENT_SECRET is absent a random key lasts for the process lifetime. Keep secrets, .local, target, outbox and environment files out of submissions.

Local HTTP uses loopback only. For a private TLS exercise set SPRING_PROFILES_ACTIVE=tls, TLS_KEY_STORE=file:C:/path/to/store.p12, TLS_PASSWORD and APP_ORIGIN=https://127.0.0.1:8080 with a matching certificate. The profile enables TLS 1.2/1.3. Secure cookies follow HTTPS. TLS was not exercised. Never expose the sandbox publicly.

For a privacy request, verify the requester against their account through the store administrator, export only that user's profile and orders, record the decision, revoke access, remove unused addresses and anonymize eligible profile data under the applicable retention policy. Refer retained order snapshots for authorized review. This is an operator procedure.

See docs/traceability.md, docs/manual-test-cases.md and docs/implementation-status.md for test scope, evidence, outstanding work and the video checklist.
