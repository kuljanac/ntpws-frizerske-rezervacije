# Zajedničke putanje i funkcije koje ostale skripte uključuju naredbom ". Local-Environment.ps1".
# Ne pokreće se samostalno. Alati, baza, logovi i postavke nalaze se u %LOCALAPPDATA%\SalonRezervacije;
# lozinke i tajne su u settings.clixml, šifrirane Windows DPAPI-jem za trenutnog korisnika.
# Funkcije: provjera alata, čitanje postavki, pokretanje PostgreSQL-a, psql upiti, varijable okoline
# za backend, čekanje da poslužitelj odgovori i praćenje pokrenutih procesa (processes.json).
$ErrorActionPreference = 'Stop'
$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
$script:LocalRoot = Join-Path $env:LOCALAPPDATA 'SalonRezervacije'
$script:ToolsRoot = Join-Path $script:LocalRoot 'tools'
$script:SettingsFile = Join-Path $script:LocalRoot 'settings.clixml'
$script:Cluster = Join-Path $script:LocalRoot 'database'
$script:LogRoot = Join-Path $script:LocalRoot 'logs'
$script:StateFile = Join-Path $script:LocalRoot 'processes.json'

function Initialize-LocalTools {
    $script:PgBin = Join-Path $script:ToolsRoot 'pgsql/bin'
    $jdk = Get-ChildItem -Directory (Join-Path $script:ToolsRoot 'jdk-17*') -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin/javac.exe') } |
        Select-Object -First 1
    if (!$jdk) { throw 'Nedostaje Java 17. Pokrenite scripts/Install-LocalTools.ps1.' }
    $script:Java = Join-Path $jdk.FullName 'bin/java.exe'
    $script:Maven = Join-Path $script:ToolsRoot 'apache-maven-3.9.11/bin/mvn.cmd'
    $script:Node = Join-Path $script:ToolsRoot 'node-v24.22.3-win-x64/node.exe'
    $script:Npm = Join-Path $script:ToolsRoot 'node-v24.22.3-win-x64/npm.cmd'
    foreach ($file in @($script:Java, $script:Maven, $script:Node, $script:Npm,
                        (Join-Path $script:PgBin 'psql.exe'), (Join-Path $script:PgBin 'pg_ctl.exe'))) {
        if (!(Test-Path -LiteralPath $file)) {
            throw "Nedostaje $file. Pokrenite scripts/Install-LocalTools.ps1."
        }
    }
    $env:JAVA_HOME = $jdk.FullName
    $env:Path = (Split-Path $script:Java) + ';' + (Split-Path $script:Node) + ';' + $env:Path
}

function Get-LocalSettings {
    if (!(Test-Path -LiteralPath $script:SettingsFile)) {
        throw 'Postavke nisu pripremljene. Pokrenite scripts/Setup-Local.ps1.'
    }
    $settings = Import-Clixml -LiteralPath $script:SettingsFile
    # Starije instalacije imaju samo administratora; demo urednik i korisnik dodaju se jednom.
    if (-not $settings.PSObject.Properties['EditorEmail']) {
        $settings | Add-Member -NotePropertyName EditorEmail -NotePropertyValue 'urednik@salon.local'
        $settings | Add-Member -NotePropertyName EditorPassword -NotePropertyValue (New-LocalPassword)
        $settings | Add-Member -NotePropertyName UserEmail -NotePropertyValue 'korisnik@salon.local'
        $settings | Add-Member -NotePropertyName UserPassword -NotePropertyValue (New-LocalPassword)
        $settings | Export-Clixml -LiteralPath $script:SettingsFile
    }
    $settings
}

function Get-PlainPassword([securestring] $Password) {
    [System.Net.NetworkCredential]::new('', $Password).Password
}

function New-LocalPassword {
    $bytes = New-Object byte[] 32
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $random.GetBytes($bytes) } finally { $random.Dispose() }
    $text = [Convert]::ToBase64String($bytes)
    ConvertTo-SecureString -String $text -AsPlainText -Force
}

