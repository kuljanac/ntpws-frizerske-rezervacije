# Unos Google OAuth podataka za kalendar salona (.\salon.cmd kalendar): ID kalendara, Client ID, Client
# secret i refresh token; tajni podaci unose se skriveno. Uz -Disable briše te podatke i isključuje integraciju.
# Promjena vrijedi nakon ponovnog pokretanja: .\salon.cmd zaustavi pa .\salon.cmd pokreni.
param(
    [string] $CalendarId,
    [string] $ClientId,
    [securestring] $ClientSecret,
    [securestring] $RefreshToken,
    [switch] $Disable
)
# Google OAuth podaci spremaju se u settings.clixml izvan repozitorija.
# Tajna i refresh token sifrirani su Windows DPAPI mehanizmom za trenutnog korisnika.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
$settings = Get-LocalSettings
foreach ($name in @('GoogleCalendarId', 'GoogleClientId', 'GoogleClientSecret', 'GoogleRefreshToken')) {
    $settings.PSObject.Properties.Remove($name)
}
if (!$Disable) {
    if (!$CalendarId) { $CalendarId = Read-Host 'ID Google kalendara (npr. adresa@gmail.com)' }
    if (!$ClientId) { $ClientId = Read-Host 'OAuth Client ID' }
    if (!$ClientSecret) { $ClientSecret = Read-Host 'OAuth Client secret' -AsSecureString }
    if (!$RefreshToken) { $RefreshToken = Read-Host 'OAuth refresh token' -AsSecureString }
    if ([string]::IsNullOrWhiteSpace($CalendarId) -or [string]::IsNullOrWhiteSpace($ClientId) -or
        $ClientSecret.Length -eq 0 -or $RefreshToken.Length -eq 0) {
        throw 'Potrebni su ID kalendara, Client ID, Client secret i refresh token.'
    }
    $settings | Add-Member -NotePropertyName GoogleCalendarId -NotePropertyValue $CalendarId.Trim()
    $settings | Add-Member -NotePropertyName GoogleClientId -NotePropertyValue $ClientId.Trim()
    $settings | Add-Member -NotePropertyName GoogleClientSecret -NotePropertyValue $ClientSecret
    $settings | Add-Member -NotePropertyName GoogleRefreshToken -NotePropertyValue $RefreshToken
}
$settings | Export-Clixml -LiteralPath $script:SettingsFile
if ($Disable) {
    Write-Host 'Google Calendar sinkronizacija je iskljucena.'
} else {
    Write-Host "Google Calendar je postavljen za kalendar $($settings.GoogleCalendarId)."
}
Write-Host 'Promjena vrijedi nakon ponovnog pokretanja: .\salon.cmd zaustavi i zatim .\salon.cmd pokreni'
