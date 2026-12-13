# Zadana naredba (.\salon.cmd ili dvoklik na salon.cmd). Ako je kod noviji od izgrađenog jar-a ili
# frontend/dist, zaustavlja aplikaciju i gradi je ponovno (Setup-Local.ps1). Zatim pokreće bazu, backend
# i frontend, otvara pgAdmin i stranicu u pregledniku te ispisuje demo račune.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')

function Get-NewestWrite([string[]] $Paths) {
    $files = foreach ($path in $Paths) {
        $full = Join-Path $script:ProjectRoot $path
        if (Test-Path -LiteralPath $full) { Get-ChildItem -LiteralPath $full -Recurse -File }
    }
    ($files | Sort-Object LastWriteTimeUtc -Descending | Select-Object -First 1).LastWriteTimeUtc
}

function Test-BuildCurrent {
    $jar = Join-Path $script:ProjectRoot 'backend/target/salon-booking-0.1.0-SNAPSHOT.jar'
    $page = Join-Path $script:ProjectRoot 'frontend/dist/index.html'
    if (!(Test-Path -LiteralPath $script:SettingsFile) -or !(Test-Path -LiteralPath $jar) -or !(Test-Path -LiteralPath $page) -or
        !(Test-Path -LiteralPath (Join-Path $script:ProjectRoot 'frontend/node_modules/vite/bin/vite.js'))) {
        return $false
    }
    $backend = Get-NewestWrite @('backend/src/main', 'backend/pom.xml')
    $frontend = Get-NewestWrite @('frontend/src', 'frontend/index.html', 'frontend/package.json', 'frontend/vite.config.js')
    return $backend -le (Get-Item -LiteralPath $jar).LastWriteTimeUtc -and $frontend -le (Get-Item -LiteralPath $page).LastWriteTimeUtc
}

if (Test-BuildCurrent) {
    Write-Host 'Izgradnja je aktualna.'
} else {
    Write-Host 'Kod je promijenjen ili jos nije izgradjen: zaustavljam aplikaciju i gradim je ponovno (1-2 minute).'
    & (Join-Path $PSScriptRoot 'Stop-Local.ps1')
    & (Join-Path $PSScriptRoot 'Setup-Local.ps1')
}
& (Join-Path $PSScriptRoot 'Start-Local.ps1')
& (Join-Path $PSScriptRoot 'Open-PgAdmin.ps1')

$settings = Get-LocalSettings
Start-Process ('http://localhost:' + $settings.FrontendPort)
Write-Host ''
& (Join-Path $PSScriptRoot 'Show-LocalAccess.ps1')
Write-Host ''
Write-Host 'Sve radi. Zaustavljanje: .\salon.cmd zaustavi'
