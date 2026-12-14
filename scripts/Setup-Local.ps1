# Priprema lokalne instalacije i ponovna izgradnja (.\salon.cmd pripremi; prvi put .\scripts\Setup-Local.ps1).
# Preuzima alate, pri prvom pokretanju generira lozinke i kreira PostgreSQL klaster, priprema baze salon
# i salon_test te gradi backend (Maven, bez testova) i frontend (npm ci, vite build).
# Pokrenuti prvi put i nakon promjene koda; Start-All.ps1 (.\salon.cmd) ga sam poziva kad je kod noviji od izgradnje.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
& (Join-Path $PSScriptRoot 'Install-LocalTools.ps1')
Initialize-LocalTools
New-Item -ItemType Directory -Force $script:LogRoot | Out-Null

if (!(Test-Path -LiteralPath $script:SettingsFile)) {
    if (Test-Path -LiteralPath (Join-Path $script:Cluster 'PG_VERSION')) {
        throw 'Postojeca baza nema odgovarajucu datoteku postavki.'
    }
    [pscustomobject]@{
        DatabasePort = 55433
        DatabaseUser = 'salon'
        DatabasePassword = New-LocalPassword
        OwnerUser = 'salon_owner'
        OwnerPassword = New-LocalPassword
        AdminEmail = 'admin@salon.local'
        AdminPassword = New-LocalPassword
        BackendPort = 8080
        FrontendPort = 5173
    } | Export-Clixml -LiteralPath $script:SettingsFile
}

$settings = Get-LocalSettings
if (!(Test-Path -LiteralPath (Join-Path $script:Cluster 'PG_VERSION'))) {
    $passwordFile = Join-Path $script:LocalRoot 'initdb-password'
    try {
        Get-PlainPassword $settings.OwnerPassword | Set-Content -Encoding ASCII -LiteralPath $passwordFile
        & (Join-Path $script:PgBin 'initdb.exe') -D $script:Cluster -U $settings.OwnerUser --auth=scram-sha-256 "--pwfile=$passwordFile" -E UTF8 --locale=C
        if ($LASTEXITCODE -ne 0) { throw 'Kreiranje PostgreSQL podataka nije uspjelo.' }
        Add-Content -Encoding ASCII -LiteralPath (Join-Path $script:Cluster 'postgresql.conf') -Value @(
            "listen_addresses = '127.0.0.1'"
            "port = $($settings.DatabasePort)"
            "timezone = 'Europe/Zagreb'"
        )
    } finally {
        if (Test-Path -LiteralPath $passwordFile) { Remove-Item -LiteralPath $passwordFile }
    }
}
Start-LocalPostgres
try {
    $env:SALON_DB_PASSWORD = Get-PlainPassword $settings.DatabasePassword
    Invoke-LocalSql -Database postgres -Owner -Arguments @('-f', (Join-Path $PSScriptRoot 'database/setup.sql'))
} finally {
    $env:SALON_DB_PASSWORD = $null
}
Set-BackendEnvironment
try {
    & $script:Maven -B -ntp -f (Join-Path $script:ProjectRoot 'backend/pom.xml') -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'Izrada backenda nije uspjela.' }
    Push-Location (Join-Path $script:ProjectRoot 'frontend')
    try {
        & $script:Npm ci --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'Instalacija frontend paketa nije uspjela.' }
        & $script:Npm run build
        if ($LASTEXITCODE -ne 0) { throw 'Izrada frontenda nije uspjela.' }
    } finally { Pop-Location }
} finally {
    $env:DB_PASSWORD = $null
    $env:SALON_ADMIN_PASSWORD = $null
    $env:SALON_EDITOR_PASSWORD = $null
    $env:SALON_USER_PASSWORD = $null
    $env:GOOGLE_CALENDAR_CLIENT_SECRET = $null
    $env:GOOGLE_CALENDAR_REFRESH_TOKEN = $null
}
Write-Host 'Baze salon i salon_test su pripremljene. Pokrenite scripts/Start-Local.ps1.'
