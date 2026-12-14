# Pokreće PostgreSQL, backend (java -jar) i frontend (vite preview) kao skrivene procese (.\salon.cmd pokreni).
# Pokrenute procese zapisuje u processes.json da ih Stop-Local.ps1 može zaustaviti; izlaz ide u mapu logs.
# Tajne predaje backendu kao varijable procesa i odmah ih briše iz ove sesije. Praznu bazu puni demo podacima.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
if (!(Test-Path -LiteralPath $script:SettingsFile)) {
    & (Join-Path $PSScriptRoot 'Setup-Local.ps1')
}
Initialize-LocalTools
$settings = Get-LocalSettings
Start-LocalPostgres
$script:Records = @(Read-LocalProcesses | Where-Object { Get-ManagedProcess $_ })

function Start-Component([string] $Name, [string] $Executable, [string[]] $Arguments,
                         [string] $WorkingDirectory, [int] $Port) {
    $record = $script:Records | Where-Object Name -EQ $Name
    if ($record) { return }
    $listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue
    if ($listener) { throw "Port $Port vec koristi drugi proces. Zaustavite ga ili promijenite port u postavkama." }
    $process = Start-Process -FilePath $Executable -ArgumentList $Arguments -WorkingDirectory $WorkingDirectory -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $script:LogRoot ($Name + '.log')) -RedirectStandardError (Join-Path $script:LogRoot ($Name + '.err'))
    $script:Records += [pscustomobject]@{
        Name = $Name
        Id = $process.Id
        StartedAt = $process.StartTime.ToUniversalTime().Ticks.ToString()
    }
    ConvertTo-Json -InputObject @($script:Records) | Set-Content -Encoding UTF8 -LiteralPath $script:StateFile
}

$jar = Join-Path $script:ProjectRoot 'backend/target/salon-booking-0.1.0-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar) -or !(Test-Path (Join-Path $script:ProjectRoot 'frontend/dist/index.html')) -or
    !(Test-Path (Join-Path $script:ProjectRoot 'frontend/node_modules/vite/bin/vite.js'))) {
    throw 'Nedostaju izgradene datoteke. Pokrenite scripts/Setup-Local.ps1.'
}
Set-BackendEnvironment
try {
    Start-Component -Name backend -Executable $script:Java -Arguments @('-jar', 'backend/target/salon-booking-0.1.0-SNAPSHOT.jar') -WorkingDirectory $script:ProjectRoot -Port $settings.BackendPort
} finally {
    $env:DB_PASSWORD = $null
    $env:SALON_ADMIN_PASSWORD = $null
    $env:SALON_EDITOR_PASSWORD = $null
    $env:SALON_USER_PASSWORD = $null
    $env:GOOGLE_CALENDAR_CLIENT_SECRET = $null
    $env:GOOGLE_CALENDAR_REFRESH_TOKEN = $null
}
Wait-LocalHttp ('http://127.0.0.1:' + $settings.BackendPort + '/api/services')

$count = Invoke-LocalSql -Arguments @('-Atc', 'SELECT (SELECT count(*) FROM services) + (SELECT count(*) FROM employees)')
if ($count -eq '0') {
    Invoke-LocalSql -Arguments @('-f', (Join-Path $script:ProjectRoot 'docs/demo_seed.sql')) | Out-Null
}
$env:SALON_API_TARGET = 'http://127.0.0.1:' + $settings.BackendPort
Start-Component -Name frontend -Executable $script:Node -Arguments @('node_modules/vite/bin/vite.js', 'preview', '--host', 'localhost', '--port', [string]$settings.FrontendPort) -WorkingDirectory (Join-Path $script:ProjectRoot 'frontend') -Port $settings.FrontendPort
$url = 'http://localhost:' + $settings.FrontendPort
Wait-LocalHttp ($url + '/api/services')
Write-Host "Stranica radi na $url"
Write-Host "Prijava administratora: $($settings.AdminEmail)"
Write-Host 'Demo racuni (admin, urednik, korisnik) i lozinke: .\salon.cmd prijava'