function Start-LocalPostgres {
    $ready = Join-Path $script:PgBin 'pg_isready.exe'
    $port = (Get-LocalSettings).DatabasePort
    & $ready -q -h 127.0.0.1 -p $port
    if ($LASTEXITCODE -eq 0) { return }
    $arguments = @('-D', ('"' + $script:Cluster + '"'), '-l',
        ('"' + (Join-Path $script:LogRoot 'postgresql.log') + '"'), '-w', 'start')
    $control = Start-Process -FilePath (Join-Path $script:PgBin 'pg_ctl.exe') -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $script:LogRoot 'postgresql-start.log') -RedirectStandardError (Join-Path $script:LogRoot 'postgresql-start.err')
    $control.WaitForExit()
    & $ready -q -h 127.0.0.1 -p $port
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL nije pokrenut. Provjerite logs/postgresql.log.' }
}

function Invoke-LocalSql {
    param(
        [string] $Database = 'salon',
        [string[]] $Arguments,
        [switch] $Owner
    )
    $settings = Get-LocalSettings
    $user = $settings.DatabaseUser
    $password = $settings.DatabasePassword
    if ($Owner) { $user = $settings.OwnerUser; $password = $settings.OwnerPassword }
    $previousPassword = $env:PGPASSWORD
    try {
        $env:PGPASSWORD = Get-PlainPassword $password
        & (Join-Path $script:PgBin 'psql.exe') -X -w -h 127.0.0.1 -p $settings.DatabasePort -U $user -d $Database -v ON_ERROR_STOP=1 @Arguments
        if ($LASTEXITCODE -ne 0) { throw "SQL provjera nije uspjela u bazi $Database." }
    } finally {
        $env:PGPASSWORD = $previousPassword
    }
}

function Set-BackendEnvironment([string] $Database = 'salon') {
    $settings = Get-LocalSettings
    $env:DB_URL = 'jdbc:postgresql://127.0.0.1:' + $settings.DatabasePort + '/' + $Database
    $env:DB_USERNAME = $settings.DatabaseUser
    $env:DB_PASSWORD = Get-PlainPassword $settings.DatabasePassword
    $env:SALON_ADMIN_EMAIL = $settings.AdminEmail
    $env:SALON_ADMIN_PASSWORD = Get-PlainPassword $settings.AdminPassword
    $env:SALON_EDITOR_EMAIL = $settings.EditorEmail
    $env:SALON_EDITOR_PASSWORD = Get-PlainPassword $settings.EditorPassword
    $env:SALON_USER_EMAIL = $settings.UserEmail
    $env:SALON_USER_PASSWORD = Get-PlainPassword $settings.UserPassword
    if ($settings.PSObject.Properties['GoogleRefreshToken']) {
        $env:GOOGLE_CALENDAR_ENABLED = 'true'
        $env:GOOGLE_CALENDAR_ID = $settings.GoogleCalendarId
        $env:GOOGLE_CALENDAR_CLIENT_ID = $settings.GoogleClientId
        $env:GOOGLE_CALENDAR_CLIENT_SECRET = Get-PlainPassword $settings.GoogleClientSecret
        $env:GOOGLE_CALENDAR_REFRESH_TOKEN = Get-PlainPassword $settings.GoogleRefreshToken
    } else {
        $env:GOOGLE_CALENDAR_ENABLED = 'false'
    }
    $env:SERVER_ADDRESS = '127.0.0.1'
    $env:SERVER_PORT = [string]$settings.BackendPort
    $env:SALON_FRONTEND_ORIGIN = 'http://localhost:' + $settings.FrontendPort
}

function Wait-LocalHttp([string] $Url) {
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        try {
            if ((Invoke-WebRequest -UseBasicParsing -Uri $Url -TimeoutSec 2).StatusCode -eq 200) { return }
        } catch { }
        Start-Sleep -Milliseconds 500
    }
    throw "Posluzitelj nije odgovorio na $Url. Provjerite zapise u $script:LogRoot."
}

function Read-LocalProcesses {
    if (Test-Path -LiteralPath $script:StateFile) {
        @(Get-Content -Raw -LiteralPath $script:StateFile | ConvertFrom-Json)
    }
}

function Get-ManagedProcess($Record) {
    $process = Get-Process -Id $Record.Id -ErrorAction SilentlyContinue
    if ($process -and $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $Record.StartedAt) {
        return $process
    }
}
