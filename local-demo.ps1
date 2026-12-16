param([switch]$Test)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (!(Test-Path .local/dbpw)) {
    # A source-only checkout uses the external Java and PostgreSQL setup in README.
    if (!$env:JAVA_HOME -or !$env:DB_PASSWORD -or !$env:DEMO_ADMIN -or !$env:DEMO_CUSTOMER) {
        throw 'Set JAVA_HOME and the fresh checkout variables in README, then run this script from the same terminal.'
    }
    if ($Test) {
        & .\mvnw.cmd test
    } else {
        & .\mvnw.cmd spring-boot:run
    }
    exit $LASTEXITCODE
}
$env:JAVA_HOME = (Get-Item '.local/jdk-17*').FullName
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:55439/postgres'
$env:DB_USER = 'obrs'
$env:DB_PASSWORD = Get-Content .local/dbpw
$env:DEMO_ADMIN = Get-Content .local/admin
$env:DEMO_CUSTOMER = Get-Content .local/customer
$env:PAYMENT_SECRET = Get-Content .local/key
$pg = "$PSScriptRoot/.local/node_modules/@embedded-postgres/windows-x64/native/bin/pg_ctl.exe"
& $pg status -D .local/data
if ($LASTEXITCODE -ne 0) {
    & $pg start -D .local/data -l "$PSScriptRoot/.local/postgres.log" -o "-p 55439 -h 127.0.0.1"
    if ($LASTEXITCODE -ne 0) { throw 'Database startup failed' }
}
if ($Test) {
    & .local/apache-maven-3.9.9/bin/mvn.cmd "-Dmaven.repo.local=$PSScriptRoot/.local/repo" -o test
    exit $LASTEXITCODE
}
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    Write-Host 'Port 8080 is already in use. Check http://127.0.0.1:8080/'
    return
}
& .local/apache-maven-3.9.9/bin/mvn.cmd "-Dmaven.repo.local=$PSScriptRoot/.local/repo" -o package -DskipTests
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
& "$env:JAVA_HOME/bin/java.exe" -jar target/obrs-1.0.jar
