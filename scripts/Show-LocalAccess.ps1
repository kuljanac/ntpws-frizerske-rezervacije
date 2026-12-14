# Ispisuje adresu stranice, pristup bazi i lokalne demo račune s lozinkama (.\salon.cmd prijava).
# Uz -CopyPassword kopira i lozinku administratora u međuspremnik. Lozinke se čitaju iz settings.clixml.
param([switch] $CopyPassword)
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
$settings = Get-LocalSettings
Write-Host ('Stranica: http://localhost:' + $settings.FrontendPort)
Write-Host ('PostgreSQL: 127.0.0.1:' + $settings.DatabasePort + '/salon')
Write-Host ('Korisnik baze: ' + $settings.DatabaseUser)
Write-Host ('Lozinka baze: ' + (Get-PlainPassword $settings.DatabasePassword))
Write-Host ''
Write-Host 'Lokalni demo racuni (lozinke su generirane na ovom racunalu i nisu u repozitoriju):'
foreach ($account in @(
        @('Administrator', $settings.AdminEmail, $settings.AdminPassword),
        @('Urednik', $settings.EditorEmail, $settings.EditorPassword),
        @('Registrirani korisnik', $settings.UserEmail, $settings.UserPassword))) {
    Write-Host ('  {0,-22} {1,-24} {2}' -f $account[0], $account[1], (Get-PlainPassword $account[2]))
}
if ($CopyPassword) {
    Set-Clipboard -Value (Get-PlainPassword $settings.AdminPassword)
    Write-Host ''
    Write-Host 'Lozinka administratora je kopirana u medjuspremnik.'
}
