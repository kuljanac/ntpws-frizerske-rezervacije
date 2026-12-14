@echo off
rem Atelje: lokalno pokretanje na Windowsu. Dvoklik ili .\salon.cmd naredba (bez naredbe vrijedi sve).
rem Ova datoteka namjerno nema hrvatskih dijakritickih znakova: cmd.exe uz UTF-8 kodnu stranicu
rem pogresno cita retke s visebajtnim znakovima i izvodi dijelove komentara kao naredbe.
rem Svaka naredba pokrece jednu skriptu iz mape scripts pomocu PowerShella 7 iz lokalnih alata:
rem   sve        Start-All.ps1          izgradnja po potrebi, pokretanje svega, preglednik, pgAdmin i racuni
rem   pokreni    Start-Local.ps1        pokretanje baze, backenda i frontenda
rem   zaustavi   Stop-Local.ps1         zaustavljanje frontenda, backenda i baze
rem   pripremi   Setup-Local.ps1        priprema alata i baza te ponovna izgradnja nakon promjene koda
rem   provjeri   Test-Reservations.ps1  provjera rezervacija nad pokrenutom aplikacijom
rem   testovi    Test-Backend.ps1       backend testovi na bazi salon_test
rem   baza       Connect-Database.ps1   psql konzola baze salon
rem   pgadmin    Open-PgAdmin.ps1       pgAdmin sa serverom baze salon
rem   prijava    Show-LocalAccess.ps1   demo racuni i lozinke; lozinka administratora ide u medjuspremnik
rem   demo       Import-DemoData.ps1    ponovno ucitavanje demo podataka
rem   kalendar   Set-GoogleCalendar.ps1 unos Google OAuth podataka
rem   scenariji  Test-Scenarios.ps1     obavezni testni scenariji nad pokrenutom aplikacijom
rem Nakon naredbe sve prozor ceka pritisak tipke (pause), da se ispis moze procitati.
rem Izlazni kod je izlazni kod pokrenute skripte; nepoznata naredba ispisuje popis naredbi i vraca 1.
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
