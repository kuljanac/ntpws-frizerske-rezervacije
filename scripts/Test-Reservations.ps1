# Provjera rezervacija nad pokrenutom aplikacijom i stvarnom bazom salon (.\salon.cmd provjeri): rezervacija,
# odbijanje istog termina (409), promjena termina, otkazivanje i istekla poveznica (410), uz provjeru u bazi.
# Aplikacija mora biti pokrenuta. Probni zapisi ostaju u bazi kao otkazani.
. (Join-Path $PSScriptRoot 'Local-Environment.ps1')
Initialize-LocalTools
$settings = Get-LocalSettings
$apiBase = 'http://localhost:' + $settings.FrontendPort + '/api'
Wait-LocalHttp ($apiBase + '/services')

function Assert-Reservation([bool] $Condition, [string] $Message) {
    if (!$Condition) { throw $Message }
}

function Send-BookingRequest([string] $Path, $Body) {
    $json = $Body | ConvertTo-Json -Depth 5 -Compress
    Invoke-RestMethod -Uri ($apiBase + $Path) -Method Post -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($json))
}

function Expect-BookingStatus([int] $Status, [string] $Path, $Body) {
    try {
        Send-BookingRequest $Path $Body | Out-Null
    } catch {
        if ($null -eq $_.Exception.Response -or [int]$_.Exception.Response.StatusCode -ne $Status) { throw }
        return
    }
    throw "Ocekivan je HTTP $Status na $Path."
}

$services = Invoke-RestMethod ($apiBase + '/services')
Assert-Reservation ($services.Count -gt 0) 'Nema aktivnih usluga.'
$service = $services[0]
$employees = Invoke-RestMethod ($apiBase + '/employees?serviceId=' + $service.id)
Assert-Reservation ($employees.Count -gt 0) 'Nema frizera za uslugu.'
$employee = $employees[0]
$zone = [TimeZoneInfo]::FindSystemTimeZoneById('Central European Standard Time')
$today = [TimeZoneInfo]::ConvertTimeFromUtc([DateTime]::UtcNow, $zone).Date
$slots = @()
for ($days = 1; $days -le 7; $days++) {
    $date = $today.AddDays($days).ToString('yyyy-MM-dd')
    $slots = Invoke-RestMethod ($apiBase + '/availability?employeeId=' + $employee.id + '&serviceId=' + $service.id + '&date=' + $date)
    if ($slots.Count -gt 1) { break }
}
Assert-Reservation ($slots.Count -gt 1) 'Potrebna su najmanje dva slobodna termina u sljedecih sedam dana.'
$request = @{
    employeeId = $employee.id
    serviceId = $service.id
    startsAt = ([DateTimeOffset]$slots[0].startsAt).ToString('o')
    customerName = 'Provjera rezervacije'
    customerEmail = 'provjera@example.test'
}
$booking = $null
$expiryBooking = $null
try {
    $booking = Send-BookingRequest '/bookings' $request
    Assert-Reservation ($booking.status -eq 'CONFIRMED') 'Rezervacija nije potvrdjena.'
    $saved = Invoke-LocalSql -Arguments @('-Atc', "SELECT status FROM appointments WHERE id = $($booking.id)")
    Assert-Reservation ($saved -eq 'CONFIRMED') 'Rezervacija nije spremljena u PostgreSQL.'
    Write-Host "PROLAZ - upis rezervacije #$($booking.id) i provjera u bazi."

    Expect-BookingStatus 409 '/bookings' $request
    Write-Host 'PROLAZ - isti termin odbijen je s HTTP 409.'

    $token = @{ token = $booking.manageToken }
    $manage = Send-BookingRequest '/bookings/manage' $token
    $available = Send-BookingRequest '/bookings/manage/availability' @{ token = $booking.manageToken; date = $date }
    $next = $available | Where-Object { [DateTimeOffset]$_.startsAt -ne [DateTimeOffset]$manage.startsAt } | Select-Object -First 1
    Assert-Reservation ($null -ne $next) 'Nije pronadjen drugi slobodan termin.'
    $moved = Send-BookingRequest '/bookings/manage/reschedule' @{ token = $booking.manageToken; startsAt = ([DateTimeOffset]$next.startsAt).ToString('o') }
    $movedStart = ([DateTimeOffset]$moved.startsAt).ToUniversalTime().ToString('o')
    $persisted = Invoke-LocalSql -Arguments @('-Atc', "SELECT starts_at = '$movedStart'::timestamptz FROM appointments WHERE id = $($booking.id)")
    Assert-Reservation ($persisted -eq 't') 'Promjena termina nije spremljena u bazi.'
    Write-Host 'PROLAZ - termin je promijenjen i novi pocetak provjeren je u bazi.'

    Send-BookingRequest '/bookings/manage/cancel' $token | Out-Null
    $cancelled = Invoke-LocalSql -Arguments @('-Atc', "SELECT status FROM appointments WHERE id = $($booking.id)")
    Assert-Reservation ($cancelled -eq 'CANCELLED') 'Otkazivanje nije spremljeno u bazi.'
    Expect-BookingStatus 410 '/bookings/manage' $token
    $freed = Invoke-RestMethod ($apiBase + '/availability?employeeId=' + $employee.id + '&serviceId=' + $service.id + '&date=' + $date)
    Assert-Reservation (@($freed | Where-Object { [DateTimeOffset]$_.startsAt -eq [DateTimeOffset]$moved.startsAt }).Count -eq 1) 'Otkazani termin nije ponovno slobodan.'
    Write-Host 'PROLAZ - otkazivanje, opoziv poveznice i oslobadjanje termina.'

    $expiryBooking = Send-BookingRequest '/bookings' $request
    Invoke-LocalSql -Arguments @('-c', "UPDATE appointments SET manage_token_expires_at = now() - interval '1 second' WHERE id = $($expiryBooking.id)") | Out-Null
    Expect-BookingStatus 410 '/bookings/manage/cancel' @{ token = $expiryBooking.manageToken }
    Write-Host 'PROLAZ - istekao token odbijen je s HTTP 410.'
} finally {
    foreach ($created in @($booking, $expiryBooking)) {
        if ($null -ne $created) {
            $id = [long]$created.id
            Invoke-LocalSql -Arguments @('-c', "UPDATE appointments SET status = 'CANCELLED' WHERE id = $id AND status IN ('PENDING','CONFIRMED')") | Out-Null
        }
    }
}
Write-Host 'Sve provjere rezervacija su prosle. Probni zapisi ostaju u bazi kao otkazani.'
