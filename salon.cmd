@echo off
setlocal
set "SALON_SHELL=%LOCALAPPDATA%\SalonRezervacije\tools\powershell\pwsh.exe"
if not exist "%SALON_SHELL%" (
    echo Pokrenite scripts\Setup-Local.ps1 u PowerShellu 7 za prvu instalaciju.
    exit /b 1
)
set "SALON_ACTION=%~1"
set "SALON_SCRIPT="
set "SALON_ARGUMENT="
if "%SALON_ACTION%"=="" set "SALON_ACTION=sve"
if /I "%SALON_ACTION%"=="sve" set "SALON_SCRIPT=Start-All.ps1"
if /I "%SALON_ACTION%"=="pokreni" set "SALON_SCRIPT=Start-Local.ps1"
if /I "%SALON_ACTION%"=="zaustavi" set "SALON_SCRIPT=Stop-Local.ps1"
if /I "%SALON_ACTION%"=="pripremi" set "SALON_SCRIPT=Setup-Local.ps1"
if /I "%SALON_ACTION%"=="provjeri" set "SALON_SCRIPT=Test-Reservations.ps1"
if /I "%SALON_ACTION%"=="testovi" set "SALON_SCRIPT=Test-Backend.ps1"
if /I "%SALON_ACTION%"=="baza" set "SALON_SCRIPT=Connect-Database.ps1"
if /I "%SALON_ACTION%"=="prijava" set "SALON_SCRIPT=Show-LocalAccess.ps1"
if /I "%SALON_ACTION%"=="prijava" set "SALON_ARGUMENT=-CopyPassword"
if /I "%SALON_ACTION%"=="demo" set "SALON_SCRIPT=Import-DemoData.ps1"
if /I "%SALON_ACTION%"=="kalendar" set "SALON_SCRIPT=Set-GoogleCalendar.ps1"
if /I "%SALON_ACTION%"=="scenariji" set "SALON_SCRIPT=Test-Scenarios.ps1"
if /I "%SALON_ACTION%"=="pgadmin" set "SALON_SCRIPT=Open-PgAdmin.ps1"
if not defined SALON_SCRIPT (
    echo Naredbe: sve, pokreni, zaustavi, pripremi, provjeri, testovi, baza, pgadmin, prijava, demo, kalendar, scenariji
    exit /b 1
)
"%SALON_SHELL%" -NoLogo -NoProfile -File "%~dp0scripts\%SALON_SCRIPT%" %SALON_ARGUMENT%
set "SALON_EXIT=%errorlevel%"
if /I "%SALON_ACTION%"=="sve" pause
exit /b %SALON_EXIT%
