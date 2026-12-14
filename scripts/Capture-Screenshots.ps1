# Ponovno snima zaslone u docs/screenshots skriptom frontend/scripts/screenshots.mjs (Playwright, Chromium).
# Aplikacija mora biti pokrenuta. Demo računi predaju se skripti kao varijable okoline, a lozinke se zatim brišu.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
$settings = Get-LocalSettings
Wait-LocalHttp ('http://localhost:' + $settings.FrontendPort + '/api/services')
Set-BackendEnvironment
$env:SALON_URL = 'http://localhost:' + $settings.FrontendPort
Push-Location (Join-Path $script:ProjectRoot 'frontend')
try {
    & $script:Node scripts/screenshots.mjs
    if ($LASTEXITCODE -ne 0) { throw 'Snimanje zaslona nije uspjelo.' }
} finally {
    Pop-Location
    foreach ($name in @('DB_PASSWORD', 'SALON_ADMIN_PASSWORD', 'SALON_EDITOR_PASSWORD', 'SALON_USER_PASSWORD',
                        'GOOGLE_CALENDAR_CLIENT_SECRET', 'GOOGLE_CALENDAR_REFRESH_TOKEN')) {
        Remove-Item -LiteralPath "env:$name" -ErrorAction SilentlyContinue
    }
}
