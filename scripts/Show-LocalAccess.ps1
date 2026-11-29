param([switch] $CopyPassword)
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
$settings = Get-LocalSettings
Write-Host ('Stranica: http://localhost:' + $settings.FrontendPort)
Write-Host ('Administrator: ' + $settings.AdminEmail)
Write-Host ('PostgreSQL: 127.0.0.1:' + $settings.DatabasePort + '/salon')
Write-Host ('Korisnik baze: ' + $settings.DatabaseUser)
if ($CopyPassword) {
    Set-Clipboard -Value (Get-PlainPassword $settings.AdminPassword)
    Write-Host 'Lozinka administratora je kopirana u medjuspremnik.'
}
