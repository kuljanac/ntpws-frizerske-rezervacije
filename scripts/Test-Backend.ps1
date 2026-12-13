# Backend testovi (.\salon.cmd testovi): mvn test nad zasebnom bazom salon_test, bez demo računa i s
# isključenim Google Calendarom. Pokreće PostgreSQL ako ne radi; aplikacija ne mora biti pokrenuta.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
Start-LocalPostgres
Set-BackendEnvironment -Database salon_test
$env:SALON_ADMIN_EMAIL = ''
$env:SALON_ADMIN_PASSWORD = ''
$env:SALON_EDITOR_EMAIL = ''
$env:SALON_EDITOR_PASSWORD = ''
$env:SALON_USER_EMAIL = ''
$env:SALON_USER_PASSWORD = ''
$env:GOOGLE_CALENDAR_ENABLED = 'false'
try {
    & $script:Maven -B -ntp -f (Join-Path $script:ProjectRoot 'backend/pom.xml') test
    if ($LASTEXITCODE -ne 0) { throw 'Backend testovi nisu prosli.' }
} finally {
    $env:DB_PASSWORD = $null
}
